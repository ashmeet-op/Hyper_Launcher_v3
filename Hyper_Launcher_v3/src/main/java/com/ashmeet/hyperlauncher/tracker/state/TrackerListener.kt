package com.ashmeet.hyperlauncher.tracker.state

interface TrackerListener {
    fun onProgressStarted()
    fun onProgressUpdated(progress: Int, resid: Int, vararg va: Any?)
    fun onProgressEnded()
}
