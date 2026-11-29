package com.ashmeet.hyperlauncher.mirrors

import com.ashmeet.hyperlauncher.screens.settings.preferences.LauncherPreferences
import com.ashmeet.hyperlauncher.utils.DownloadUtils
import java.io.File
import java.io.IOException
import java.net.MalformedURLException

object DownloadMirror {
    const val DOWNLOAD_CLASS_NONE = -1
    const val DOWNLOAD_CLASS_LIBRARIES = 0
    const val DOWNLOAD_CLASS_METADATA = 1
    const val DOWNLOAD_CLASS_ASSETS = 2

    private const val URL_PROTOCOL_TAIL = "://"
    private val MIRROR_BMCLAPI = arrayOf(
        "https://bmclapi2.bangbang93.com/maven",
        "https://bmclapi2.bangbang93.com",
        "https://bmclapi2.bangbang93.com/assets"
    )

    @JvmStatic
    @Throws(IOException::class)
    fun downloadFileMirrored(downloadClass: Int, urlInput: String, outputFile: File) {
        DownloadUtils.downloadFile(getMirrorMapping(downloadClass, urlInput), outputFile)
    }

    @JvmStatic
    fun isMirrored(): Boolean {
        return LauncherPreferences.PREF_DOWNLOAD_SOURCE != "default"
    }

    private fun getMirrorSettings(): Array<String>? {
        return when (LauncherPreferences.PREF_DOWNLOAD_SOURCE) {
            "bmclapi" -> MIRROR_BMCLAPI
            else -> null
        }
    }

    @JvmStatic
    @Throws(MalformedURLException::class)
    fun getMirrorMapping(downloadClass: Int, mojangUrl: String): String {
        if (downloadClass == DOWNLOAD_CLASS_NONE) return mojangUrl
        val mirrorSettings = getMirrorSettings() ?: return mojangUrl
        val urlTail = getBaseUrlTail(mojangUrl)
        var baseUrl = mojangUrl.substring(0, urlTail)
        val path = mojangUrl.substring(urlTail)
        when (downloadClass) {
            DOWNLOAD_CLASS_ASSETS, DOWNLOAD_CLASS_METADATA -> {
                baseUrl = mirrorSettings[downloadClass]
            }
            DOWNLOAD_CLASS_LIBRARIES -> {
                if (baseUrl.endsWith("libraries.minecraft.net")) {
                    baseUrl = mirrorSettings[downloadClass]
                }
            }
        }
        return baseUrl + path
    }

    @Throws(MalformedURLException::class)
    private fun getBaseUrlTail(wholeUrl: String): Int {
        val protocolNameEnd = wholeUrl.indexOf(URL_PROTOCOL_TAIL)
        if (protocolNameEnd == -1)
            throw MalformedURLException("No protocol, or non path-based URL")
        val protocolNameEndWithTail = protocolNameEnd + URL_PROTOCOL_TAIL.length
        val hostnameEnd = wholeUrl.indexOf('/', protocolNameEndWithTail)
        if (protocolNameEndWithTail >= wholeUrl.length || hostnameEnd == protocolNameEndWithTail)
            throw MalformedURLException("No hostname")
        val finalHostnameEnd = if (hostnameEnd == -1) wholeUrl.length else hostnameEnd
        return finalHostnameEnd
    }
}
