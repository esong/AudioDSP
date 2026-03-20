package com.yksong.audiopipeline.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.yksong.audiopipeline.recording.BufferResultEntry
import com.yksong.audiopipeline.recording.RecordingStatus
import com.yksong.audiopipeline.recording.RecordingUiState

@Composable
fun RecordingTestScreen(
    uiState: RecordingUiState,
    onRequestPermission: () -> Unit,
    onToggleRecording: () -> Unit,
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
    modifier: Modifier = Modifier,
) {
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
                    modifier = Modifier.fillMaxWidth(),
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
            Text("Amplitude: ${result.amplitudeLevel}")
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
