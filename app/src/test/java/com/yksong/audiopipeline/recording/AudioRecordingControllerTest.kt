package com.yksong.audiopipeline.recording

import android.content.ContextWrapper
import android.media.AudioRecord
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.AbstractExecutorService
import java.util.concurrent.RejectedExecutionException
import java.util.concurrent.TimeUnit

class AudioRecordingControllerTest {
    @Test
    fun bufferResultPreservesPipelineSpeechDecision() {
        val recorder = SequencedAudioInputRecorder(reads = listOf(4, AudioRecord.ERROR_BAD_VALUE))
        val pipeline = FakeSpeechDetectionPipeline(
            nextResult = SpeechDetectionResult(
                hasSpeech = false,
                speechFrameCount = 0,
                resampledSampleCount = 16_000,
            ),
        )
        val results = mutableListOf<BufferResultEntry>()
        val controller = AudioRecordingController(
            context = ContextWrapper(null),
            onBufferResult = { results += it },
            onStatusChanged = {},
            audioRecordFactory = FakeAudioRecordFactory(
                recorder = recorder,
                sampleRateHzValue = 4,
                readChunkSizeValue = 4,
            ),
            speechDetectionPipelineFactory = SpeechDetectionPipelineFactory { pipeline },
            statusPoster = StatusPoster { block -> block() },
            executor = DirectExecutorService(),
        )

        controller.start()

        assertEquals(1, results.size)
        assertEquals(false, results.single().vadTriggered)
        assertEquals(0, results.single().speechFrameCount)
        assertEquals(16_000, results.single().resampledSampleCount)
    }

    @Test
    fun rejectedExecutorReleasesStartedRecorderAndPipeline() {
        val recorder = FakeAudioInputRecorder()
        val pipeline = FakeSpeechDetectionPipeline()
        val statuses = mutableListOf<RecordingStatus>()
        val controller = AudioRecordingController(
            context = ContextWrapper(null),
            onBufferResult = {},
            onStatusChanged = { statuses += it },
            audioRecordFactory = FakeAudioRecordFactory(recorder),
            speechDetectionPipelineFactory = SpeechDetectionPipelineFactory { pipeline },
            statusPoster = StatusPoster { block -> block() },
            executor = RejectingExecutorService(),
        )

        controller.start()

        assertTrue(recorder.startRecordingCalled)
        assertTrue(recorder.stopCalled)
        assertTrue(recorder.releaseCalled)
        assertTrue(pipeline.closed)
        assertEquals(
            listOf(RecordingStatus.Error("executor rejected")),
            statuses,
        )
    }

    @Test
    fun releaseCleansUpIfWorkerWasQueuedButNeverStarted() {
        val recorder = FakeAudioInputRecorder()
        val pipeline = FakeSpeechDetectionPipeline()
        val statuses = mutableListOf<RecordingStatus>()
        val controller = AudioRecordingController(
            context = ContextWrapper(null),
            onBufferResult = {},
            onStatusChanged = { statuses += it },
            audioRecordFactory = FakeAudioRecordFactory(recorder),
            speechDetectionPipelineFactory = SpeechDetectionPipelineFactory { pipeline },
            statusPoster = StatusPoster { block -> block() },
            executor = QueuingExecutorService(),
        )

        controller.start()
        controller.release(RecordingStatus.Stopped)

        assertTrue(recorder.startRecordingCalled)
        assertTrue(recorder.stopCalled)
        assertTrue(recorder.releaseCalled)
        assertTrue(pipeline.closed)
        assertEquals(listOf(RecordingStatus.Stopped), statuses)
    }

    private class FakeAudioRecordFactory(
        private val recorder: AudioInputRecorder,
        private val sampleRateHzValue: Int = 16_000,
        private val readChunkSizeValue: Int = 4_000,
    ) : AudioRecordFactory {
        override val sampleRateHz: Int = sampleRateHzValue
        override val readChunkSize: Int = readChunkSizeValue

        override fun create(): AudioInputRecorder = recorder
    }

