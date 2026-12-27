package com.ashmeet.hyperlauncher.servers

import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.InetSocketAddress
import java.net.Socket
import java.net.URL

data class PartneredServer(
    val index: Int,
    val id: String,
    val name: String,
    val address: String,
    val iconUrl: String,
    val bannerUrl: String,
    val homescreen: Boolean,
    val isOnline: Boolean? = null,
    val pingMs: Long = -1L,
    val playersOnline: Int = 0
)

object ServerUtils {
    private const val TAG = "ServerUtils"
    const val SERVERS_JSON_URL = "https://raw.githubusercontent.com/ashmeet-op/Partnered-Servers/refs/heads/main/servers.json"

    private var cachedServers: List<PartneredServer>? = null


    suspend fun fetchPartneredServers(forceRefresh: Boolean = false): List<PartneredServer> = withContext(Dispatchers.IO) {
        if (!forceRefresh && cachedServers != null) {
            return@withContext cachedServers!!
        }

        try {
            val url = URL(SERVERS_JSON_URL)
            val conn = url.openConnection() as HttpURLConnection
            conn.connectTimeout = 5000
            conn.readTimeout = 5000
            conn.requestMethod = "GET"

            if (conn.responseCode == HttpURLConnection.HTTP_OK) {
                val jsonText = conn.inputStream.bufferedReader().use { it.readText() }
                val rootObj = JSONObject(jsonText)
                val serversArray = rootObj.optJSONArray("servers")
                val parsedList = mutableListOf<PartneredServer>()

                if (serversArray != null) {
                    for (i in 0 until serversArray.length()) {
                        val obj = serversArray.getJSONObject(i)
                        parsedList.add(
                            PartneredServer(
                                index = obj.optInt("index", i),
                                id = obj.optString("id", "server_$i"),
                                name = obj.optString("name", "Partnered Server"),
                                address = obj.optString("address", ""),
                                iconUrl = obj.optString("icon", ""),
                                bannerUrl = obj.optString("banner", ""),
                                homescreen = obj.optBoolean("homescreen", false)
                            )
                        )
                    }
                }
                if (parsedList.isNotEmpty()) {
                    cachedServers = parsedList
                    return@withContext parsedList
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to fetch partnered servers from $SERVERS_JSON_URL", e)
        }

        return@withContext cachedServers ?: emptyList()
    }

    suspend fun pingServer(server: PartneredServer): PartneredServer = withContext(Dispatchers.IO) {
        val address = server.address
        if (address.isBlank()) return@withContext server.copy(isOnline = false)

        val parts = address.split(":")
        val host = parts[0]
        val port = if (parts.size > 1) parts[1].toIntOrNull() ?: 25565 else 25565

        val startTime = System.currentTimeMillis()
        try {
            Socket().use { socket ->
                socket.connect(InetSocketAddress(host, port), 2500)
                val pingMs = System.currentTimeMillis() - startTime
                server.copy(
                    isOnline = true,
                    pingMs = pingMs
                )
            }
        } catch (_: Exception) {
            server.copy(
                isOnline = false,
                pingMs = -1
            )
        }
    }
}
