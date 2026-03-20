package com.yksong.audiopipeline.recording

object RecordingUiStateReducer {
    fun onPermissionChanged(
        state: RecordingUiState,
        hasPermission: Boolean,
    ): RecordingUiState {
        val nextStatus = when {
            !hasPermission -> RecordingStatus.PermissionRequired
            state.status is RecordingStatus.Recording -> RecordingStatus.Ready
            state.status is RecordingStatus.Error -> state.status
            state.status is RecordingStatus.Stopped -> RecordingStatus.Stopped
            else -> RecordingStatus.Ready
        }
        return state.copy(
            hasPermission = hasPermission,
            status = nextStatus,
        )
    }

    fun beginSession(state: RecordingUiState): RecordingUiState = state.copy(
        status = RecordingStatus.Recording,
        results = emptyList(),
    )

    fun appendResult(
        state: RecordingUiState,
        result: BufferResultEntry,
    ): RecordingUiState = state.copy(results = state.results + result)

    fun finishSession(
        state: RecordingUiState,
        status: RecordingStatus,
    ): RecordingUiState = state.copy(status = status)
}
