package com.ashmeet.hyperlauncher.modloaders.modpacks.api

import android.os.Build
import android.util.ArrayMap
import android.util.Log
import com.ashmeet.hyperlauncher.utils.HyperUtils
import com.google.gson.Gson
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URI
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.util.Objects

class ApiHandler {
    val baseUrl: String
    val additionalHeaders: Map<String, String>?

    constructor(url: String) {
        baseUrl = url
        additionalHeaders = null
    }

    constructor(url: String, apiKey: String) {
        baseUrl = url
        val headers = ArrayMap<String, String>()
        headers["x-api-key"] = apiKey
        additionalHeaders = headers
    }

    fun <T> get(endpoint: String, tClass: Class<T>): T? {
        return getFullUrl(additionalHeaders, "$baseUrl/$endpoint", tClass)
    }

    fun <T> get(endpoint: String, query: Map<String, Any?>, tClass: Class<T>): T? {
        return getFullUrl(additionalHeaders, "$baseUrl/$endpoint", query, tClass)
    }

    fun <T> post(endpoint: String, body: Any, responseClass: Class<T>): T? {
        return postFullUrl(additionalHeaders, "$baseUrl/$endpoint", body, responseClass)
    }

    fun <T> post(endpoint: String, query: Map<String, Any?>, body: Any, responseClass: Class<T>): T? {
        return postFullUrl(additionalHeaders, "$baseUrl/$endpoint", query, body, responseClass)
    }

    companion object {
        @JvmStatic
        fun getRaw(url: String): String? {
            return getRaw(null, url)
        }

        @JvmStatic
        fun getRaw(headers: Map<String, String>?, url: String): String? {
            Log.d("ApiHandler", url)
            try {
                val conn = URI(url).toURL().openConnection() as HttpURLConnection
                addHeaders(conn, headers)
                val responseCode = conn.responseCode
                if (responseCode >= 400) {
                    conn.disconnect()
                    return null
                }
                conn.inputStream.use { inputStream ->
                    val data = HyperUtils.read(inputStream)
                    Log.d("ApiHandler", data)
                    conn.disconnect()
                    return data
                }
            } catch (_: IOException) {
            }
            return null
        }

        @JvmStatic
        fun postRaw(headers: Map<String, String>?, url: String, body: String): String? {
            try {
                val conn = URI(url).toURL().openConnection() as HttpURLConnection
                conn.requestMethod = "POST"
                conn.setRequestProperty("Content-Type", "application/json")
                conn.setRequestProperty("Accept", "application/json")
                addHeaders(conn, headers)
                conn.doOutput = true

                conn.outputStream.use { outputStream ->
                    val input = body.toByteArray(StandardCharsets.UTF_8)
                    outputStream.write(input, 0, input.size)
                }

                conn.inputStream.use { inputStream ->
                    val data = HyperUtils.read(inputStream)
                    conn.disconnect()
                    return data
                }
            } catch (e: IOException) {
                e.printStackTrace()
            }
            return null
        }

        private fun addHeaders(connection: HttpURLConnection, headers: Map<String, String>?) {
            headers?.forEach { (key, value) ->
                connection.addRequestProperty(key, value)
            }
        }

        private fun parseQueries(query: Map<String, Any?>): String {
            val params = StringBuilder("?")
            for ((key, valueObj) in query) {
                val value = Objects.toString(valueObj)
                params.append(urlEncodeUTF8(key))
                    .append("=")
                    .append(urlEncodeUTF8(value))
                    .append("&")
            }
            return params.substring(0, params.length - 1)
        }

        @JvmStatic
        fun <T> getFullUrl(headers: Map<String, String>?, url: String, tClass: Class<T>): T? {
            val raw = getRaw(headers, url) ?: return null
            return Gson().fromJson(raw, tClass)
        }

        @JvmStatic
        fun <T> getFullUrl(headers: Map<String, String>?, url: String, query: Map<String, Any?>, tClass: Class<T>): T? {
            return getFullUrl(headers, url + parseQueries(query), tClass)
        }

        @JvmStatic
        fun <T> postFullUrl(headers: Map<String, String>?, url: String, body: Any, tClass: Class<T>): T? {
            val raw = postRaw(headers, url, Gson().toJson(body)) ?: return null
            return Gson().fromJson(raw, tClass)
        }

        @JvmStatic
        fun <T> postFullUrl(headers: Map<String, String>?, url: String, query: Map<String, Any?>, body: Any, tClass: Class<T>): T? {
            val raw = postRaw(headers, url + parseQueries(query), Gson().toJson(body)) ?: return null
            return Gson().fromJson(raw, tClass)
        }

        private fun urlEncodeUTF8(input: String): String {
            return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                URLEncoder.encode(input, StandardCharsets.UTF_8)
            } else {
                URLEncoder.encode(input, "UTF-8")
            }
        }
    }
}
