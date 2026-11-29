package com.ashmeet.hyperlauncher.context

import android.app.Activity

fun interface ActivityRunnable {
    fun executeWithActivity(activity: Activity)
}
