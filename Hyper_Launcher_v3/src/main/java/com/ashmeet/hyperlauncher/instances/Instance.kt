package com.ashmeet.hyperlauncher.instances

import android.graphics.Bitmap
import android.os.Build
import android.util.Log
import com.ashmeet.hyperlauncher.screens.settings.preferences.LauncherPreferences
import com.ashmeet.hyperlauncher.utils.HyperUtils
import com.ashmeet.hyperlauncher.utils.horizon.HorizonUtils
import java.io.File
import java.io.FileOutputStream
import java.io.IOException

open class Instance : DisplayInstance {
    @JvmField
    var installer: InstanceInstaller? = null
    @JvmField
    var renderer: String? = null
    @JvmField
    var jvmArgs: String? = null
    @JvmField
    var argsMode: Int = 0
    @JvmField
    var selectedRuntime: String? = null
    @JvmField
    var controlLayout: String? = null
    @JvmField
    var sharedData: Boolean = false
    @JvmField
    var hyperClientVersion: String? = null
    @JvmField
    var forceHorizon: Boolean = false

    internal constructor() : super()

    override fun sanitize() {
        super.sanitize()
        sanitizeArgs()
    }

    private fun sanitizeArgs() {
        if (argsMode > ARGS_MODE_LAST) {
            argsMode = 0
            jvmArgs = null
        }
    }

    @Throws(IOException::class)
    override fun write() {
        super.write()
    }

    override fun maybeWrite() {
        try {
            write()
        } catch (e: IOException) {
            Log.e("Instance", "Failed to write", e)
        }
    }

    @Throws(IOException::class)
    fun encodeNewIcon(bitmap: Bitmap) {
        FileOutputStream(getInstanceIconLocation()).use { fileOutputStream ->
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                bitmap.compress(
                    Bitmap.CompressFormat.WEBP_LOSSY,
                    60,
                    fileOutputStream,
                )
            }
        }
    }

    val launchRenderer: String
        get() {
            if (HyperUtils.isValidString(renderer)) return renderer!!
            return LauncherPreferences.PREF_RENDERER
        }

    val launchArgs: String
        get() {
            val customArgs = LauncherPreferences.PREF_CUSTOM_JAVA_ARGS ?: ""
            if (!HyperUtils.isValidString(jvmArgs)) return customArgs
            return when (argsMode) {
                ARGS_MODE_REPLACE -> jvmArgs!!
                ARGS_MODE_MERGE_DEFAULT_FIRST -> "$customArgs $jvmArgs"
                ARGS_MODE_MERGE_INSTANCE_FIRST -> "$jvmArgs $customArgs"
                else -> throw RuntimeException("Unknown value for argsMode: $argsMode")
            }
        }

    val launchControls: String
        get() {
            if (!HyperUtils.isValidString(controlLayout)) return LauncherPreferences.PREF_DEFAULTCTRL_PATH
            return HyperUtils.CTRLMAP_PATH.toString() + "/" + controlLayout
        }

    val gameDirectory: File
        get() {
            if (!sharedData) return mInstanceRoot!!
            return (if (HorizonUtils.isHorizonInstance(versionId, selectedRuntime)) {
                Instances.HORIZON_SHARED_DIRECTORY
            } else {
                Instances.SHARED_DATA_DIRECTORY
            })
    }

    companion object {
        const val ARGS_MODE_REPLACE = 0
        const val ARGS_MODE_MERGE_DEFAULT_FIRST = 1
        const val ARGS_MODE_MERGE_INSTANCE_FIRST = 2
        const val ARGS_MODE_LAST = ARGS_MODE_MERGE_INSTANCE_FIRST

        const val VERSION_LATEST_RELEASE = "latest_release"
        const val VERSION_LATEST_SNAPSHOT = "latest_snapshot"
    }
}