    private class FakeAudioInputRecorder : AudioInputRecorder {
        override var recordingState: Int = AudioRecord.RECORDSTATE_STOPPED
            private set

        var startRecordingCalled = false
        var stopCalled = false
        var releaseCalled = false

        override fun startRecording() {
            startRecordingCalled = true
            recordingState = AudioRecord.RECORDSTATE_RECORDING
        }

        override fun read(
            audioData: ShortArray,
            offsetInShorts: Int,
            sizeInShorts: Int,
        ): Int = 0

        override fun stop() {
            stopCalled = true
            recordingState = AudioRecord.RECORDSTATE_STOPPED
        }

        override fun release() {
            releaseCalled = true
        }
    }

    private class FakeSpeechDetectionPipeline(
        private val nextResult: SpeechDetectionResult = SpeechDetectionResult(
            hasSpeech = false,
            speechFrameCount = 0,
            resampledSampleCount = 0,
        ),
    ) : SpeechDetectionPipeline {
        var closed = false

        override fun process(input: ShortArray): SpeechDetectionResult {
            return nextResult
        }

        override fun close() {
            closed = true
        }
    }

    private class RejectingExecutorService : AbstractExecutorService() {
        private var shutdown = false

        override fun shutdown() {
            shutdown = true
        }

        override fun shutdownNow(): MutableList<Runnable> {
            shutdown = true
            return mutableListOf()
        }

        override fun isShutdown(): Boolean = shutdown

        override fun isTerminated(): Boolean = shutdown

        override fun awaitTermination(
            timeout: Long,
            unit: TimeUnit,
        ): Boolean = shutdown

        override fun execute(command: Runnable) {
            throw RejectedExecutionException("executor rejected")
        }
    }

    private class QueuingExecutorService : AbstractExecutorService() {
        private var shutdown = false
        private val queued = mutableListOf<Runnable>()

        override fun shutdown() {
            shutdown = true
        }

        override fun shutdownNow(): MutableList<Runnable> {
            shutdown = true
            return queued.toMutableList().also { queued.clear() }
        }

        override fun isShutdown(): Boolean = shutdown

        override fun isTerminated(): Boolean = shutdown

        override fun awaitTermination(
            timeout: Long,
            unit: TimeUnit,
        ): Boolean = shutdown

        override fun execute(command: Runnable) {
            if (shutdown) {
                throw RejectedExecutionException("executor shut down")
            }
            queued += command
        }
    }

    private class DirectExecutorService : AbstractExecutorService() {
        private var shutdown = false

        override fun shutdown() {
            shutdown = true
        }

        override fun shutdownNow(): MutableList<Runnable> {
            shutdown = true
            return mutableListOf()
        }

        override fun isShutdown(): Boolean = shutdown

        override fun isTerminated(): Boolean = shutdown

        override fun awaitTermination(
            timeout: Long,
            unit: TimeUnit,
        ): Boolean = shutdown

        override fun execute(command: Runnable) {
            if (shutdown) {
                throw RejectedExecutionException("executor shut down")
            }
            command.run()
        }
    }

    private class SequencedAudioInputRecorder(
        private val reads: List<Int>,
    ) : AudioInputRecorder {
        override var recordingState: Int = AudioRecord.RECORDSTATE_STOPPED
            private set

        private var readIndex = 0

        override fun startRecording() {
            recordingState = AudioRecord.RECORDSTATE_RECORDING
        }

        override fun read(
            audioData: ShortArray,
            offsetInShorts: Int,
            sizeInShorts: Int,
        ): Int {
            val value = reads.getOrElse(readIndex) { AudioRecord.ERROR_BAD_VALUE }
            readIndex += 1
            if (value > 0) {
                repeat(value) { index ->
                    audioData[offsetInShorts + index] = (index + 1).toShort()
                }
            }
            return value
        }

        override fun stop() {
            recordingState = AudioRecord.RECORDSTATE_STOPPED
        }

        override fun release() = Unit
    }
}
