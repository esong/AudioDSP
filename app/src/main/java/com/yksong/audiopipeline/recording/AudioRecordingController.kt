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
import java.util.concurrent.atomic.AtomicBoolean

class AudioRecordingController(
    context: Context,
    private val onBufferResult: (BufferResultEntry) -> Unit,
    private val onStatusChanged: (RecordingStatus) -> Unit,
    private val audioRecordFactory: AudioRecordFactory = DefaultAudioRecordFactory(context.applicationContext),
    private val clock: () -> LocalTime = { LocalTime.now() },
) {
    private val mainHandler = Handler(Looper.getMainLooper())
    private val executor: ExecutorService = Executors.newSingleThreadExecutor()
    private val isRecording = AtomicBoolean(false)
    private val timeFormatter = DateTimeFormatter.ofPattern("HH:mm:ss")
    private val aggregator = OneSecondPcmBufferAggregator(audioRecordFactory.sampleRateHz)
    private var bufferIndex = 0

    @Volatile
    private var audioRecord: AudioRecord? = null

    @Volatile
    private var stopStatus: RecordingStatus = RecordingStatus.Stopped

    fun start() {
        if (!isRecording.compareAndSet(false, true)) {
            return
        }
        bufferIndex = 0
        aggregator.reset()
        stopStatus = RecordingStatus.Stopped

        val recorder = try {
            audioRecordFactory.create()
        } catch (error: IllegalStateException) {
            isRecording.set(false)
            postStatus(RecordingStatus.Error(error.message ?: "Unable to initialize recorder."))
            return
        }

        audioRecord = recorder
        recorder.startRecording()
        executor.execute {
            runRecordingLoop(recorder)
        }
    }

    fun stop(status: RecordingStatus = RecordingStatus.Stopped) {
        stopStatus = status
        if (!isRecording.getAndSet(false)) {
            releaseRecorder()
            postStatus(status)
            return
        }
        audioRecord?.runCatching {
            if (recordingState == AudioRecord.RECORDSTATE_RECORDING) {
                stop()
            }
        }
    }

    fun release() {
        stop()
        executor.shutdownNow()
    }

    @SuppressLint("MissingPermission")
    private fun runRecordingLoop(recorder: AudioRecord) {
        val readBuffer = ShortArray(audioRecordFactory.readChunkSize)
        try {
            while (isRecording.get()) {
                val readCount = recorder.read(readBuffer, 0, readBuffer.size)
                when {
                    readCount > 0 -> {
                        val completedBuffers = aggregator.append(readBuffer, readCount)
                        for (buffer in completedBuffers) {
                            val analysis = VadStubAnalyzer.analyze(buffer)
                            val entry = BufferResultEntry(
                                bufferIndex = ++bufferIndex,
                                capturedAt = clock().format(timeFormatter),
                                vadTriggered = analysis.triggered,
                                amplitudeLevel = analysis.amplitudeLevel,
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
            aggregator.reset()
            releaseRecorder()
            postStatus(stopStatus)
        }
    }

    private fun releaseRecorder() {
        audioRecord?.runCatching {
            release()
        }
        audioRecord = null
    }

    private fun postResult(entry: BufferResultEntry) {
        mainHandler.post {
            onBufferResult(entry)
        }
    }

    private fun postStatus(status: RecordingStatus) {
        mainHandler.post {
            onStatusChanged(status)
        }
    }
}

interface AudioRecordFactory {
    val sampleRateHz: Int
    val readChunkSize: Int

    fun create(): AudioRecord
}

class DefaultAudioRecordFactory(
    private val context: Context,
) : AudioRecordFactory {
    override val sampleRateHz: Int = 16_000

    override val readChunkSize: Int = sampleRateHz / 4

    override fun create(): AudioRecord {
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

        return recorder
    }
}
