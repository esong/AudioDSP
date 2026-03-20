package com.yksong.audiopipeline.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.yksong.audiopipeline.recording.BufferResultEntry
import com.yksong.audiopipeline.recording.RecordingStatus
import com.yksong.audiopipeline.recording.RecordingUiState
import kotlinx.coroutines.flow.collectLatest

private const val ResultsListTestTag = "results_list"
private const val DefaultAutoScrollIdleMillis = 3_000L

@Composable
fun RecordingTestScreen(
    uiState: RecordingUiState,
    onRequestPermission: () -> Unit,
    onToggleRecording: () -> Unit,
    autoScrollIdleMillis: Long = DefaultAutoScrollIdleMillis,
    modifier: Modifier = Modifier,
) {
    Scaffold(modifier = modifier.fillMaxSize()) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            PermissionCard(
                hasPermission = uiState.hasPermission,
                onRequestPermission = onRequestPermission,
            )
            RecordingControlCard(
                status = uiState.status,
                hasPermission = uiState.hasPermission,
                onToggleRecording = onToggleRecording,
            )
            ResultsCard(
                results = uiState.results,
                autoScrollIdleMillis = autoScrollIdleMillis,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun PermissionCard(
    hasPermission: Boolean,
    onRequestPermission: () -> Unit,
) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = "Microphone Permission",
                style = MaterialTheme.typography.titleMedium,
            )
            Text(
                text = if (hasPermission) {
                    "Microphone access granted. Recording is available."
                } else {
                    "Microphone access is required before recording can start."
                },
            )
            if (!hasPermission) {
                Button(onClick = onRequestPermission) {
                    Text("Grant permission")
                }
            }
        }
    }
}

@Composable
private fun RecordingControlCard(
    status: RecordingStatus,
    hasPermission: Boolean,
    onToggleRecording: () -> Unit,
) {
    val isRecording = status is RecordingStatus.Recording
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = "Recording Session",
                style = MaterialTheme.typography.titleMedium,
            )
            Text("Status: ${status.toLabel()}")
            Button(
                enabled = hasPermission,
                onClick = onToggleRecording,
            ) {
                Text(if (isRecording) "Stop recording" else "Start recording")
            }
        }
    }
}

@Composable
private fun ResultsCard(
    results: List<BufferResultEntry>,
    autoScrollIdleMillis: Long,
    modifier: Modifier = Modifier,
) {
    val listState = rememberLazyListState()
    var autoScrolling by remember { mutableStateOf(false) }
    var lastUserScrollAtMillis by remember { mutableLongStateOf(Long.MIN_VALUE) }

    LaunchedEffect(listState) {
        var previousPosition: Pair<Int, Int>? = null
        snapshotFlow {
            listState.firstVisibleItemIndex to listState.firstVisibleItemScrollOffset
        }.collectLatest {
            val lastPosition = previousPosition
            previousPosition = it
            if (!autoScrolling && lastPosition != null && lastPosition != it) {
                lastUserScrollAtMillis = withFrameMillis { it }
            }
        }
    }

    LaunchedEffect(results.size) {
        if (results.isEmpty()) {
            return@LaunchedEffect
        }
        val now = withFrameMillis { it }
        val hasBeenIdleLongEnough =
            lastUserScrollAtMillis == Long.MIN_VALUE ||
                now - lastUserScrollAtMillis >= autoScrollIdleMillis
        if (hasBeenIdleLongEnough || listState.isNearBottom(results.lastIndex)) {
            autoScrolling = true
            try {
                listState.animateScrollToItem(results.lastIndex)
            } finally {
                autoScrolling = false
            }
        }
    }

    Card(
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = "Results",
                style = MaterialTheme.typography.titleMedium,
            )
            if (results.isEmpty()) {
                Text("No buffers recorded yet.")
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag(ResultsListTestTag),
                    state = listState,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    items(results, key = { it.bufferIndex }) { result ->
                        ResultRow(result = result)
                    }
                }
            }
        }
    }
}

private fun LazyListState.isNearBottom(lastIndex: Int): Boolean {
    val lastVisibleIndex = layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: return true
    return lastVisibleIndex >= lastIndex - 1
}

@Composable
private fun ResultRow(
    result: BufferResultEntry,
) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text("Buffer ${result.bufferIndex}")
                Text(result.capturedAt)
            }
            Text(
                text = if (result.vadTriggered) {
                    "VAD triggered"
                } else {
                    "VAD not triggered"
                },
            )
            Text("Speech frames: ${result.speechFrameCount}")
            Text("Resampled samples: ${result.resampledSampleCount}")
        }
    }
}

private fun RecordingStatus.toLabel(): String = when (this) {
    RecordingStatus.PermissionRequired -> "Permission required"
    RecordingStatus.Ready -> "Ready"
    RecordingStatus.Recording -> "Recording"
    RecordingStatus.Stopped -> "Stopped"
    is RecordingStatus.Error -> "Error: $message"
}
