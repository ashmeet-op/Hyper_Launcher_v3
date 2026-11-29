package com.ashmeet.hyperlauncher.context

import android.content.Context

interface ContextExecutorTask : ActivityRunnable {
    fun executeWithApplication(context: Context)
}
