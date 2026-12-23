# whisper.cpp's JNI bridge (M18d) finds these by name: keep them unrenamed in release builds.
-keep class io.github.conditionstech.sdm.player.WhisperNative { native <methods>; }
-keep interface io.github.conditionstech.sdm.player.WhisperListener { *; }
-keepclassmembers class * implements io.github.conditionstech.sdm.player.WhisperListener {
    public void onProgress(int);
    public boolean isCancelled();
    public void onText(byte[]);
}
