-dontobfuscate
-keepattributes SourceFile,LineNumberTable,*Annotation*,Signature,InnerClasses,EnclosingMethod

# Keep WebView JavaScript bridge methods intact
-keepclassmembers class * {
    @android.webkit.JavascriptInterface <methods>;
}
-keepattributes JavascriptInterface

# Keep Kotlinx Serialization routes and generated serializers
-keepattributes *Annotation*,InnerClasses
-dontnote kotlinx.serialization.SerializationKt
-keep,includedescriptorclasses class com.example.ui.navigation.**$$serializer { *; }
-keepclassmembers class com.example.ui.navigation.** {
    *** Companion;
}
-keepclasseswithmembers class com.example.ui.navigation.** {
    kotlinx.serialization.KSerializer serializer(...);
}

# Keep Room database, DAOs, and entities
-keep class * extends androidx.room.RoomDatabase
-keep @androidx.room.Entity class com.example.data.local.** { *; }
-keep @androidx.room.Dao interface com.example.data.local.** { *; }
-keep class com.example.data.local.**_Impl* { *; }

# Keep app components and Media3 / Compose essentials
-keep class com.example.MediaVaultApp
-keep class com.example.MainActivity
-keep class com.example.data.download.DownloadForegroundService
-keep class com.example.player.AudioPlaybackService
-keep class com.example.BuildConfig { *; }

