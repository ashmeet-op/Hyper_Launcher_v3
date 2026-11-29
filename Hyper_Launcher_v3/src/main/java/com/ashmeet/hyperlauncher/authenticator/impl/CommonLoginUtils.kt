package com.ashmeet.hyperlauncher.authenticator.impl

import android.util.Log
import com.ashmeet.hyperlauncher.authenticator.model.OAuthTokenResponse
import com.ashmeet.hyperlauncher.utils.HyperUtils
import net.ashmeet.hyperlauncher.R
import java.io.IOException
import java.io.InputStreamReader
import java.io.UnsupportedEncodingException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.nio.charset.StandardCharsets

object CommonLoginUtils {
    @JvmStatic
    @Throws(IOException::class)
    fun exchangeAuthCode(url: URL, formData: String): OAuthTokenResponse {
        val conn = url.openConnection() as HttpURLConnection
        conn.setRequestProperty("Content-Type", "application/x-www-form-urlencoded")
        conn.setRequestProperty("charset", "utf-8")
        conn.setRequestProperty("Content-Length",
            formData.toByteArray(StandardCharsets.UTF_8).size.toString()
        )
        conn.requestMethod = "POST"
        conn.useCaches = false
        conn.doInput = true
        conn.doOutput = true
        conn.connect()
        try {
            conn.outputStream.use { wr ->
                wr.write(formData.toByteArray(StandardCharsets.UTF_8))
            }
        } catch (_: IOException) {
        }
        if (conn.responseCode in 200..<300) {
            try {
                conn.inputStream.use { inputStream ->
                    InputStreamReader(inputStream).use { reader ->
                        return HyperUtils.GLOBAL_GSON.fromJson(reader, OAuthTokenResponse::class.java)
                    }
                }
            } finally {
                conn.disconnect()
            }
        } else {
            Log.i("CommonLogin", "Auth fail: " + HyperUtils.read(conn.errorStream))
            throw getResponseThrowable(conn)
        }
    }

    @JvmStatic
    @Throws(UnsupportedEncodingException::class)
    fun convertToFormData(vararg data: String): String {
        val builder = StringBuilder()
        var i = 0
        while (i < data.size) {
            if (builder.isNotEmpty()) builder.append("&")
            builder.append(URLEncoder.encode(data[i], "UTF-8"))
                .append("=")
                .append(URLEncoder.encode(data[i + 1], "UTF-8"))
            i += 2
        }
        return builder.toString()
    }

    @JvmStatic
    @Throws(IOException::class)
    fun getResponseThrowable(conn: HttpURLConnection): RuntimeException {
        Log.i("MicrosoftLogin", "Error code: " + conn.responseCode + ": " + conn.responseMessage)
        if (conn.responseCode == 429) {
            return PresentedException(R.string.microsoft_login_retry_later)
        }
        return RuntimeException(conn.responseMessage)
    }
}
