package com.ashmeet.hyperlauncher.context

import android.app.Activity
import android.app.Application
import android.content.Context
import com.ashmeet.hyperlauncher.utils.HyperUtils
import java.lang.ref.WeakReference

object ContextExecutor {
    private var sApplication: WeakReference<Application>? = null
    private var sActivity: WeakReference<Activity>? = null

    @JvmStatic
    val context: Context?
        get() = HyperUtils.getWeakReference(sApplication)

    @JvmStatic
    fun getContext(): Context? = context

    @JvmStatic
    fun execute(contextExecutorTask: ContextExecutorTask) {
        HyperUtils.runOnUiThread { executeOnUiThread(contextExecutorTask) }
    }

    @JvmStatic
    fun executeActivity(activityRunnable: ActivityRunnable) {
        HyperUtils.runOnUiThread {
            val activity = HyperUtils.getWeakReference(sActivity)
            if (activity != null) activityRunnable.executeWithActivity(activity)
        }
    }

    private fun executeOnUiThread(contextExecutorTask: ContextExecutorTask) {
        val activity = HyperUtils.getWeakReference(sActivity)
        if (activity != null) {
            contextExecutorTask.executeWithActivity(activity)
            return
        }
        val application = HyperUtils.getWeakReference(sApplication)
        if (application != null) {
            contextExecutorTask.executeWithApplication(application)
        } else {
            throw RuntimeException("ContextExecutor.execute() called before Application.onCreate!")
        }
    }

    @JvmStatic
    fun setActivity(activity: Activity?) {
        sActivity = if (activity != null) WeakReference(activity) else null
    }

    @JvmStatic
    fun getActivity(): Activity? {
        return HyperUtils.getWeakReference(sActivity)
    }

    @JvmStatic
    fun clearActivity() {
        sActivity?.clear()
        sActivity = null
    }

    @JvmStatic
    fun setApplication(application: Application?) {
        sApplication = if (application != null) WeakReference(application) else null
    }

    @JvmStatic
    fun clearApplication() {
        sApplication?.clear()
        sApplication = null
    }
}
