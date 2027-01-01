# Keep Room database schema and entity classes
-keep class * extends androidx.room.RoomDatabase { *; }
-keep @androidx.room.Entity class * { *; }
-dontwarn androidx.room.paging.**

# Keep Android service/activity entry points referenced from AndroidManifest.xml
-keep class com.example.RekamLayarApp { *; }
-keep class com.example.MainActivity { *; }
-keep class com.example.QuickRecordActivity { *; }
-keep class com.example.PostRecordPopupActivity { *; }
-keep class com.example.recorder.ScreenRecordService { *; }
-keep class com.example.recorder.CameraRecordService { *; }
-keep class com.example.recorder.FloatingBubbleService { *; }
-keep class com.example.recorder.RecordTileService { *; }

# Keep DataStore protobuf runtime if needed
-dontwarn com.google.errorprone.annotations.**
-dontwarn javax.annotation.**

# Preserve source file & line numbers lightly for crash readability without bloating DEX
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile
