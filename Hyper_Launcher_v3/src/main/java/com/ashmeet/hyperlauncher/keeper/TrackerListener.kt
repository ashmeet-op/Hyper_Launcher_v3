package com.ashmeet.hyperlauncher.keeper

interface TrackerListener {
    fun onProgressStarted()
    fun onProgressUpdated(progress: Int, resid: Int, vararg va: Any?)
    fun onProgressEnded()
}
