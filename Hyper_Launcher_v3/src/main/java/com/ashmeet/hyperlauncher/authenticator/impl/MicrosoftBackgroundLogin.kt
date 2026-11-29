package com.ashmeet.hyperlauncher.authenticator.impl

import android.util.ArrayMap
import android.util.Log
import androidx.annotation.NonNull
import com.ashmeet.hyperlauncher.activity.HyperApplication.Companion.sExecutorService
import com.ashmeet.hyperlauncher.authenticator.AuthType
import com.ashmeet.hyperlauncher.authenticator.BackgroundLogin
import com.ashmeet.hyperlauncher.authenticator.accounts.Account
import com.ashmeet.hyperlauncher.authenticator.accounts.Accounts
import com.ashmeet.hyperlauncher.authenticator.listener.LoginListener
import com.ashmeet.hyperlauncher.tracker.TrackerLayout
import com.ashmeet.hyperlauncher.utils.HyperUtils
import net.ashmeet.hyperlauncher.R
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.ProtocolException
import java.net.URL
import java.nio.charset.StandardCharsets
import java.util.Collections
import java.util.concurrent.Callable

class MicrosoftBackgroundLogin private constructor() : BackgroundLogin {
    var msRefreshToken: String? = null
    var mcName: String? = null
    var mcToken: String? = null
    var mcUuid: String? = null
    var msXsts: String? = null
    var doesOwnGame: Boolean = false
    var expiresAt: Long = 0

    private fun acquireAccountDetails(
        loginListener: LoginListener,
        continuation: Callable<Void?>,
        code: String?,
        isRefresh: Boolean
    ) {
        TrackerLayout.setTracker(TrackerLayout.AUTHENTICATE, 0)
        sExecutorService.execute {
            loginListener.setMaxLoginProgress(5)
            try {
                notifyProgress(loginListener, 1)
                val accessToken = acquireAccessToken(isRefresh, code)
                notifyProgress(loginListener, 2)
                val xboxLiveToken = acquireXBLToken(accessToken)
                notifyProgress(loginListener, 3)
                val xsts = acquireXsts(xboxLiveToken)
                notifyProgress(loginListener, 4)
                val token = acquireToken(xsts[0], xsts[1])
                notifyProgress(loginListener, 5)
                fetchOwnedItems(token)
                checkProfile(token)
                msXsts = xsts[0]
                continuation.call()
            } catch (e: Exception) {
                Log.e("MicroAuth", "Exception thrown during authentication", e)
                HyperUtils.runOnUiThread { loginListener.onLoginError(e) }
            } finally {
                TrackerLayout.clearTracker(TrackerLayout.AUTHENTICATE)
            }
        }
    }

