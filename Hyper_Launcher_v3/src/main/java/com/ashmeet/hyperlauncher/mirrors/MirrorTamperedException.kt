package com.ashmeet.hyperlauncher.mirrors

import android.app.Activity
import android.content.Context
import android.text.Html
import androidx.core.content.edit
import com.ashmeet.hyperbackend.lifecycle.ContextExecutorTask
import com.ashmeet.hyperlauncher.activity.ShowErrorActivity
import com.ashmeet.hyperlauncher.screens.settings.preferences.LauncherPreferences
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import net.ashmeet.hyperlauncher.R

@Suppress("unused")
class MirrorTamperedException : Exception(), ContextExecutorTask {

    override fun executeWithActivity(activity: Activity) {
        val builder = MaterialAlertDialogBuilder(activity)
        builder.setTitle(R.string.dl_tampered_manifest_title)
        builder.setMessage(Html.fromHtml(activity.getString(R.string.dl_tampered_manifest), Html.FROM_HTML_MODE_LEGACY))
        addButtons(builder)
        ShowErrorActivity.installRemoteDialogHandling(activity, builder)
        builder.show()
    }

    private fun addButtons(builder: MaterialAlertDialogBuilder) {
        builder.setPositiveButton(R.string.dl_switch_to_official_site) { _, _ ->
            requireNotNull(LauncherPreferences.DEFAULT_PREF)
            LauncherPreferences.DEFAULT_PREF!!.edit { putString("downloadSource", "default") }
            LauncherPreferences.PREF_DOWNLOAD_SOURCE = "default"
        }
        builder.setNegativeButton(R.string.dl_turn_off_manifest_checks) { _, _ ->
            requireNotNull(LauncherPreferences.DEFAULT_PREF)
            LauncherPreferences.DEFAULT_PREF!!.edit { putBoolean("verifyManifest", false)}
            LauncherPreferences.PREF_VERIFY_MANIFEST = false
        }
        builder.setNeutralButton(android.R.string.cancel) { _, _ -> }
    }

    override fun executeWithApplication(context: Context) {}

    companion object {
        private const val serialVersionUID = -7482301619612640658L
    }
}
