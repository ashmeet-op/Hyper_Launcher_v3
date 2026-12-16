package com.ashmeet.hyperlauncher.downloader

import java.io.IOException

abstract class DownloaderTask(
    protected val mMetadata: TaskMetadata,
    protected val mDownloader: Downloader
) : Runnable {

    override fun run() {
        try {
            performTask()
        } catch (e: IOException) {
            mDownloader.taskException(e)
        }
    }

    @Throws(IOException::class)
    protected abstract fun performTask()
}
