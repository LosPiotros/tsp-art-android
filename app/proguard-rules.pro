# R8 rules for the release build.
# Python (Chaquopy) calls these Kotlin methods by name, which R8 cannot see:
#   cancel.is_set()            -> CancelToken.is_set
#   progress.onProgress(f, t)  -> ProgressSink.onProgress
-keep class com.lospiotros.tspart.engine.CancelToken { public *; }
-keep interface com.lospiotros.tspart.engine.ProgressSink { *; }
-keep class * implements com.lospiotros.tspart.engine.ProgressSink { *; }
