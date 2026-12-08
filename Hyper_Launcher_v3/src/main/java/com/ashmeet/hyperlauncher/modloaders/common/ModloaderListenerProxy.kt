package com.ashmeet.hyperlauncher.modloaders.common

import java.io.File

class ModloaderListenerProxy : ModloaderDownloadListener {
    companion object {
        const val PROXY_RESULT_NONE = -1
        const val PROXY_RESULT_FINISHED = 0
        const val PROXY_RESULT_NOT_AVAILABLE = 1
        const val PROXY_RESULT_ERROR = 2
    }

    private var mDestinationListener: ModloaderDownloadListener? = null
    private var mProxyResultObject: Any? = null
    private var mProxyResult = PROXY_RESULT_NONE

    @Synchronized
    override fun onDownloadFinished(downloadedFile: File?) {
        val listener = mDestinationListener
        if (listener != null) {
            listener.onDownloadFinished(downloadedFile)
        } else {
            mProxyResult = PROXY_RESULT_FINISHED
            mProxyResultObject = downloadedFile
        }
    }

    @Synchronized
    override fun onDataNotAvailable() {
        val listener = mDestinationListener
        if (listener != null) {
            listener.onDataNotAvailable()
        } else {
            mProxyResult = PROXY_RESULT_NOT_AVAILABLE
            mProxyResultObject = null
        }
    }

    @Synchronized
    override fun onDownloadError(e: Exception) {
        val listener = mDestinationListener
        if (listener != null) {
            listener.onDownloadError(e)
        } else {
            mProxyResult = PROXY_RESULT_ERROR
            mProxyResultObject = e
        }
    }

    @Synchronized
    fun attachListener(listener: ModloaderDownloadListener) {
        when (mProxyResult) {
            PROXY_RESULT_FINISHED -> listener.onDownloadFinished(mProxyResultObject as? File)
            PROXY_RESULT_NOT_AVAILABLE -> listener.onDataNotAvailable()
            PROXY_RESULT_ERROR -> (mProxyResultObject as? Exception)?.let { listener.onDownloadError(it) }
        }
        mDestinationListener = listener
    }

    @Synchronized
    fun detachListener() {
        mDestinationListener = null
    }
}
