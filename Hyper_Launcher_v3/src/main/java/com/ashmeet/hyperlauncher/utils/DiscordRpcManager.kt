package com.ashmeet.hyperlauncher.utils

import android.net.LocalSocket
import android.net.LocalSocketAddress
import android.util.Log
import com.ashmeet.hyperlauncher.context.ContextExecutor
import com.ashmeet.hyperlauncher.instances.InstanceIconProvider
import com.ashmeet.hyperlauncher.screens.settings.preferences.LauncherPreferences
import io.ktor.client.HttpClient
import io.ktor.client.plugins.websocket.WebSockets
import io.ktor.client.plugins.websocket.webSocket
import io.ktor.websocket.Frame
import io.ktor.websocket.readText
import io.ktor.websocket.send
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import net.kdt.pojavlaunch.utils.DiscordRPC
import org.json.JSONArray
import org.json.JSONObject
import java.io.Closeable
import java.io.InputStream
import java.io.OutputStream
import java.net.InetSocketAddress
import java.net.Socket
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.UUID
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

object DiscordRpcManager {
    private const val TAG = "DiscordRpcManager"
    private const val DEFAULT_APP_ID = 1557366086293520466L

    private var appId: Long = DEFAULT_APP_ID
    private var currentDetails: String = "In Launcher"
    private var currentState: String = "Hyper Launcher"
    private var currentLargeImage: String? = "hyper_logo"
    private var currentLargeText: String? = "Hyper Launcher"
    private var startTimestamp: Long = System.currentTimeMillis()

    private var rpcJob: Job? = null
    @Volatile private var isRunning = false

    fun init(id: Long = DEFAULT_APP_ID) {
        appId = id
    }

    fun startRpc(
        details: String = "In Launcher",
        state: String = "Hyper Launcher",
        largeImage: String? = "hyper_logo",
        largeText: String? = "Hyper Launcher"
    ) {
        if (!LauncherPreferences.PREF_ENABLE_RPC) return

        currentDetails = details
        currentState = state
        currentLargeImage = if (InstanceIconProvider.hasStaticIcon(largeImage) && largeImage != "default") {
            largeImage
        } else {
            "hyper_logo"
        }
        currentLargeText = largeText ?: "Hyper Launcher"
        startTimestamp = System.currentTimeMillis()

        stopRpc()

        isRunning = true
        rpcJob = CoroutineScope(Dispatchers.IO).launch {
            var activity = ContextExecutor.getActivity()
            var attempts = 0
            while (activity == null && isRunning && attempts < 25) {
                delay(200.milliseconds)
                activity = ContextExecutor.getActivity()
                attempts++
            }

            try {
                DiscordRPC.init(activity, appId.toString())
                DiscordRPC.updatePresence(state, details)
            } catch (t: Throwable) {
                Log.w(TAG, "Failed to start native Discord RPC", t)
            }

            val token = LauncherPreferences.PREF_DISCORD_TOKEN ?: ""
            if (token.isNotBlank()) {
                Log.d(TAG, "Starting Discord Gateway WebSocket RPC (Mobile & Desktop support)")
                runGatewayWebSocketLoop(token.trim())
            } else {
                Log.d(TAG, "Starting Discord Local IPC Socket RPC")
                runLocalIpcLoop()
            }
        }
    }

    fun stopRpc() {
        isRunning = false
        rpcJob?.cancel()
        rpcJob = null
        try {
            DiscordRPC.clear()
        } catch (t: Throwable) {
            Log.w(TAG, "Failed to stop native Discord RPC", t)
        }
    }

    private suspend fun runGatewayWebSocketLoop(token: String) {
        val client = HttpClient {
            install(WebSockets)
        }

        client.use { client ->
            while (isRunning) {
                try {
                    client.webSocket("wss://gateway.discord.gg/?v=10&encoding=json") {
                        Log.d(TAG, "Connected to Discord Gateway WebSocket")
                        var heartbeatJob: Job? = null

                        try {
                            for (frame in incoming) {
                                if (!isRunning) break
                                if (frame is Frame.Text) {
                                    val text = frame.readText()
                                    val json = JSONObject(text)
                                    val op = json.optInt("op", -1)

                                    if (op == 10) {
                                        val d = json.getJSONObject("d")
                                        val heartbeatInterval = d.getLong("heartbeat_interval")

                                        heartbeatJob?.cancel()
                                        heartbeatJob = launch {
                                            while (isActive && isRunning) {
                                                delay(heartbeatInterval.milliseconds)
                                                val heartbeatPayload = JSONObject().apply {
                                                    put("op", 1)
                                                    put("d", JSONObject.NULL)
                                                }.toString()
                                                send(heartbeatPayload)
                                            }
                                        }

                                        // Send IDENTIFY with presence
                                        val identifyPayload = JSONObject().apply {
                                            put("op", 2)
                                            put("d", JSONObject().apply {
                                                put("token", token)
                                                put("properties", JSONObject().apply {
                                                    put("os", "android")
                                                    put("browser", "Discord Android")
                                                    put("device", "android")
                                                })
                                                put("presence", buildGatewayPresenceObject())
                                            })
                                        }.toString()
                                        send(identifyPayload)
                                    }
                                }
                            }
                        } finally {
                            heartbeatJob?.cancel()
                        }
                    }
                } catch (e: Exception) {
                    Log.w(TAG, "Discord Gateway WebSocket disconnected: ${e.message}")
                }

                if (!isRunning) break
                delay(5.seconds)
            }
        }
    }

