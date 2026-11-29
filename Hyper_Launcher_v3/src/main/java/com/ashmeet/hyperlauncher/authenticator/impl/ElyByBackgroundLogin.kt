package com.ashmeet.hyperlauncher.authenticator.impl

import android.util.Log
import com.ashmeet.hyperlauncher.activity.PojavApplication.Companion.sExecutorService
import com.ashmeet.hyperlauncher.authenticator.AuthType
import com.ashmeet.hyperlauncher.authenticator.BackgroundLogin
import com.ashmeet.hyperlauncher.authenticator.accounts.Account
import com.ashmeet.hyperlauncher.authenticator.accounts.Accounts
import com.ashmeet.hyperlauncher.authenticator.listener.LoginListener
import com.ashmeet.hyperlauncher.authenticator.model.OAuthTokenResponse
import com.ashmeet.hyperlauncher.tracker.TrackerLayout
import com.ashmeet.hyperlauncher.utils.HyperUtils
import java.io.IOException
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.Callable

class ElyByBackgroundLogin private constructor() : BackgroundLogin {
    private var mOAuthData: OAuthTokenResponse? = null
    private var mAccountInfo: ElyAccountInfo? = null
    private var mExpiresAt: Long = 0

    private fun acquireAccountDetails(
        loginListener: LoginListener,
        continuation: Callable<Void?>,
        code: String?,
        isRefresh: Boolean
    ) {
        TrackerLayout.setTracker(TrackerLayout.AUTHENTICATE, 0)
        sExecutorService.execute {
            loginListener.setMaxLoginProgress(2)
            try {
                notifyProgress(loginListener, 1)
                acquireTokens(isRefresh, code)
                notifyProgress(loginListener, 2)
                mAccountInfo = acquireAccountData(mOAuthData?.accessToken ?: "")
                continuation.call()
            } catch (e: Exception) {
                Log.e("MicroAuth", "Exception thrown during authentication", e)
                HyperUtils.runOnUiThread { loginListener.onLoginError(e) }
            }
            TrackerLayout.clearTracker(TrackerLayout.AUTHENTICATE)
        }
    }

    private fun fillAccount(acc: Account) {
        acc.expiresAt = mExpiresAt
        acc.authType = AuthType.ELY_BY
        acc.accessToken = mOAuthData?.accessToken ?: "0"
        acc.refreshToken = mOAuthData?.refreshToken ?: "0"
        acc.username = mAccountInfo?.username ?: "Steve"
        acc.profileId = mAccountInfo?.uuid ?: "00000000-0000-0000-0000-000000000000"
        acc.xuid = null
        acc.updateSkinFace()
    }

    override fun createAccount(loginListener: LoginListener, code: String?) {
        acquireAccountDetails(loginListener, {
            val account = Accounts.create { acc -> fillAccount(acc) }
            Accounts.setCurrent(account)
            HyperUtils.runOnUiThread { loginListener.onLoginDone(account) }
            null
        }, code, false)
    }

    override fun refreshAccount(loginListener: LoginListener, account: Account) {
        acquireAccountDetails(loginListener, {
            fillAccount(account)
            account.save()
            HyperUtils.runOnUiThread { loginListener.onLoginDone(account) }
            null
        }, account.refreshToken, true)
    }

    @Throws(IOException::class)
    private fun acquireTokens(isRefresh: Boolean, code: String?) {
        val url = URL(authTokenUrl)
        Log.i("MicrosoftLogin", "isRefresh=$isRefresh, authCode= $code")

        val formData = CommonLoginUtils.convertToFormData(
            "client_id", "mojolauncher2",
            "client_secret", "o14Zb2Zzj0_k6o4kN0t1mIEhoQxeayn8hYi5VSX2q3NXrdQm5T2Q6wqsCfpv1vhu",
            "redirect_uri", "internalredirect://complete",
            if (isRefresh) "refresh_token" else "code", code ?: "",
            "grant_type", if (isRefresh) "refresh_token" else "authorization_code"
        )
        mOAuthData = CommonLoginUtils.exchangeAuthCode(url, formData)
        mExpiresAt = (mOAuthData?.expiresIn ?: 0) * 1000 + System.currentTimeMillis()
    }

    @Throws(IOException::class)
    private fun acquireAccountData(accessToken: String): ElyAccountInfo {
        val url = URL(accountInfoUrl)
        val conn = url.openConnection() as HttpURLConnection
        conn.setRequestProperty("Authorization", "Bearer $accessToken")
        conn.useCaches = false
        conn.connect()
        return if (conn.responseCode in 200..<300) {
            try {
                conn.inputStream.use { inputStream ->
                    InputStreamReader(inputStream).use { reader ->
                        HyperUtils.GLOBAL_GSON.fromJson(reader, ElyAccountInfo::class.java)
                    }
                }
            } finally {
                conn.disconnect()
            }
        } else {
            throw CommonLoginUtils.getResponseThrowable(conn)
        }
    }

    private fun notifyProgress(listener: LoginListener, step: Int) {
        HyperUtils.runOnUiThread { listener.onLoginProgress(step) }
        TrackerLayout.setTracker(TrackerLayout.AUTHENTICATE, step * 50)
    }

    private class ElyAccountInfo {
        var uuid: String? = null
        var username: String? = null
    }

    companion object {
        @JvmField
        val CREATOR: BackgroundLogin.Creator = object : BackgroundLogin.Creator {
            override fun create(): BackgroundLogin = ElyByBackgroundLogin()
        }

        private const val authTokenUrl = "https://account.ely.by/api/oauth2/v1/token"
        private const val accountInfoUrl = "https://account.ely.by/api/account/v1/info"
    }
}
