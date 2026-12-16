package com.ashmeet.hyperlauncher.context

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.os.Process
import com.ashmeet.hyperbackend.game.GameActivity
import com.ashmeet.hyperbackend.game.GameActivity.INTENT_LAUNCH_CLASSPATH
import com.ashmeet.hyperbackend.game.GameActivity.INTENT_LAUNCH_VERSION
import com.ashmeet.hyperlauncher.tasks.HyperExtras
import com.ashmeet.hyperlauncher.extra.ExtraConstants
import com.ashmeet.hyperlauncher.extra.ExtraCore
import com.ashmeet.hyperlauncher.tracker.state.TrackerKeeper
import com.ashmeet.hyperlauncher.utils.HyperUtils
import com.ashmeet.hyperlauncher.utils.NotificationUtils
import net.ashmeet.hyperlauncher.R
import java.io.File

class ContextAwareDoneListener(
    baseContext: Context,
    versionId: String
) : HyperExtras.DoneListener, ContextExecutorTask {

    private val mErrorString: String = baseContext.getString(R.string.mc_download_failed)
    private val mNormalizedVersionid: String = versionId
    private var classpath: Array<File>? = null

    private fun createGameStartIntent(context: Context): Intent {
        val mainIntent = Intent(context, GameActivity::class.java).apply {
            putExtra(INTENT_LAUNCH_VERSION, mNormalizedVersionid)
            putExtra(INTENT_LAUNCH_CLASSPATH, classpath)
            (ExtraCore.consumeValue(ExtraConstants.QUICK_PLAY_WORLD) as? String)?.let {
                putExtra(GameActivity.INTENT_QUICK_PLAY_WORLD, it)
            }
            (ExtraCore.consumeValue(ExtraConstants.QUICK_PLAY_SERVER) as? String)?.let {
                putExtra(GameActivity.INTENT_QUICK_PLAY_SERVER, it)
            }
            addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP)
        }
        return mainIntent
    }

    override fun onDownloadDone(classpath: Array<File>?) {
        this.classpath = classpath
        TrackerKeeper.waitUntilDone { ContextExecutor.execute(this) }
    }

    override fun onDownloadFailed(throwable: Throwable?) {
        HyperUtils.showErrorRemote(mErrorString, throwable ?: Exception(mErrorString))
    }

    override fun executeWithActivity(activity: Activity) {
        try {
            val gameStartIntent = createGameStartIntent(activity)
            activity.startActivity(gameStartIntent)
            activity.finish()
            Process.killProcess(Process.myPid())
        } catch (e: Throwable) {
            HyperUtils.showError(activity.baseContext, e)
        }
    }

    override fun executeWithApplication(context: Context) {
        val gameStartIntent = createGameStartIntent(context)

        NotificationUtils.sendBasicNotification(
            context,
            R.string.notif_download_finished,
            R.string.notif_download_finished_desc,
            gameStartIntent,
            NotificationUtils.PENDINGINTENT_CODE_GAME_START,
            NotificationUtils.NOTIFICATION_ID_GAME_START
        )
    }
}
