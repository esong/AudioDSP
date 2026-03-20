package com.yksong.audiopipeline.recording

data class BufferResultEntry(
    val bufferIndex: Int,
    val capturedAt: String,
    val vadTriggered: Boolean,
    val speechFrameCount: Int,
    val resampledSampleCount: Int,
)

sealed interface RecordingStatus {
    data object PermissionRequired : RecordingStatus
    data object Ready : RecordingStatus
    data object Recording : RecordingStatus
    data object Stopped : RecordingStatus
    data class Error(val message: String) : RecordingStatus
}

data class RecordingUiState(
    val hasPermission: Boolean,
    val status: RecordingStatus,
    val results: List<BufferResultEntry>,
) {
    companion object {
        fun initial(hasPermission: Boolean): RecordingUiState = RecordingUiState(
            hasPermission = hasPermission,
            status = if (hasPermission) RecordingStatus.Ready else RecordingStatus.PermissionRequired,
            results = emptyList(),
        )
    }
}
