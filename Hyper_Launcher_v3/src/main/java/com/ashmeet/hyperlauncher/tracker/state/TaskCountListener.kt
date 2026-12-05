package com.ashmeet.hyperlauncher.tracker.state

fun interface TaskCountListener {
    fun onUpdateTaskCount(taskCount: Int): Boolean
}
