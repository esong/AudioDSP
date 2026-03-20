# Keep JNI registration targets stable in consuming apps with R8 enabled.
-keepnames class com.yksong.audiodsp.internal.JniAudioPipelineBridge
-keepclassmembers class com.yksong.audiodsp.internal.JniAudioPipelineBridge {
    private native long nativeCreatePipeline(int, int, int, int, int);
    private native com.yksong.audiodsp.internal.NativeChunkResult nativeProcessAndDetect(long, short[]);
    private native void nativeClose(long);
}

# JNI constructs this value object directly by class name and constructor signature.
-keepnames class com.yksong.audiodsp.internal.NativeChunkResult
-keepclassmembers class com.yksong.audiodsp.internal.NativeChunkResult {
    public <init>(short[], boolean, int);
}
