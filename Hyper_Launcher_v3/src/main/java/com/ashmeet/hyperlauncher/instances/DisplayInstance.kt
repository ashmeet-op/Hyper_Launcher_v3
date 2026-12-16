package com.ashmeet.hyperlauncher.instances

import android.util.Log
import com.ashmeet.hyperlauncher.utils.JSONUtils
import java.io.File
import java.io.IOException

open class DisplayInstance {
    @JvmField
    @Transient
    var mInstanceRoot: File? = null
    @JvmField
    var name: String? = null
    @JvmField
    var versionId: String? = null
    @JvmField
    var icon: String? = null
    @JvmField
    var isPinned: Boolean = false

    internal open fun sanitize() {
        sanitizeIcon()
    }

    internal constructor()

    open fun getInstanceIconLocation(): File {
        return File(mInstanceRoot, "icon.webp")
    }

    private fun sanitizeIcon() {
        if (!InstanceIconProvider.hasStaticIcon(icon)) {
            icon = InstanceIconProvider.FALLBACK_ICON_NAME
        }
    }

    @Throws(IOException::class)
    open fun write() {
        JSONUtils.writeToFile(Instances.metadataLocation(mInstanceRoot!!), this)
    }

    open fun maybeWrite() {
        try {
            write()
        } catch (e: IOException) {
            Log.e("DisplayInstance", "Failed to write", e)
        }
    }
}
