# Keep the public audiodsp API stable even when the library itself is minified.
-keep class com.yksong.audiodsp.** {
    public *;
}

# JNI registration looks these symbols up by exact class and member names.
-keepnames class com.yksong.audiodsp.internal.JniAudioPipelineBridge
-keepclassmembers class com.yksong.audiodsp.internal.JniAudioPipelineBridge {
    private native long nativeCreatePipeline(int, int, int, int, int);
    private native com.yksong.audiodsp.internal.NativeChunkResult nativeProcessAndDetect(long, short[]);
    private native void nativeClose(long);
}

# Native code constructs this object directly by class name and constructor signature.
-keepnames class com.yksong.audiodsp.internal.NativeChunkResult
-keepclassmembers class com.yksong.audiodsp.internal.NativeChunkResult {
    public <init>(short[], boolean, int);
}
