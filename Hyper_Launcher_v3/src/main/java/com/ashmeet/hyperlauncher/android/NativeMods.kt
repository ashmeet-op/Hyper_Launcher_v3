package com.ashmeet.hyperlauncher.android

import android.content.Context
import android.content.pm.PackageManager
import java.io.File
import java.nio.charset.StandardCharsets
import java.nio.file.Files

internal object NativeMods {
    const val LIBRARY = "libhorizon_android.so"
    private const val APK = "apk"
    private const val TRIES = 2

    private fun dir(context: Context): File = File(context.filesDir, "native")

    fun chosen(context: Context, version: String?): File? {
        val dir = dir(context)
        val key = read(File(dir, "current"))
        if (key.isNullOrEmpty() || key.contains("/") || key.startsWith(".")) {
            return null
        }
        val build = File(dir, key)
        val library = File(build, LIBRARY)
        if (!library.isFile || version == null || version != read(File(build, "for"))) {
            return null
        }
        val stamp = stamp(context)
        if (stamp == null || stamp != read(File(build, APK))) {
            return null
        }
        val starts = File(dir, "starts")
        var count = 0
        try {
            count = read(starts)?.toInt() ?: 0
        } catch (_: NumberFormatException) {
            // None counted.
        }
        if (count >= TRIES) {
            setAside(dir, "The build with native mods closed twice before it showed, so Starling started without it.")
            return null
        }
        write(starts, (count + 1).toString())
        return library
    }

    fun stamp(context: Context): String? {
        return try {
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
                context.packageManager.getPackageInfo(context.packageName, PackageManager.PackageInfoFlags.of(0L)).lastUpdateTime.toString()
            } else {
                @Suppress("DEPRECATION")
                context.packageManager.getPackageInfo(context.packageName, 0).lastUpdateTime.toString()
            }
        } catch (_: PackageManager.NameNotFoundException) {
            null
        }
    }

    fun started(context: Context) {
        File(dir(context), "starts").delete()
    }

    fun failed(context: Context, why: String) {
        setAside(dir(context), "The build with native mods could not be loaded ($why), so Starling started without it.")
    }

    private fun setAside(dir: File, notice: String) {
        File(dir, "current").delete()
        File(dir, "starts").delete()
        write(File(dir, "notice"), notice)
    }

    private fun read(file: File): String? {
        return try {
            String(Files.readAllBytes(file.toPath()), StandardCharsets.UTF_8).trim()
        } catch (_: Exception) {
            null
        }
    }

    private fun write(file: File, text: String) {
        try {
            file.parentFile?.mkdirs()
            Files.write(file.toPath(), text.toByteArray(StandardCharsets.UTF_8))
        } catch (_: Exception) {
            // Best effort
        }
    }
}
