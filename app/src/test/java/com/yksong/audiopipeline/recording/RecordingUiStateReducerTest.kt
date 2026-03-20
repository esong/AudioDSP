package com.yksong.audiopipeline.recording

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RecordingUiStateReducerTest {
    @Test
    fun beginSessionClearsOldResults() {
        val state = RecordingUiState(
            hasPermission = true,
            status = RecordingStatus.Stopped,
            results = listOf(
                BufferResultEntry(
                    bufferIndex = 1,
                    capturedAt = "12:00:00",
                    vadTriggered = true,
                    speechFrameCount = 4,
                    resampledSampleCount = 16_000,
                ),
            ),
        )

        val updated = RecordingUiStateReducer.beginSession(state)

        assertEquals(RecordingStatus.Recording, updated.status)
        assertTrue(updated.results.isEmpty())
    }

    @Test
    fun permissionLossMovesStateToPermissionRequired() {
        val state = RecordingUiState.initial(hasPermission = true)

        val updated = RecordingUiStateReducer.onPermissionChanged(state, hasPermission = false)

        assertEquals(RecordingStatus.PermissionRequired, updated.status)
        assertEquals(false, updated.hasPermission)
    }
}