    private fun fillAccount(acc: Account) {
        acc.xuid = msXsts
        acc.accessToken = mcToken ?: "0"
        acc.username = mcName ?: "Steve"
        acc.profileId = mcUuid ?: "00000000-0000-0000-0000-000000000000"
        acc.authType = AuthType.MICROSOFT
        acc.refreshToken = msRefreshToken ?: "0"
        acc.expiresAt = expiresAt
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
            if (doesOwnGame) fillAccount(account)
            account.save()
            HyperUtils.runOnUiThread { loginListener.onLoginDone(account) }
            null
        }, account.refreshToken, true)
    }

    @Throws(IOException::class, JSONException::class)
    private fun acquireAccessToken(isRefresh: Boolean, code: String?): String {
        val url = URL(authTokenUrl)
        Log.i("MicrosoftLogin", "isRefresh=$isRefresh, authCode= $code")

        val formData = CommonLoginUtils.convertToFormData(
            "client_id", "00000000402b5328",
            if (isRefresh) "refresh_token" else "code", code ?: "",
            "grant_type", if (isRefresh) "refresh_token" else "authorization_code",
            "redirect_url", "https://login.live.com/oauth20_desktop.srf",
            "scope", "service::user.auth.xboxlive.com::MBI_SSL"
        )

        val response = CommonLoginUtils.exchangeAuthCode(url, formData)
        msRefreshToken = response.refreshToken
        return response.accessToken ?: throw IOException("Access token is null")
    }

    @Throws(IOException::class, JSONException::class)
    private fun acquireXBLToken(accessToken: String): String {
        val url = URL(xblAuthUrl)

        val data = JSONObject()
        val properties = JSONObject()
        properties.put("AuthMethod", "RPS")
        properties.put("SiteName", "user.auth.xboxlive.com")
        properties.put("RpsTicket", accessToken)
        data.put("Properties", properties)
        data.put("RelyingParty", "http://auth.xboxlive.com")
        data.put("TokenType", "JWT")

        val req = data.toString()
        val conn = url.openConnection() as HttpURLConnection
        setCommonProperties(conn, req)
        conn.connect()

        try {
            conn.outputStream.use { wr ->
                wr.write(req.toByteArray(StandardCharsets.UTF_8))
            }
        } catch (_: IOException) {
        }
        if (conn.responseCode in 200..<300) {
            val jo = JSONObject(HyperUtils.read(conn.inputStream))
            conn.disconnect()
            Log.i("MicrosoftLogin", "Xbl Token = " + jo.getString("Token"))
            return jo.getString("Token")
        } else {
            throw CommonLoginUtils.getResponseThrowable(conn)
        }
    }

    @NonNull
    @Throws(IOException::class, JSONException::class)
    private fun acquireXsts(xblToken: String): Array<String> {
        val url = URL(xstsAuthUrl)

        val data = JSONObject()
        val properties = JSONObject()
        properties.put("SandboxId", "RETAIL")
        properties.put("UserTokens", JSONArray(Collections.singleton(xblToken)))
        data.put("Properties", properties)
        data.put("RelyingParty", "rp://api.minecraftservices.com/")
        data.put("TokenType", "JWT")

        val req = data.toString()
        Log.i("MicroAuth", req)
        val conn = url.openConnection() as HttpURLConnection
        setCommonProperties(conn, req)
        Log.i("MicroAuth", conn.requestMethod)
        conn.connect()

        try {
            conn.outputStream.use { wr ->
                wr.write(req.toByteArray(StandardCharsets.UTF_8))
            }
        } catch (_: IOException) {
        }

        when (conn.responseCode) {
            in 200..<300 -> {
                val jo = JSONObject(HyperUtils.read(conn.inputStream))
                val uhs =
                    jo.getJSONObject("DisplayClaims").getJSONArray("xui").getJSONObject(0).getString("uhs")
                val token = jo.getString("Token")
                conn.disconnect()
                Log.i("MicrosoftLogin", "Xbl Xsts = $token; Uhs = $uhs")
                return arrayOf(uhs, token)
            }
            401 -> {
                val responseContents = HyperUtils.read(conn.errorStream)
                val jo = JSONObject(responseContents)
                val xerr = jo.optLong("XErr", -1)
                val localeId = XSTS_ERRORS[xerr]
                if (localeId != null) {
                    throw PresentedException(RuntimeException(responseContents), localeId)
                }
                throw PresentedException(RuntimeException(responseContents), R.string.xerr_unknown, xerr)
            }
            else -> {
                throw CommonLoginUtils.getResponseThrowable(conn)
            }
        }
    }

    @Throws(IOException::class, JSONException::class)
    private fun acquireToken(xblUhs: String, xblXsts: String): String {
        val url = URL(mcLoginUrl)

        val data = JSONObject()
        data.put("identityToken", "XBL3.0 x=$xblUhs;$xblXsts")

        val req = data.toString()
        val conn = url.openConnection() as HttpURLConnection
        setCommonProperties(conn, req)
        conn.connect()

        try {
            conn.outputStream.use { wr ->
                wr.write(req.toByteArray(StandardCharsets.UTF_8))
            }
        } catch (_: IOException) {
        }

        if (conn.responseCode in 200..<300) {
            expiresAt = System.currentTimeMillis() + 86400000
            val jo = JSONObject(HyperUtils.read(conn.inputStream))
            conn.disconnect()
            Log.i("MicrosoftLogin", "MC token: " + jo.getString("access_token"))
            mcToken = jo.getString("access_token")
            return jo.getString("access_token")
        } else {
            throw CommonLoginUtils.getResponseThrowable(conn)
        }
    }

    @Throws(IOException::class)
    private fun fetchOwnedItems(mcAccessToken: String) {
        val url = URL(mcStoreUrl)

        val conn = url.openConnection() as HttpURLConnection
        conn.setRequestProperty("Authorization", "Bearer $mcAccessToken")
        conn.useCaches = false
        conn.connect()
        if (conn.responseCode !in 200..<300) {
            throw CommonLoginUtils.getResponseThrowable(conn)
        }
    }

    @Throws(IOException::class, JSONException::class)
    private fun checkProfile(mcAccessToken: String) {
        val url = URL(mcProfileUrl)

        val conn = url.openConnection() as HttpURLConnection
        conn.setRequestProperty("Authorization", "Bearer $mcAccessToken")
        conn.useCaches = false
        conn.connect()

        if (conn.responseCode in 200..<300) {
            val s = HyperUtils.read(conn.inputStream)
            conn.disconnect()
            Log.i("MicrosoftLogin", "profile:$s")
            val jsonObject = JSONObject(s)
            val name = jsonObject.get("name") as String
            val uuid = jsonObject.get("id") as String
            val uuidDashes = uuid.replaceFirst(
                "(\\p{XDigit}{8})(\\p{XDigit}{4})(\\p{XDigit}{4})(\\p{XDigit}{4})(\\p{XDigit}+)".toRegex(),
                "$1-$2-$3-$4-$5"
            )
            doesOwnGame = true
            Log.i("MicrosoftLogin", "UserName = $name")
            Log.i("MicrosoftLogin", "Uuid = $uuidDashes")
            mcName = name
            mcUuid = uuidDashes
        } else {
            Log.i("MicrosoftLogin", "It seems that this Microsoft Account does not own the game.")
            doesOwnGame = false
            throw PresentedException(RuntimeException(conn.responseMessage), R.string.mc_not_owned)
        }
    }

    private fun notifyProgress(listener: LoginListener, step: Int) {
        HyperUtils.runOnUiThread { listener.onLoginProgress(step) }
        TrackerLayout.setTracker(TrackerLayout.AUTHENTICATE, step * 20)
    }

    companion object {
        @JvmField
        val CREATOR: BackgroundLogin.Creator = object : BackgroundLogin.Creator {
            override fun create(): BackgroundLogin = MicrosoftBackgroundLogin()
        }

        private const val authTokenUrl = "https://login.live.com/oauth20_token.srf"
        private const val xblAuthUrl = "https://user.auth.xboxlive.com/user/authenticate"
        private const val xstsAuthUrl = "https://xsts.auth.xboxlive.com/xsts/authorize"
        private const val mcLoginUrl = "https://api.minecraftservices.com/authentication/login_with_xbox"
        private const val mcProfileUrl = "https://api.minecraftservices.com/minecraft/profile"
        private const val mcStoreUrl = "https://api.minecraftservices.com/entitlements/mcstore"

        private val XSTS_ERRORS: MutableMap<Long, Int> = ArrayMap<Long, Int>().apply {
            put(2148916233L, R.string.xerr_no_account)
            put(2148916235L, R.string.xerr_not_available)
            put(2148916236L, R.string.xerr_adult_verification)
            put(2148916237L, R.string.xerr_adult_verification)
            put(2148916238L, R.string.xerr_child)
        } as MutableMap<Long, Int>

        @JvmStatic
        @Throws(Exception::class)
        fun performRefresh(account: Account?): Account? {
            if (account == null || account.authType != AuthType.MICROSOFT) return account
            if (account.refreshToken == "0" || account.refreshToken.isEmpty()) {
                return account
            }
            TrackerLayout.setTracker(TrackerLayout.AUTHENTICATE, 0)
            try {
                val login = MicrosoftBackgroundLogin()
                TrackerLayout.setTracker(TrackerLayout.AUTHENTICATE, 20)
                val accessToken = login.acquireAccessToken(true, account.refreshToken)
                TrackerLayout.setTracker(TrackerLayout.AUTHENTICATE, 40)
                val xboxLiveToken = login.acquireXBLToken(accessToken)
                TrackerLayout.setTracker(TrackerLayout.AUTHENTICATE, 60)
                val xsts = login.acquireXsts(xboxLiveToken)
                TrackerLayout.setTracker(TrackerLayout.AUTHENTICATE, 80)
                val token = login.acquireToken(xsts[0], xsts[1])
                login.fetchOwnedItems(token)
                login.checkProfile(token)
                login.msXsts = xsts[0]
                if (login.doesOwnGame) {
                    login.fillAccount(account)
                    account.save()
                }
                TrackerLayout.setTracker(TrackerLayout.AUTHENTICATE, 100)
                return account
            } finally {
                TrackerLayout.clearTracker(TrackerLayout.AUTHENTICATE)
            }
        }

        private fun setCommonProperties(conn: HttpURLConnection, formData: String) {
            conn.setRequestProperty("Content-Type", "application/json")
            conn.setRequestProperty("Accept", "application/json")
            conn.setRequestProperty("charset", "utf-8")
            try {
                conn.setRequestProperty("Content-Length",
                    formData.toByteArray(StandardCharsets.UTF_8).size.toString()
                )
                conn.requestMethod = "POST"
            } catch (e: ProtocolException) {
                Log.e("MicrosoftAuth", e.toString())
            }
            conn.useCaches = false
            conn.doInput = true
            conn.doOutput = true
        }
    }
}
