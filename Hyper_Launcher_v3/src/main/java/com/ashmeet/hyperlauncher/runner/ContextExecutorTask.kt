package com.ashmeet.hyperlauncher.runner

import android.content.Context

interface ContextExecutorTask : ActivityRunnable {
    fun executeWithApplication(context: Context)
}
