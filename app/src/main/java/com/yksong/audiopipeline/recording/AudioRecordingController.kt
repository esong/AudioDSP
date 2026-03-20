package com.yksong.audiopipeline.recording

import android.annotation.SuppressLint
import android.content.Context
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.Handler
import android.os.Looper
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.RejectedExecutionException
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference

class AudioRecordingController(
    context: Context,
    private val onBufferResult: (BufferResultEntry) -> Unit,
    private val onStatusChanged: (RecordingStatus) -> Unit,
    private val audioRecordFactory: AudioRecordFactory = DefaultAudioRecordFactory(context.applicationContext),
    private val speechDetectionPipelineFactory: SpeechDetectionPipelineFactory = DefaultSpeechDetectionPipelineFactory,
    private val clock: () -> LocalTime = { LocalTime.now() },
    private val statusPoster: StatusPoster = MainThreadStatusPoster,
    private val executor: ExecutorService = Executors.newSingleThreadExecutor(),
) {
    private val isRecording = AtomicBoolean(false)
    private val cleanupHandled = AtomicBoolean(false)
    private val timeFormatter = DateTimeFormatter.ofPattern("HH:mm:ss")
    private val aggregator = OneSecondPcmBufferAggregator(audioRecordFactory.sampleRateHz)
    private val recordingLoopRunnable = AtomicReference<Runnable?>(null)
    private var bufferIndex = 0

    @Volatile
    private var audioRecord: AudioInputRecorder? = null

    @Volatile
    private var speechDetectionPipeline: SpeechDetectionPipeline? = null

    @Volatile
    private var stopStatus: RecordingStatus = RecordingStatus.Stopped

    fun start() {
        if (!isRecording.compareAndSet(false, true)) {
            return
        }
        bufferIndex = 0
        aggregator.reset()
        stopStatus = RecordingStatus.Stopped
        cleanupHandled.set(false)
        recordingLoopRunnable.set(null)

        val pipeline = try {
            speechDetectionPipelineFactory.create(audioRecordFactory.sampleRateHz)
        } catch (error: IllegalStateException) {
            isRecording.set(false)
            postStatus(RecordingStatus.Error(error.message ?: "Unable to initialize audio pipeline."))
            return
        } catch (error: RuntimeException) {
            isRecording.set(false)
            postStatus(RecordingStatus.Error(error.message ?: "Unable to initialize audio pipeline."))
            return
        }

        val recorder = try {
            audioRecordFactory.create()
        } catch (error: IllegalStateException) {
            pipeline.close()
            isRecording.set(false)
            postStatus(RecordingStatus.Error(error.message ?: "Unable to initialize recorder."))
            return
        } catch (error: RuntimeException) {
            pipeline.close()
            isRecording.set(false)
            postStatus(RecordingStatus.Error(error.message ?: "Unable to initialize recorder."))
            return
        }

        speechDetectionPipeline = pipeline
        audioRecord = recorder
        try {
            val loopRunnable = Runnable {
                runRecordingLoop(recorder, pipeline)
            }
            recordingLoopRunnable.set(loopRunnable)
            recorder.startRecording()
            executor.execute(loopRunnable)
        } catch (error: IllegalStateException) {
            handleStartFailure(
                recorder = recorder,
                pipeline = pipeline,
                message = error.message ?: "Unable to start recorder.",
            )
        } catch (error: RejectedExecutionException) {
            handleStartFailure(
                recorder = recorder,
                pipeline = pipeline,
                message = error.message ?: "Unable to start recorder.",
            )
        } catch (error: RuntimeException) {
            handleStartFailure(
                recorder = recorder,
                pipeline = pipeline,
                message = error.message ?: "Unable to start recorder.",
            )
        }
    }

    fun stop(status: RecordingStatus = RecordingStatus.Stopped) {
        stopStatus = status
        if (!isRecording.getAndSet(false)) {
            finalizeCleanup(status)
            return
        }
        audioRecord?.runCatching {
            if (recordingState == AudioRecord.RECORDSTATE_RECORDING) {
                stop()
            }
        }
    }

    fun release(status: RecordingStatus = RecordingStatus.Stopped) {
        stop(status)
        val pendingTasks = executor.shutdownNow()
        val loopRunnable = recordingLoopRunnable.get()
        if (loopRunnable != null && pendingTasks.any { it === loopRunnable }) {
            finalizeCleanup(status)
        }
    }

    @SuppressLint("MissingPermission")
    private fun runRecordingLoop(
        recorder: AudioInputRecorder,
        pipeline: SpeechDetectionPipeline,
    ) {
        val readBuffer = ShortArray(audioRecordFactory.readChunkSize)
        try {
            while (isRecording.get()) {
                val readCount = recorder.read(readBuffer, 0, readBuffer.size)
                when {
                    readCount > 0 -> {
                        val completedBuffers = aggregator.append(readBuffer, readCount)
                        for (buffer in completedBuffers) {
                            val analysis = pipeline.process(buffer)
                            val entry = BufferResultEntry(
                                bufferIndex = ++bufferIndex,
                                capturedAt = clock().format(timeFormatter),
                                vadTriggered = analysis.hasSpeech,
                                speechFrameCount = analysis.speechFrameCount,
                                resampledSampleCount = analysis.resampledSampleCount,
                            )
                            postResult(entry)
                        }
                    }

                    readCount == AudioRecord.ERROR_INVALID_OPERATION ||
                        readCount == AudioRecord.ERROR_BAD_VALUE -> {
                        stopStatus = RecordingStatus.Error("Recorder read failed: $readCount")
                        isRecording.set(false)
                    }
                }
            }
        } catch (error: Throwable) {
            stopStatus = RecordingStatus.Error(error.message ?: "Recorder failed.")
            isRecording.set(false)
        } finally {
            finalizeCleanup(stopStatus)
        }
    }

    private fun handleStartFailure(
        recorder: AudioInputRecorder,
        pipeline: SpeechDetectionPipeline,
        message: String,
    ) {
        isRecording.set(false)
        recorder.runCatching {
            if (recordingState == AudioRecord.RECORDSTATE_RECORDING) {
                stop()
            }
        }
        recorder.runCatching {
            release()
        }
        pipeline.runCatching {
            close()
        }
        audioRecord = null
        speechDetectionPipeline = null
        recordingLoopRunnable.set(null)
        cleanupHandled.set(true)
        postStatus(RecordingStatus.Error(message))
    }

    private fun releaseRecorder() {
        audioRecord?.runCatching {
            release()
        }
        audioRecord = null
    }

    private fun releasePipeline() {
        speechDetectionPipeline?.runCatching {
            close()
        }
        speechDetectionPipeline = null
    }

    private fun finalizeCleanup(status: RecordingStatus) {
        if (!cleanupHandled.compareAndSet(false, true)) {
            return
        }
        aggregator.reset()
        releaseRecorder()
        releasePipeline()
        recordingLoopRunnable.set(null)
        postStatus(status)
    }

    private fun postResult(entry: BufferResultEntry) {
        statusPoster.post {
            onBufferResult(entry)
        }
    }

    private fun postStatus(status: RecordingStatus) {
        statusPoster.post {
            onStatusChanged(status)
        }
    }
}

