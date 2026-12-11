package com.ashmeet.hyperlauncher.vulkan.driver

import android.util.Log
import com.ashmeet.hyperlauncher.utils.JSONUtils
import com.ashmeet.hyperlauncher.vulkan.DriverManager
import java.io.File
import java.io.IOException
import java.io.InputStream

class AdrenoDriver : DisplayDriver() {
    @JvmField var description: String? = null
    @JvmField var libraryName: String? = null

    override val mainLibrary: String?
        get() = libraryName

    companion object {
        @JvmStatic
        fun fromJson(metadata: File): AdrenoDriver? {
            return try {
                JSONUtils.readFromFile(metadata, AdrenoDriver::class.java)
            } catch (_: IOException) {
                Log.i(DriverManager.TAG, "Failed to read metadata from " + metadata.absolutePath + "!")
                null
            }
        }

        @JvmStatic
        @Throws(IOException::class)
        fun fromJson(isStream: InputStream): AdrenoDriver {
            return JSONUtils.readFromStream(isStream, AdrenoDriver::class.java)
        }
    }
}