    private fun buildGatewayPresenceObject(): JSONObject {
        val activity = JSONObject().apply {
            put("name", "Minecraft")
            put("type", 0)
            put("details", currentDetails)
            put("state", currentState)
            if (startTimestamp > 0) {
                put("timestamps", JSONObject().apply {
                    put("start", startTimestamp)
                })
            }
            if (!currentLargeImage.isNullOrBlank()) {
                put("assets", JSONObject().apply {
                    put("large_image", currentLargeImage)
                    if (!currentLargeText.isNullOrBlank()) {
                        put("large_text", currentLargeText)
                    }
                })
            }
        }

        return JSONObject().apply {
            put("activities", JSONArray().apply { put(activity) })
            put("status", "online")
            put("afk", false)
        }
    }

    private suspend fun runLocalIpcLoop() {
        while (isRunning) {
            var socketWrapper: SocketWrapper? = null
            try {
                socketWrapper = tryConnectIpcSocket()
                if (socketWrapper != null) {
                    Log.d(TAG, "Connected to Discord IPC socket successfully")
                    handleSocketSession(socketWrapper)
                }
            } catch (e: Exception) {
                Log.d(TAG, "Discord IPC session disconnected: ${e.message}")
            } finally {
                withContext(Dispatchers.IO) {
                    socketWrapper?.close()
                }
            }

            if (!isRunning) break
            delay(5.seconds)
        }
    }

    private suspend fun handleSocketSession(socketWrapper: SocketWrapper) {
        val input = socketWrapper.inputStream
        val output = socketWrapper.outputStream

        val handshakeJson = JSONObject().apply {
            put("v", 1)
            put("client_id", appId.toString())
        }.toString()

        writePacket(output, 0, handshakeJson)

        val readyResponse = readPacket(input)
        if (readyResponse == null) {
            Log.w(TAG, "Discord IPC handshake produced no response")
            return
        }

        var lastDetails = ""
        var lastState = ""

        while (isRunning) {
            if ((currentDetails != lastDetails) || (currentState != lastState)) {
                lastDetails = currentDetails
                lastState = currentState

                val activityJson = JSONObject().apply {
                    put("cmd", "SET_ACTIVITY")
                    put("args", JSONObject().apply {
                        put("pid", android.os.Process.myPid())
                        put("activity", JSONObject().apply {
                            put("details", currentDetails)
                            put("state", currentState)
                            if (startTimestamp > 0) {
                                put("timestamps", JSONObject().apply {
                                    put("start", startTimestamp / 1000)
                                })
                            }
                            if (!currentLargeImage.isNullOrBlank()) {
                                put("assets", JSONObject().apply {
                                    put("large_image", currentLargeImage)
                                    if (!currentLargeText.isNullOrBlank()) {
                                        put("large_text", currentLargeText)
                                    }
                                })
                            }
                        })
                    })
                    put("nonce", UUID.randomUUID().toString())
                }.toString()

                writePacket(output, 1, activityJson)
            }

            delay(1000.milliseconds)
        }
    }

    private fun tryConnectIpcSocket(): SocketWrapper? {
        for (i in 0..9) {
            try {
                val localSocket = LocalSocket()
                localSocket.connect(LocalSocketAddress("discord-ipc-$i", LocalSocketAddress.Namespace.ABSTRACT))
                return LocalSocketWrapper(localSocket)
            } catch (_: Exception) {}
        }

        for (i in 0..9) {
            try {
                val localSocket = LocalSocket()
                localSocket.connect(LocalSocketAddress("/tmp/discord-ipc-$i", LocalSocketAddress.Namespace.FILESYSTEM))
                return LocalSocketWrapper(localSocket)
            } catch (_: Exception) {}
        }

        for (port in 6463..6472) {
            try {
                val tcpSocket = Socket()
                tcpSocket.connect(InetSocketAddress("127.0.0.1", port), 200)
                return TcpSocketWrapper(tcpSocket)
            } catch (_: Exception) {}
        }

        return null
    }

    private fun writePacket(outputStream: OutputStream, opcode: Int, jsonPayload: String) {
        val bytes = jsonPayload.toByteArray(Charsets.UTF_8)
        val buffer = ByteBuffer.allocate(8 + bytes.size).apply {
            order(ByteOrder.LITTLE_ENDIAN)
            putInt(opcode)
            putInt(bytes.size)
            put(bytes)
        }
        outputStream.write(buffer.array())
        outputStream.flush()
    }

    private fun readPacket(inputStream: InputStream): Pair<Int, String>? {
        val header = ByteArray(8)
        var readBytes = 0
        while (readBytes < 8) {
            val r = inputStream.read(header, readBytes, 8 - readBytes)
            if (r < 0) return null
            readBytes += r
        }
        val buffer = ByteBuffer.wrap(header).order(ByteOrder.LITTLE_ENDIAN)
        val opcode = buffer.int
        val length = buffer.int
        if (length <= 0 || length > 1024 * 1024) return null
        val payload = ByteArray(length)
        readBytes = 0
        while (readBytes < length) {
            val r = inputStream.read(payload, readBytes, length - readBytes)
            if (r < 0) return null
            readBytes += r
        }
        return Pair(opcode, String(payload, Charsets.UTF_8))
    }

    private interface SocketWrapper : Closeable {
        val inputStream: InputStream
        val outputStream: OutputStream
    }

    private class LocalSocketWrapper(private val socket: LocalSocket) : SocketWrapper {
        override val inputStream: InputStream get() = socket.inputStream
        override val outputStream: OutputStream get() = socket.getOutputStream()
        override fun close() {
            try { socket.close() } catch (_: Exception) {}
        }
    }

    private class TcpSocketWrapper(private val socket: Socket) : SocketWrapper {
        override val inputStream: InputStream get() = socket.getInputStream()
        override val outputStream: OutputStream get() = socket.getOutputStream()
        override fun close() {
            try { socket.close() } catch (_: Exception) {}
        }
    }
}
