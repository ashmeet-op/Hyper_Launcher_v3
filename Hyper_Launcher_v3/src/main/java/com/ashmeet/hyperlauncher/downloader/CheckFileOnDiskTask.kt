package com.ashmeet.hyperlauncher.downloader

import com.ashmeet.hyperlauncher.screens.settings.preferences.LauncherPreferences
import com.ashmeet.hyperlauncher.utils.HashUtils
import java.io.IOException

class CheckFileOnDiskTask : DownloaderTask {
    private val mAfterDownload: Boolean

    constructor(metadata: TaskMetadata, hostDownloader: Downloader) : super(metadata, hostDownloader) {
        this.mAfterDownload = false
    }

    constructor(metadata: TaskMetadata, hostDownloader: Downloader, afterDownload: Boolean) : super(metadata, hostDownloader) {
        this.mAfterDownload = afterDownload
    }

    @Throws(IOException::class)
    override fun performTask() {
        val checkResult = checkFile()
        if (checkResult) {
            if (!mAfterDownload) mDownloader.addSize(mMetadata.size)
            mDownloader.fileComplete()
        } else {
            if (!mAfterDownload) {
                mDownloader.submitFileForDownload(mMetadata)
            } else {
                throw IOException("Failed to verify $mMetadata")
            }
        }
    }

    @Throws(IOException::class)
    private fun checkFile(): Boolean {
        val localFile = mMetadata.path ?: return false
        if (!localFile.exists()) return false
        if (!LauncherPreferences.PREF_VERIFY_FILES) return true
        if (mMetadata.size != -1L) {
            if (mMetadata.size != localFile.length()) return false
            if (LauncherPreferences.PREF_RAPID_START && !mAfterDownload) return true
        }
        val hash = mMetadata.sha1Hash
        return hash == null || HashUtils.compareSHA1(localFile, hash)
    }
}
