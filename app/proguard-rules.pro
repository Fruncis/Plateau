# Add project specific ProGuard rules here.
# You can control the set of applied configuration files using the
# proguardFiles setting in build.gradle.
#
# For more details, see
#   http://developer.android.com/guide/developing/tools/proguard.html

# If your project uses WebView with JS, uncomment the following
# and specify the fully qualified class name to the JavaScript interface
# class:
#-keepclassmembers class fqcn.of.javascript.interface.for.webview {
#   public *;
#}

# Uncomment this to preserve the line number information for
# debugging stack traces.
#-keepattributes SourceFile,LineNumberTable

# If you keep the line number information, uncomment this to
# hide the original source file name.
#-renamesourcefileattribute SourceFile

# Room
-keep class * extends androidx.room.RoomDatabase { *; }
-keep @androidx.room.Database class * { *; }
-keep class * extends androidx.room.Entity { *; }
-keep class * extends androidx.room.Dao { *; }

# Hilt
-keep class dagger.hilt.** { *; }
-keep class * extends dagger.hilt.android.HiltAndroidApp { *; }
-keep class * extends dagger.hilt.android.HiltViewModel { *; }

# Kotlinx Serialization
-keep class kotlinx.serialization.** { *; }

# Kotlinx Datetime
-keep class kotlinx.datetime.** { *; }

# ML Kit (posa e segmentazione) carica i componenti per riflessione: R8 li toglierebbe
-keep class com.google.mlkit.** { *; }
-keep class com.google.android.gms.internal.mlkit_** { *; }

# MediaPipe (palmo): JNI e protobuf letti per riflessione
-keep class com.google.mediapipe.** { *; }
-keep class com.google.protobuf.** { *; }
-dontwarn com.google.mediapipe.**
# Flogger (log di MediaPipe) cerca il chiamante nello stack: senza i nomi originali va in crash all'avvio del grafo
-keep class com.google.common.flogger.** { *; }
-dontwarn com.google.common.flogger.**
# WorkManager crea per nome l'InputMerger e i Worker: senza questi costruttori R8 li toglie
# e in release ogni lavoro fallisce ("Could not create Input Merger"), quindi niente promemoria.
-keep class * extends androidx.work.InputMerger { <init>(); }
-keep class * extends androidx.work.ListenableWorker { <init>(android.content.Context, androidx.work.WorkerParameters); }
