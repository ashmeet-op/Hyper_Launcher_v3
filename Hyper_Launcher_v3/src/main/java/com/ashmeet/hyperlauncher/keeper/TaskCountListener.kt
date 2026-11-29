package com.ashmeet.hyperlauncher.keeper

fun interface TaskCountListener {
    fun onUpdateTaskCount(taskCount: Int): Boolean
}
