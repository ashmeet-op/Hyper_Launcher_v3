package com.ashmeet.hyperlauncher.modloaders.common

import java.io.File

interface ModloaderDownloadListener {
    fun onDownloadFinished(downloadedFile: File?)
    fun onDataNotAvailable()
    fun onDownloadError(e: Exception)
}
