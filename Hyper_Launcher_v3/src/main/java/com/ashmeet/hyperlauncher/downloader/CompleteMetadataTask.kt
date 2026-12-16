package com.ashmeet.hyperlauncher.downloader

import android.os.Build
import android.util.Log
import com.ashmeet.hyperlauncher.mirrors.DownloadMirror
import com.ashmeet.hyperlauncher.screens.settings.preferences.LauncherPreferences
import java.io.IOException
import java.net.URL

class CompleteMetadataTask(metadata: TaskMetadata, hostDownloader: Downloader) : DownloaderTask(metadata, hostDownloader) {

    @Throws(IOException::class)
    override fun performTask() {
        if (mMetadata is AcquireableTaskMetadata) {
            mMetadata.acquireMetadata()
            if (mMetadata.url == null) throw IOException("Metadata acquisition did not supply the URL!")
        }
        if (mMetadata.url != null) {
            getFileSize()
            getLibrarySha1Hash()
        }
        if (mMetadata.size == -1L) {
            mDownloader.disableSizeCounter()
        }
        mDownloader.fileComplete()
    }

    private fun getLibrarySha1Hash() {
        if (mMetadata.sha1Hash != null) return
        if (mMetadata.mirrorType != DownloadMirror.DOWNLOAD_CLASS_LIBRARIES) return
        if (!LauncherPreferences.PREF_VERIFY_FILES) return

        val path = mMetadata.path
        if (LauncherPreferences.PREF_RAPID_START && mMetadata.size != -1L && path != null && path.length() == mMetadata.size) return

        try {
            val urlStr = mMetadata.url?.toString() ?: return
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                mMetadata.sha1Hash = mDownloader.downloadString(URL("$urlStr.sha1"))
            }
        } catch (e: IOException) {
            val name = mMetadata.path?.name ?: "unknown"
            Log.i("CompleteMetadataTask", "Failed to get server hash for $name: ${e.message}")
        }
    }

    private fun getFileSize() {
        if (mMetadata.size != -1L) return
        try {
            val url = mMetadata.url ?: return
            mMetadata.size = mDownloader.getFileContentLength(url)
            val name = mMetadata.path?.name ?: "unknown"
            Log.i("CompleteMetadataTask", "Got size: ${mMetadata.size} for $name")
        } catch (e: IOException) {
            val name = mMetadata.path?.name ?: "unknown"
            Log.i("CompleteMetadataTask", "Failed to get size for $name", e)
        }
    }

    companion object {
        fun shouldCompleteMetadata(metadata: TaskMetadata): Boolean {
            return metadata is AcquireableTaskMetadata ||
                    (metadata.sha1Hash == null && metadata.mirrorType == DownloadMirror.DOWNLOAD_CLASS_LIBRARIES) ||
                    metadata.size == -1L
        }
    }
}
