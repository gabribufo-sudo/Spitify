# Retrofit/OkHttp ship their own consumer rules; these silence R8 warnings
# on optional dependencies they reference reflectively but this app doesn't use.
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**

-keepattributes *Annotation*, Signature, InnerClasses, EnclosingMethod

# JNI exports use the Kotlin class and method names verbatim.
-keep class com.gabribu.spitify.playback.NativeAudioEngine { *; }
-keep class com.gabribu.spitify.data.lossless.NativeSecrets { *; }

# kotlinx.serialization: keep generated serializers and Serializable models
-keepclassmembers class com.gabribu.spitify.** {
    *** Companion;
}
-keepclasseswithmembers class com.gabribu.spitify.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class com.gabribu.spitify.**$$serializer { *; }
-keepclassmembers @kotlinx.serialization.Serializable class * {
    *** Companion;
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses @kotlinx.serialization.Serializable class * { *; }
-keep,includedescriptorclasses class * implements kotlinx.serialization.KSerializer { *; }

# Room: entities/DAOs are referenced by generated code via reflection-free
# codegen already, but keep annotations so schema export keeps working.
-keep @androidx.room.Entity class * { *; }
-keep @androidx.room.Dao class *

# Hilt/Dagger generated components
-keep class dagger.hilt.internal.aggregatedroot.codegen.** { *; }
-keep class hilt_aggregated_deps.** { *; }
-keep class * extends dagger.hilt.android.HiltAndroidApp { *; }
-keep class * implements dagger.hilt.android.GeneratedComponent { *; }
-keep class * extends dagger.hilt.EntryPoint { *; }
-keep class * extends dagger.hilt.HiltEntryPoint { *; }

# Keep Hilt generated classes
-keep class **$$Hilt** { *; }
-keep class **$$Component** { *; }
-keep class **$$Module** { *; }
-keep class **$$Inject** { *; }
-keep class **$$HiltAndroidApp { *; }
-keep class **$$HiltViewModel** { *; }
-keep class **$$ViewModel** { *; }

# Keep Compose generated classes
-keep class *$$ComposableSingletons** { *; }
-keep class *$$Composable** { *; }
-keep class *$$Composition** { *; }

# Keep all Hilt/Spitify generated classes
-keep class com.gabribu.spitify.Hilt_* { *; }
-keep class com.gabribu.spitify.**_Hilt* { *; }
-keep class com.gabribu.spitify.ComposableSingletons$* { *; }

# Keep Application and Activity classes that Hilt/Compose reference
-keep class com.gabribu.spitify.SpitifyApplication { *; }
-keep class com.gabribu.spitify.MainShellActivity { *; }
-keep class com.gabribu.spitify.MainActivity { *; }

# Keep all generated Hilt classes in the app package
-keep class com.gabribu.spitify.**$$Hilt* { *; }
-keep class com.gabribu.spitify.**$$Component* { *; }
-keep class com.gabribu.spitify.**$$Module* { *; }

# Keep all Compose singletons
-keep class com.gabribu.spitify.**$$ComposableSingletons* { *; }
-keep class *$$ComposableSingletons* { *; }

# Also keep any class with Hilt_ prefix
-keep class *Hilt_* { *; }
-keep class *_Hilt* { *; }

# Aggressive keep: keep all classes in the app package
-keep class com.gabribu.spitify.** { *; }

# Glance app widgets and action callbacks
-keep class * implements androidx.glance.appwidget.action.ActionCallback { *; }
-keep class * extends androidx.glance.appwidget.action.ActionCallback { *; }
-keep class * extends androidx.glance.appwidget.GlanceAppWidget { *; }
-keep class * extends androidx.glance.appwidget.GlanceAppWidgetReceiver { *; }
-keep class com.gabribu.spitify.widget.** { *; }

# NewPipe's YouTube extractor loads service implementations and its
# JavaScript deobfuscation engine dynamically.
-keep class org.schabi.newpipe.extractor.** { *; }
-dontwarn org.schabi.newpipe.extractor.**
-keep class org.jsoup.** { *; }
-dontwarn org.jsoup.**
-dontwarn java.beans.**
# NewPipe's JS engine (Rhino) resolves classes by name at runtime
# (Context.getRegExpProxy() → org.mozilla.javascript.regexp.RegExpImpl,
#  Context.createInterpreter, script compilation) and the jar bundles no
# consumer R8 rules. Under shrinking the release path silently loses the
# player-JS deobfuscation (the unminified rawRelease hides this). Keep the
# whole engine plus ClassFileWriter, which is instantiated reflectively for
# compiled scripts.
-keep class org.mozilla.javascript.** { *; }
-keep class org.mozilla.classfile.ClassFileWriter { *; }
-dontwarn org.mozilla.javascript.**
-dontwarn org.mozilla.classfile.**
-dontwarn javax.script.**

# InnerTubeX is reached through the Kotlin-compatibility reflection boundary;
# retain its public constructors/models and the selected Ktor engine in release
# variants so extraction cannot be removed as unreachable code.
-keep class com.metrolist.innertubex.** { *; }
-keep class io.ktor.client.HttpClientJvmKt { *; }
-keep class io.ktor.client.HttpClientKt { *; }
-keep class io.ktor.client.engine.cio.** { *; }
-keep class io.ktor.client.engine.okhttp.** { *; }
-keep class io.ktor.client.HttpClientConfig { *; }

# Kyant Backdrop (AndroidLiquidGlass): AGSL RuntimeShader strings and
# RenderEffect bridges are reached via Compose runtime — keep in release builds.
-keep class com.kyant.backdrop.** { *; }
-keep class com.kyant.shapes.** { *; }

# Silence R8 missing-class warnings for Kotlin 2.x standard library and IO additions
# referenced by the InnerTubeX runtime jar.
-dontwarn com.gabribu.spitify.**
-dontwarn kotlin.**
-dontwarn kotlinx.io.**
-dontwarn kotlinx.coroutines.**
-dontwarn kotlinx.serialization.**
-dontwarn com.metrolist.innertubex.**
-dontwarn io.ktor.**

# Keep all InnerTube Search, Browse, and Music JSON data models
-keep @androidx.annotation.Keep class * { *; }
-keepclassmembers @androidx.annotation.Keep class * { *; }
-keep class com.gabribu.spitify.data.music.** { *; }
-keepclassmembers class com.gabribu.spitify.data.music.** { *; }
-keep class com.gabribu.spitify.data.podcast.** { *; }
-keepclassmembers class com.gabribu.spitify.data.podcast.** { *; }

# Keep data layer classes accessed via Hilt and reflection
-keep class com.gabribu.spitify.data.** { *; }
-keepclassmembers class com.gabribu.spitify.data.** { *; }
-keep class com.gabribu.spitify.data.addon.** { *; }
-keepclassmembers class com.gabribu.spitify.data.addon.** { *; }
-keep class com.gabribu.spitify.data.analysis.** { *; }
-keepclassmembers class com.gabribu.spitify.data.analysis.** { *; }
-keep class com.gabribu.spitify.data.artwork.** { *; }
-keepclassmembers class com.gabribu.spitify.data.artwork.** { *; }
-keep class com.gabribu.spitify.data.autoeq.** { *; }
-keepclassmembers class com.gabribu.spitify.data.autoeq.** { *; }
-keep class com.gabribu.spitify.data.plugin.** { *; }
-keepclassmembers class com.gabribu.spitify.data.plugin.** { *; }
-keep class com.gabribu.spitify.data.podcast.** { *; }
-keepclassmembers class com.gabribu.spitify.data.podcast.** { *; }
-keep class com.gabribu.spitify.data.queue.** { *; }
-keepclassmembers class com.gabribu.spitify.data.queue.** { *; }
-keep class com.gabribu.spitify.data.recognition.** { *; }
-keepclassmembers class com.gabribu.spitify.data.recognition.** { *; }
-keep class com.gabribu.spitify.data.recommend.** { *; }
-keepclassmembers class com.gabribu.spitify.data.recommend.** { *; }
-keep class com.gabribu.spitify.data.repository.** { *; }
-keepclassmembers class com.gabribu.spitify.data.repository.** { *; }
-keep class com.gabribu.spitify.data.scrobbler.** { *; }
-keepclassmembers class com.gabribu.spitify.data.scrobbler.** { *; }
-keep class com.gabribu.spitify.data.story.** { *; }
-keepclassmembers class com.gabribu.spitify.data.story.** { *; }
-keep class com.gabribu.spitify.data.generate.** { *; }
-keepclassmembers class com.gabribu.spitify.data.generate.** { *; }
-keep class com.gabribu.spitify.data.music.** { *; }
-keepclassmembers class com.gabribu.spitify.data.music.** { *; }
-keep class com.gabribu.spitify.data.ytmusic.** { *; }
-keepclassmembers class com.gabribu.spitify.data.ytmusic.** { *; }
-keep class com.gabribu.spitify.data.playlist.** { *; }
-keepclassmembers class com.gabribu.spitify.data.playlist.** { *; }
-keep class com.gabribu.spitify.data.download.** { *; }
-keepclassmembers class com.gabribu.spitify.data.download.** { *; }
-keep class com.gabribu.spitify.data.local.** { *; }
-keepclassmembers class com.gabribu.spitify.data.local.** { *; }
-keep class com.gabribu.spitify.data.lossless.** { *; }
-keepclassmembers class com.gabribu.spitify.data.lossless.** { *; }
-keep class com.gabribu.spitify.data.canvas.** { *; }
-keepclassmembers class com.gabribu.spitify.data.canvas.** { *; }

# Keep playback layer
-keep class com.gabribu.spitify.playback.** { *; }
-keepclassmembers class com.gabribu.spitify.playback.** { *; }
-keep class com.gabribu.spitify.playback.automix.** { *; }
-keepclassmembers class com.gabribu.spitify.playback.automix.** { *; }
-keep class com.gabribu.spitify.playback.haptics.** { *; }
-keepclassmembers class com.gabribu.spitify.playback.haptics.** { *; }
-keep class com.gabribu.spitify.playback.cast.** { *; }
-keepclassmembers class com.gabribu.spitify.playback.cast.** { *; }
-keep class com.gabribu.spitify.playback.usb.** { *; }
-keepclassmembers class com.gabribu.spitify.playback.usb.** { *; }
-keep class com.gabribu.spitify.playback.resolve.** { *; }
-keepclassmembers class com.gabribu.spitify.playback.resolve.** { *; }

# Keep UI layer
-keep class com.gabribu.spitify.ui.** { *; }
-keepclassmembers class com.gabribu.spitify.ui.** { *; }
-keep class com.gabribu.spitify.ui.player.** { *; }
-keepclassmembers class com.gabribu.spitify.ui.player.** { *; }
-keep class com.gabribu.spitify.ui.settings.** { *; }
-keepclassmembers class com.gabribu.spitify.ui.settings.** { *; }
-keep class com.gabribu.spitify.ui.navigation.** { *; }
-keepclassmembers class com.gabribu.spitify.ui.navigation.** { *; }
-keep class com.gabribu.spitify.ui.shell.** { *; }
-keepclassmembers class com.gabribu.spitify.ui.shell.** { *; }
-keep class com.gabribu.spitify.ui.theme.** { *; }
-keepclassmembers class com.gabribu.spitify.ui.theme.** { *; }
-keep class com.gabribu.spitify.ui.common.** { *; }
-keepclassmembers class com.gabribu.spitify.ui.common.** { *; }
-keep class com.gabribu.spitify.ui.feed.** { *; }
-keepclassmembers class com.gabribu.spitify.ui.feed.** { *; }
-keep class com.gabribu.spitify.ui.home.** { *; }
-keepclassmembers class com.gabribu.spitify.ui.home.** { *; }
-keep class com.gabribu.spitify.ui.genres.** { *; }
-keepclassmembers class com.gabribu.spitify.ui.genres.** { *; }
-keep class com.gabribu.spitify.ui.generate.** { *; }
-keepclassmembers class com.gabribu.spitify.ui.generate.** { *; }
-keep class com.gabribu.spitify.ui.podcast.** { *; }
-keepclassmembers class com.gabribu.spitify.ui.podcast.** { *; }
-keep class com.gabribu.spitify.ui.recognition.** { *; }
-keepclassmembers class com.gabribu.spitify.ui.recognition.** { *; }
-keep class com.gabribu.spitify.ui.auth.** { *; }
-keepclassmembers class com.gabribu.spitify.ui.auth.** { *; }
-keep class com.gabribu.spitify.ui.album.** { *; }
-keepclassmembers class com.gabribu.spitify.ui.album.** { *; }
-keep class com.gabribu.spitify.ui.artist.** { *; }
-keepclassmembers class com.gabribu.spitify.ui.artist.** { *; }
-keep class com.gabribu.spitify.ui.playlist.** { *; }
-keepclassmembers class com.gabribu.spitify.ui.playlist.** { *; }
-keep class com.gabribu.spitify.ui.download.** { *; }
-keepclassmembers class com.gabribu.spitify.ui.download.** { *; }

# Keep widget layer
-keep class com.gabribu.spitify.widget.** { *; }
-keepclassmembers class com.gabribu.spitify.widget.** { *; }
-keep class com.gabribu.spitify.widget.wave.** { *; }
-keepclassmembers class com.gabribu.spitify.widget.wave.** { *; }

# Keep diagnostics
-keep class com.gabribu.spitify.diagnostics.** { *; }
-keepclassmembers class com.gabribu.spitify.diagnostics.** { *; }

# Keep presence
-keep class com.gabribu.spitify.presence.** { *; }
-keepclassmembers class com.gabribu.spitify.presence.** { *; }


# Keep Media3 FFmpeg extension classes constructed directly or via reflection.
-keep class androidx.media3.decoder.ffmpeg.FfmpegAudioRenderer { *; }
-keep class androidx.media3.decoder.ffmpeg.FfmpegLibrary { *; }

# ML Kit Barcode Scanning & Google Play Services CodeScanner / Vision
-keep class com.google.mlkit.** { *; }
-keepclassmembers class com.google.mlkit.** { *; }
-dontwarn com.google.mlkit.**

-keep class com.google.android.gms.mlkit.** { *; }
-keepclassmembers class com.google.android.gms.mlkit.** { *; }
-dontwarn com.google.android.gms.mlkit.**

-keep class com.google.android.gms.vision.** { *; }
-keepclassmembers class com.google.android.gms.vision.** { *; }
-dontwarn com.google.android.gms.vision.**

-keep class com.google.android.gms.tasks.** { *; }
-dontwarn com.google.android.gms.tasks.**

# CameraX (androidx.camera)
-keep class androidx.camera.** { *; }
-keepclassmembers class androidx.camera.** { *; }
-dontwarn androidx.camera.**

# Network, WebSockets, Ktor, OkHttp, Retrofit & JSON Serialization
-keep class okhttp3.** { *; }
-keepclassmembers class okhttp3.** { *; }
-keep class okio.** { *; }
-keepclassmembers class okio.** { *; }
-keep class retrofit2.** { *; }
-keepclassmembers class retrofit2.** { *; }
-keep class com.google.gson.** { *; }
-keepclassmembers class com.google.gson.** { *; }
-keep class com.squareup.moshi.** { *; }
-keepclassmembers class com.squareup.moshi.** { *; }
-keep class kotlinx.serialization.** { *; }
-keepclassmembers class kotlinx.serialization.** { *; }
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn retrofit2.**
-dontwarn com.google.gson.**
-dontwarn com.squareup.moshi.**

# Shrink and optimize, but do not rename classes/members. Spitify is open
# source, so renaming hides nothing, and the scrambled single-letter names
# (a.b.c) are what Huorong's static TrojanDropper/Android.Agent heuristic
# matched: the unobfuscated rawRelease build of the same code scans clean.
-dontobfuscate
