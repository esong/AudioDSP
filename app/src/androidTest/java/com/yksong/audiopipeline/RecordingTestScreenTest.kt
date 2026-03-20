package com.yksong.audiopipeline

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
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
                            speechFrameCount = 4,
                            resampledSampleCount = 16_000,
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
        composeRule.onNodeWithText("Speech frames: 4").assertIsDisplayed()
        composeRule.onNodeWithText("12:34:56").assertIsDisplayed()
    }

    @Test
    fun idleResultsListAutoScrollsToLatestEntry() {
        var uiState by mutableStateOf(
            RecordingUiState(
                hasPermission = true,
                status = RecordingStatus.Recording,
                results = (1..20).map(::bufferEntry),
            ),
        )

        composeRule.setContent {
            RecordingTestScreen(
                uiState = uiState,
                onRequestPermission = {},
                onToggleRecording = {},
                autoScrollIdleMillis = 0L,
            )
        }

        composeRule.onNodeWithText("Buffer 20").assertIsDisplayed()
        composeRule.runOnIdle {
            uiState = uiState.copy(results = uiState.results + bufferEntry(21))
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithText("Buffer 21").assertIsDisplayed()
    }

    private fun bufferEntry(index: Int) = BufferResultEntry(
        bufferIndex = index,
        capturedAt = "12:34:${index.toString().padStart(2, '0')}",
        vadTriggered = index % 2 == 0,
        speechFrameCount = 4,
        resampledSampleCount = 16_000,
    )
}
