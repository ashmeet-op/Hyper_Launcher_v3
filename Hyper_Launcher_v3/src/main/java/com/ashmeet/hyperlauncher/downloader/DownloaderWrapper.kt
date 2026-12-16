package com.ashmeet.hyperlauncher.downloader

import com.ashmeet.hyperlauncher.tracker.state.TrackerKeeper
import com.ashmeet.hyperlauncher.utils.HyperUtils
import com.ashmeet.hyperlauncher.utils.HyperUtils.BYTE_TO_MB
import kotlin.math.max

class DownloaderWrapper(
    private val mProgressString: Int,
    private val mProgressRecord: String
) : HyperUtils.DownloaderFeedback {

    @JvmField
    var extraString: String? = null

    override fun updateProgress(curr: Int, max: Int) {
        val va: Array<Any?> = if (extraString != null) {
            arrayOf(extraString, curr / BYTE_TO_MB, max / BYTE_TO_MB)
        } else {
            arrayOf(curr / BYTE_TO_MB, max / BYTE_TO_MB)
        }

        TrackerKeeper.submitProgress(
            mProgressRecord,
            max((curr.toFloat() / max * 100).toInt(), 0),
            mProgressString,
            *va
        )
    }
}
