package com.yksong.audiopipeline

import android.Manifest
import android.content.pm.PackageManager
import android.os.Bundle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import com.yksong.audiopipeline.recording.AudioRecordingController
import com.yksong.audiopipeline.recording.RecordingStatus
import com.yksong.audiopipeline.recording.RecordingUiState
import com.yksong.audiopipeline.recording.RecordingUiStateReducer
import com.yksong.audiopipeline.ui.RecordingTestScreen
import com.yksong.audiopipeline.ui.theme.AudioPipelineTheme

class MainActivity : ComponentActivity() {
    private var uiState by mutableStateOf(RecordingUiState.initial(hasPermission = false))
    private var recordingController: AudioRecordingController? = null
    private var activeSessionGeneration: Int = 0

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            AudioPipelineTheme {
                val permissionLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.RequestPermission(),
                ) { granted ->
                    onPermissionChanged(granted)
                }

                RecordingTestScreen(
                    uiState = uiState,
                    onRequestPermission = {
                        permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                    },
                    onToggleRecording = ::toggleRecording,
                )
            }
        }
    }

    override fun onStart() {
        super.onStart()
        onPermissionChanged(hasRecordPermission())
    }

    override fun onStop() {
        stopRecording(RecordingStatus.Stopped)
        super.onStop()
    }

    override fun onDestroy() {
        recordingController?.release()
        recordingController = null
        super.onDestroy()
    }

    private fun toggleRecording() {
        when (uiState.status) {
            RecordingStatus.Recording -> stopRecording(RecordingStatus.Stopped)
            RecordingStatus.PermissionRequired -> Unit
            else -> startRecording()
        }
    }

    private fun startRecording() {
        if (!hasRecordPermission()) {
            onPermissionChanged(false)
            return
        }

        stopRecording(RecordingStatus.Stopped)
        val generation = ++activeSessionGeneration
        uiState = RecordingUiStateReducer.beginSession(uiState)
        val controller = AudioRecordingController(
            context = applicationContext,
            onBufferResult = { entry ->
                if (generation == activeSessionGeneration) {
                    uiState = RecordingUiStateReducer.appendResult(uiState, entry)
                }
            },
            onStatusChanged = { status ->
                if (generation == activeSessionGeneration) {
                    uiState = RecordingUiStateReducer.finishSession(uiState, status)
                }
            },
        )
        recordingController = controller
        controller.start()
    }

    private fun stopRecording(status: RecordingStatus) {
        recordingController?.release(status)
        recordingController = null
    }

    private fun onPermissionChanged(hasPermission: Boolean) {
        if (!hasPermission) {
            stopRecording(RecordingStatus.PermissionRequired)
        }
        uiState = RecordingUiStateReducer.onPermissionChanged(uiState, hasPermission)
    }

    private fun hasRecordPermission(): Boolean {
        return ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.RECORD_AUDIO,
        ) == PackageManager.PERMISSION_GRANTED
    }
}
