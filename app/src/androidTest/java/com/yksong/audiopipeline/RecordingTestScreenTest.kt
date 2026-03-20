package com.yksong.audiopipeline

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import com.yksong.audiopipeline.recording.BufferResultEntry
import com.yksong.audiopipeline.recording.RecordingStatus
import com.yksong.audiopipeline.recording.RecordingUiState
import com.yksong.audiopipeline.ui.RecordingTestScreen
import org.junit.Rule
import org.junit.Test

class RecordingTestScreenTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun permissionRequiredStateRendersGrantCallToAction() {
        composeRule.setContent {
            RecordingTestScreen(
                uiState = RecordingUiState.initial(hasPermission = false),
                onRequestPermission = {},
                onToggleRecording = {},
            )
        }

        composeRule.onNodeWithText("Microphone Permission").assertIsDisplayed()
        composeRule.onNodeWithText("Grant permission").assertIsDisplayed()
        composeRule.onNodeWithText("Status: Permission required").assertIsDisplayed()
    }

    @Test
    fun recordingStateShowsStopButtonAndResults() {
        composeRule.setContent {
            RecordingTestScreen(
                uiState = RecordingUiState(
                    hasPermission = true,
                    status = RecordingStatus.Recording,
                    results = listOf(
                        BufferResultEntry(
                            bufferIndex = 1,
                            capturedAt = "12:34:56",
                            vadTriggered = true,
                            amplitudeLevel = 1800,
                        ),
                    ),
                ),
                onRequestPermission = {},
                onToggleRecording = {},
            )
        }

        composeRule.onNodeWithText("Stop recording").assertIsDisplayed()
        composeRule.onNodeWithText("Buffer 1").assertIsDisplayed()
        composeRule.onNodeWithText("VAD triggered").assertIsDisplayed()
        composeRule.onNodeWithText("12:34:56").assertIsDisplayed()
    }
}
