package com.ashmeet.hyperlauncher.downloader

import java.io.IOException
import java.util.concurrent.atomic.AtomicLong

class DownloadFileTask(metadata: TaskMetadata, hostDownloader: Downloader) : DownloaderTask(metadata, hostDownloader), BytesCopiedListener {
    private val mBytesDownloaded = AtomicLong()

    @Throws(IOException::class)
    override fun performTask() {
        tryDownload(0, true)
        mDownloader.submitFileForRecheck(mMetadata)
    }

    @Throws(IOException::class)
    private fun performRetry(attempt: Int, rangeAllowed: Boolean) {
        mDownloader.addSize(-mBytesDownloaded.get())
        tryDownload(attempt + 1, rangeAllowed)
    }

    @Throws(IOException::class)
    private fun tryDownload(attempt: Int, rangeAllowed: Boolean) {
        try {
            val path = mMetadata.path
            val url = mMetadata.url
            if (path == null || url == null) {
                throw IOException("Path or URL is null in DownloadFileTask")
            }
            if (!path.exists() || !rangeAllowed) {
                mBytesDownloaded.set(0)
                mDownloader.downloadFile(path, url, this)
            } else {
                val alreadyDownloaded = path.length()
                mBytesDownloaded.set(alreadyDownloaded)
                mDownloader.addSize(alreadyDownloaded)
                val newRangeAllowed = mDownloader.tryContinueDownload(path, mMetadata.size, url, this)
                if (!newRangeAllowed) performRetry(attempt, false)
            }
        } catch (e: IOException) {
            if (attempt == 5) throw e
            performRetry(attempt, rangeAllowed)
        }
    }

    override fun onBytesCopied(nbytes: Int) {
        mBytesDownloaded.getAndAdd(nbytes.toLong())
        mDownloader.addSize(nbytes.toLong())
    }
}
