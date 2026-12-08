package com.ashmeet.hyperlauncher.utils

import android.content.Context
import android.content.Intent
import android.util.Log
import androidx.core.net.toUri

object Discord {
    private const val TAG = "Discord"

    fun safeAuthorize(context: Context) {
        try {
            val authUrl = "https://discord.com/api/oauth2/authorize?client_id=1557366086293520466&redirect_uri=hyperlauncher%3A%2F%2Fdiscord-callback&response_type=token&scope=identify%20rpc"
            val intent = Intent(Intent.ACTION_VIEW, authUrl.toUri()).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        } catch (e: Throwable) {
            Log.e(TAG, "Error during Discord authorization", e)
        }
    }
}
