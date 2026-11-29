package com.ashmeet.hyperlauncher.runner

import android.app.Activity

fun interface ActivityRunnable {
    fun executeWithActivity(activity: Activity)
}
