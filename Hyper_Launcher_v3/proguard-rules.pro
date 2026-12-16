# Add project specific ProGuard rules here.
# By default, the flags in this file are appended to flags specified
# in C:\tools\adt-bundle-windows-x86_64-20131030\sdk/tools/proguard/proguard-android.txt
# You can edit the include path and order by changing the proguardFiles
# directive in build.gradle.
#
# For more details, see
#   http://developer.android.com/guide/developing/tools/proguard.html

# General optimization settings
-allowaccessmodification
-repackageclasses ''

# The "Reverse" Approach: Keep everything outside com.ashmeet.hyperlauncher intact
# This allows R8 to shrink, optimize, and obfuscate only com.ashmeet.hyperlauncher
-keep class com.ashmeet.hyperbackend.** { *; }
-keep class git.artdeell.** { *; }
-keep class git.mojo.** { *; }
-keep class com.ashmeet.hyperlauncher.filemanager.** { *; }


# We use Reflection on the builder to avoid creating too many objects
 -keep class net.objecthunter.exp4j.ExpressionBuilder**
 -keepclassmembers class net.objecthunter.exp4j.ExpressionBuilder** {
    *;
 }
# Option screens
-keep class com.ashmeet.hyperlauncher.fragments.settings.LauncherPreferenceFragment { *; }
-keep class com.ashmeet.hyperlauncher.fragments.settings.LauncherPreferenceJavaFragment { *; }
-keep class com.ashmeet.hyperlauncher.fragments.settings.LauncherPreferenceVideoFragment { *; }
-keep class com.ashmeet.hyperlauncher.fragments.settings.LauncherPreferenceControlFragment { *; }
-keep class com.ashmeet.hyperlauncher.fragments.settings.LauncherPreferenceAppearanceFragment { *; }
-keep class com.ashmeet.hyperlauncher.fragments.settings.LauncherPreferenceRecorderFragment { *; }
-keep class com.ashmeet.hyperlauncher.fragments.settings.LauncherPreferenceExperimentalFragment { *; }
-keep class com.ashmeet.hyperlauncher.fragments.settings.LauncherPreferenceMiscellaneousFragment { *; }

# Minecraft and Launcher JSON classes (GSON mapping and Reflection)
-keep class com.ashmeet.hyperbackend.JVersionList** { *; }
-keep class com.ashmeet.hyperbackend.modloaders.** { *; }
-keep class com.ashmeet.hyperlauncher.instances.** { *; }
-keep class com.ashmeet.hyperlauncher.authenticator.** { *; }
-keep class com.ashmeet.hyperlauncher.vulkan.** { *; }
-keep class com.ashmeet.hyperlauncher.modloaders.** { *; }
-keep class com.ashmeet.hyperlauncher.value.** { *; }
-keepclassmembers class com.ashmeet.hyperlauncher.value.** { *; }
-keep class com.ashmeet.hyperlauncher.downloader.metadata.** { *; }
-keepclassmembers class com.ashmeet.hyperlauncher.downloader.metadata.** { *; }
-keep class com.ashmeet.hyperlauncher.downloader.** { *; }

# JNI keep rules
-keep class git.artdeell.dnbootstrap.glfw.GLFW { *; }
-keep class git.mojo.sdl.SDLActivity {
    public static boolean sendMessage(int, int);
    public static void manualBackButton();
    public static boolean showTextInput(int, int, int, int, int);
}

# ASM and Bytecode Injectors
-keep class org.objectweb.asm.** { *; }
-keep class org.angelauramc.methodsInjectorAgent.** { *; }
-keep class java.lang.instrument.** { *; }

# Keep AWT/Swing classes if they are bundled (common issue in PojavLauncher)
-keep class java.awt.** { *; }
-keep class javax.swing.** { *; }
-dontwarn java.awt.**
-dontwarn javax.swing.**

# Gson rules
-keepattributes *Annotation*
-keep class com.google.gson.reflect.TypeToken
-keep class * extends com.google.gson.TypeAdapter
-keep class com.google.gson.stream.**
-keep class com.ashmeet.hyperbackend.** {
    @com.google.gson.annotations.SerializedName <fields>;
}

# Coil
-keep class coil.** { *; }
-dontwarn coil.**

# Ktor
#noinspection ExpensiveKeepRuleInspection
-keep class io.ktor.** { *; }
-dontwarn io.ktor.**

# Zstd-jni (Distant Horizons)
-keep class com.github.luben.zstd.** { *; }
-dontwarn com.github.luben.zstd.**

# ByteHook / ShadowHook
-dontwarn com.bytedance.shadowhook.**
-keep class com.bytedance.android.bytehook.** { *; }

# Prevent enum obfuscation for Gson compatibility
-keepclassmembers enum * { *; }

# Discord Social SDK Java glue + bundled WebRTC classes
-keep class com.discord.** { *; }
-dontwarn com.discord.**
-dontwarn org.webrtc.**
-keep class net.kdt.pojavlaunch.discord.DiscordSdkBridge { *; }

# Horizon Android JNI integration classes and callbacks
-keep class dev.horizon.android.** {
    *;
}
-keepclassmembers class dev.horizon.android.** {
    *;
}
-dontwarn dev.horizon.android.**

# AWT Bridge JNI
-keep class com.ashmeet.hyperlauncher.awt.AWTBridge { *; }