fun interface StatusPoster {
    fun post(block: () -> Unit)
}

object MainThreadStatusPoster : StatusPoster {
    private val mainHandler by lazy { Handler(Looper.getMainLooper()) }

    override fun post(block: () -> Unit) {
        mainHandler.post(block)
    }
}

interface AudioInputRecorder {
    val recordingState: Int

    fun startRecording()

    fun read(
        audioData: ShortArray,
        offsetInShorts: Int,
        sizeInShorts: Int,
    ): Int

    fun stop()

    fun release()
}

interface AudioRecordFactory {
    val sampleRateHz: Int
    val readChunkSize: Int

    fun create(): AudioInputRecorder
}

class DefaultAudioRecordFactory(
    private val context: Context,
) : AudioRecordFactory {
    override val sampleRateHz: Int = 16_000

    override val readChunkSize: Int = sampleRateHz / 4

    override fun create(): AudioInputRecorder {
        val minBufferSize = AudioRecord.getMinBufferSize(
            sampleRateHz,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT,
        )
        check(minBufferSize > 0) { "Invalid minimum recorder buffer size: $minBufferSize" }

        val recorder = AudioRecord(
            MediaRecorder.AudioSource.MIC,
            sampleRateHz,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT,
            maxOf(minBufferSize, sampleRateHz * 2),
        )
        check(recorder.state == AudioRecord.STATE_INITIALIZED) {
            "AudioRecord failed to initialize."
        }

        return PlatformAudioInputRecorder(recorder)
    }
}

private class PlatformAudioInputRecorder(
    private val delegate: AudioRecord,
) : AudioInputRecorder {
    override val recordingState: Int
        get() = delegate.recordingState

    override fun startRecording() {
        delegate.startRecording()
    }

    override fun read(
        audioData: ShortArray,
        offsetInShorts: Int,
        sizeInShorts: Int,
    ): Int = delegate.read(audioData, offsetInShorts, sizeInShorts)

    override fun stop() {
        delegate.stop()
    }

    override fun release() {
        delegate.release()
    }
}
