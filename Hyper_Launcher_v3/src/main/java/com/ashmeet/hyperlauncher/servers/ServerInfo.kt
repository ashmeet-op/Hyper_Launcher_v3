package com.ashmeet.hyperlauncher.servers

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Base64
import android.util.Log
import com.ashmeet.hyperlauncher.instances.DisplayInstance
import com.ashmeet.hyperlauncher.utils.HyperUtils
import com.ashmeet.hyperlauncher.utils.NBTUtils
import java.io.DataOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.net.InetSocketAddress
import java.net.Socket
import java.util.zip.GZIPOutputStream

data class ServerData(
    val name: String,
    val address: String,
    val iconBase64: String? = null,
    val iconUrl: String? = null,
    val isOnline: Boolean? = null, // null = checking, true = online, false = offline
    val pingMs: Long = -1L,
    val playersOnline: Int = 0,
    val maxPlayers: Int = 0,
    val motd: String? = null
)

object ServerListManager {
    private const val TAG = "ServerListManager"


    fun getServersFile(instance: DisplayInstance?): File {
        val fallbackPath = HyperUtils.DIR_GAME_NEW ?: (HyperUtils.DIR_GAME_HOME + "/.minecraft")
        val rootDir = instance?.mInstanceRoot ?: File(fallbackPath)
        if (!rootDir.exists()) {
            rootDir.mkdirs()
        }
        return File(rootDir, "servers.dat")
    }

    fun loadServers(instance: DisplayInstance?): List<ServerData> {
        val serversFile = getServersFile(instance)
        val loaded = mutableListOf<ServerData>()

        if (serversFile.exists() && serversFile.length() > 0) {
            try {
                FileInputStream(serversFile).use { fis ->
                    val root = NBTUtils.read(fis)
                    val serversTag = root?.get("servers")
                    if (serversTag != null && serversTag.type == NBTUtils.TAG_LIST) {
                        for (item in serversTag.asList()) {
                            val name = item["name"]?.asString() ?: "Minecraft Server"
                            val ip = item["ip"]?.asString() ?: continue
                            val icon = item["icon"]?.asString()
                            if (ip.isNotBlank()) {
                                loaded.add(ServerData(name = name, address = ip, iconBase64 = icon))
                            }
                        }
                    }
                }
            } catch (e: Exception) {
                Log.w(TAG, "Failed to parse servers.dat for instance ${instance?.name}", e)
            }
        }

        return loaded.ifEmpty { emptyList() }
    }

    fun saveServer(instance: DisplayInstance?, newServer: ServerData) {
        val currentServers = loadServers(instance).toMutableList()
        currentServers.removeAll { it.address.equals(newServer.address, ignoreCase = true) }
        currentServers.add(newServer)
        writeServersDat(getServersFile(instance), currentServers)
    }

    private fun writeServersDat(file: File, servers: List<ServerData>) {
        try {
            DataOutputStream(GZIPOutputStream(FileOutputStream(file))).use { dos ->
                dos.writeByte(NBTUtils.TAG_COMPOUND)
                dos.writeUTF("") // root tag name

                dos.writeByte(NBTUtils.TAG_LIST)
                dos.writeUTF("servers")
                dos.writeByte(NBTUtils.TAG_COMPOUND)
                dos.writeInt(servers.size)

                for ((name, address, iconBase64) in servers) {
                    dos.writeByte(NBTUtils.TAG_STRING)
                    dos.writeUTF("name")
                    dos.writeUTF(name)

                    dos.writeByte(NBTUtils.TAG_STRING)
                    dos.writeUTF("ip")
                    dos.writeUTF(address)

                    iconBase64?.let { icon ->
                        dos.writeByte(NBTUtils.TAG_STRING)
                        dos.writeUTF("icon")
                        dos.writeUTF(icon)
                    }

                    dos.writeByte(NBTUtils.TAG_END)
                }

                dos.writeByte(NBTUtils.TAG_END)
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error writing servers.dat", e)
        }
    }

    fun pingServer(address: String): ServerData {
        val parts = address.split(":")
        val host = parts[0]
        val port = if (parts.size > 1) parts[1].toIntOrNull() ?: 25565 else 25565

        val startTime = System.currentTimeMillis()
        return try {
            Socket().use { socket ->
                socket.connect(InetSocketAddress(host, port), 2500)
                val pingMs = System.currentTimeMillis() - startTime
                ServerData(
                    name = "",
                    address = address,
                    isOnline = true,
                    pingMs = pingMs
                )
            }
        } catch (_: Exception) {
            ServerData(
                name = "",
                address = address,
                isOnline = false,
                pingMs = -1
            )
        }
    }

    fun decodeBase64Icon(base64String: String?): Bitmap? {
        if (base64String.isNullOrBlank()) return null
        return try {
            val cleaned = if (base64String.contains(",")) {
                base64String.substringAfter(",")
            } else {
                base64String
            }
            val bytes = Base64.decode(cleaned, Base64.DEFAULT)
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
        } catch (e: Exception) {
            Log.w(TAG, "Failed to decode server icon base64", e)
            null
        }
    }
}
