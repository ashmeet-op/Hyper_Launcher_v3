package com.ashmeet.hyperlauncher.utils.horizon

import android.content.Context
import android.content.Intent
import android.system.Os
import android.util.Log
import com.ashmeet.hyperlauncher.android.HyperActivity
import com.ashmeet.hyperlauncher.android.NativeMods
import com.ashmeet.hyperlauncher.authenticator.AuthType
import com.ashmeet.hyperlauncher.authenticator.accounts.Accounts
import com.ashmeet.hyperlauncher.instances.Instances
import com.ashmeet.hyperlauncher.runtime.RuntimeUtils
import com.ashmeet.hyperlauncher.utils.HyperUtils
import com.ashmeet.hyperlauncher.utils.MCOptionUtils
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

internal object HorizonEnvironment {
    private const val TAG = "HyperHorizon"

    fun apply(context: Context, intent: Intent?) {
        val homePath = intent?.extra(HyperActivity.EXTRA_ENGINE_HOME)
            ?: intent?.extra("engine_home")
            ?: Instances.HORIZON_SHARED_DIRECTORY.absolutePath
        val home = File(homePath).apply { mkdirs() }.absoluteFile

        val gameDirPath = intent?.extra(HyperActivity.EXTRA_GAME_DIR)
            ?: intent?.extra("game_dir")
            ?: Instances.HORIZON_SHARED_DIRECTORY.absolutePath
        val gameDir = File(gameDirPath).apply { mkdirs() }.absoluteFile

        try {
            if (File(gameDir, "options.txt").exists()) {
                MCOptionUtils.load(gameDir.path)
                MCOptionUtils.set("pauseOnLostFocus", "false")
                MCOptionUtils.save()
            }
        } catch (e: Exception) {
            Log.w(TAG, "Failed to update pauseOnLostFocus in options.txt", e)
        }

        val cache = context.cacheDir.absolutePath

        set("HORIZON_HOME", home.path)
        set("HORIZON_PRIVATE", home.path)
        set("XDG_RUNTIME_DIR", cache)
        set("TMPDIR", cache)
        set("HORIZON_GAME_DIR", gameDir.path)
        set("HORIZON_OPEN_DIRECTLY", "1")
        set("HORIZON_QUICK_PLAY_WORLD", intent?.extra(HyperActivity.EXTRA_QUICK_PLAY_WORLD) ?: intent?.extra("quick_play_world"))
        set("HORIZON_QUICK_PLAY_SERVER", intent?.extra(HyperActivity.EXTRA_QUICK_PLAY_SERVER) ?: intent?.extra("quick_play_server"))
        set("HORIZON_AUTOPLAY", "1")

        val name = intent?.extra(HyperActivity.EXTRA_ACCOUNT_NAME)
            ?: intent?.extra("account_name")
            ?: intent?.extra("username")
            ?: "Player"
        val uuid = intent?.extra(HyperActivity.EXTRA_ACCOUNT_UUID)
            ?: intent?.extra("account_uuid")
            ?: intent?.extra("uuid")
            ?: "00000000-0000-0000-0000-000000000000"
        val token = intent?.extra(HyperActivity.EXTRA_ACCOUNT_TOKEN)
            ?: intent?.extra("account_token")
            ?: intent?.extra("token")
            ?: "0"
        val type = intent?.extra(HyperActivity.EXTRA_ACCOUNT_TYPE)
            ?: intent?.extra("account_type")
            ?: "local"
        ensureAccountsJson(home, intent)

        listOf(uuid, name, "accounts", "accounts/$uuid", ".minecraft", "config")
            .forEach { File(home, it).mkdirs() }
        listOf("assets", "resourcepacks", "mods", "saves").forEach { File(gameDir, it).mkdirs() }

        set("HORIZON_ACCOUNT_NAME", name)
        set("HORIZON_PLAYER_NAME", name)
        set("HORIZON_ACCOUNT_UUID", uuid)
        set("HORIZON_ACCOUNT_TOKEN", token)
        set("HORIZON_ACCOUNT_TYPE", type)
        set("HORIZON_ACCOUNTS", "1")
        set("HORIZON_SKIN_PATH", intent?.extra(HyperActivity.EXTRA_SKIN_PATH) ?: intent?.extra("skin_path"))
        set("HORIZON_CAPE_PATH", intent?.extra(HyperActivity.EXTRA_CAPE_PATH) ?: intent?.extra("cape_path"))
        set("HORIZON_TELEMETRY_URL", "off")
        set("HORIZON_NO_DISCORD", "1")

        val locks = File(context.cacheDir, "horizon-world-locks").apply { mkdirs() }
        set("HORIZON_LOCK_DIR", locks.absolutePath)

        val jre25Name = RuntimeUtils.getNearestJreName(25) ?: "Internal-25"
        val javaHomeDir = try {
            RuntimeUtils.getRuntimeHome(jre25Name)
        } catch (_: Throwable) {
            val fallback = File(HyperUtils.MULTIRT_HOME, jre25Name)
            if (fallback.exists()) fallback else null
        }
        val jrePath = javaHomeDir?.absolutePath ?: File(HyperUtils.MULTIRT_HOME, jre25Name).absolutePath

        set("HORIZON_JAVA_HOME", jrePath)
        set("JAVA_HOME", jrePath)

        try {
            val extrasFile = File(gameDir, "horizon-extras.txt")
            val content = if (extrasFile.exists()) extrasFile.readText() else ""
            val updates = mutableListOf<String>()
            if (!content.contains("showControlHub")) updates.add("showControlHub:false")
            if (!content.contains("keypadEnabled")) updates.add("keypadEnabled:false")
            if (updates.isNotEmpty()) {
                extrasFile.appendText(updates.joinToString("\n") + "\n")
            }
        } catch (e: Exception) {
            Log.w(TAG, "Failed to write horizon-extras.txt overrides", e)
        }

        try {
            val versionName = context.packageManager.getPackageInfo(context.packageName, 0).versionName
            val chosenLib = NativeMods.chosen(context, versionName)
            if (chosenLib != null) {
                set("STARLING_GAME_LIBRARY", chosenLib.absolutePath)
            }
            val stamp = NativeMods.stamp(context)
            if (stamp != null) {
                set("STARLING_APK", stamp)
            }
        } catch (e: Exception) {
            Log.w(TAG, "Failed to set Starling native lib/stamp env", e)
        }
    }

    private fun ensureAccountsJson(home: File, intent: Intent?) {
        try {
            val jsonAccounts = JSONArray()
            var selectedUuid = "00000000-0000-0000-0000-000000000000"

            val accountsObj = try {
                Accounts.load()
            } catch (e: Exception) {
                Log.w(TAG, "Failed to load Hyper Launcher accounts, falling back to intent", e)
                null
            }

            val currentAccount = try {
                Accounts.getCurrent()
            } catch (_: Exception) {
                null
            }

            if (currentAccount != null) {
                selectedUuid = currentAccount.profileId.takeIf { it.isNotBlank() } ?: selectedUuid
            }

            if (accountsObj != null && accountsObj.accounts.isNotEmpty()) {
                for (account in accountsObj.accounts) {
                    val rawUuid = account.profileId.takeIf { it.isNotBlank() } ?: "00000000-0000-0000-0000-000000000000"
                    val cleanUuid = rawUuid.replace("-", "").lowercase().let {
                        if (it.length == 32) it else "00000000000000000000000000000000"
                    }
                    val name = account.username.takeIf { it.isNotBlank() } ?: "Player"
                    val token = account.accessToken.takeIf { it.isNotBlank() } ?: "0"
                    val type = if (account.isMicrosoft || account.authType == AuthType.MICROSOFT) "msa" else "local"

                    val accJson = JSONObject().apply {
                        put("uuid", cleanUuid)
                        put("name", name)
                        put("token", token)
                        put("type", type)
                        account.skinPath?.takeIf { it.isNotBlank() }?.let { put("skin", it) }
                        account.capePath?.takeIf { it.isNotBlank() }?.let { put("cape", it) }
                    }
                    jsonAccounts.put(accJson)
                }
            }

            if (jsonAccounts.length() == 0) {
                val fallbackName = intent?.extra(HyperActivity.EXTRA_ACCOUNT_NAME)
                    ?: intent?.extra("account_name")
                    ?: intent?.extra("username")
                    ?: "Player"
                val rawFallbackUuid = intent?.extra(HyperActivity.EXTRA_ACCOUNT_UUID)
                    ?: intent?.extra("account_uuid")
                    ?: intent?.extra("uuid")
                    ?: "00000000-0000-0000-0000-000000000000"
                val cleanFallbackUuid = rawFallbackUuid.replace("-", "").lowercase().let {
                    if (it.length == 32) it else "00000000000000000000000000000000"
                }
                val token = intent?.extra(HyperActivity.EXTRA_ACCOUNT_TOKEN) ?: "0"
                val type = intent?.extra(HyperActivity.EXTRA_ACCOUNT_TYPE) ?: "local"

                jsonAccounts.put(JSONObject().apply {
                    put("uuid", cleanFallbackUuid)
                    put("name", fallbackName)
                    put("token", token)
                    put("type", type)
                })
                selectedUuid = cleanFallbackUuid
            }

            val rootJson = JSONObject().apply {
                put("accounts", jsonAccounts)
                put("selected", selectedUuid.replace("-", "").lowercase())
            }

            File(home, "accounts.json").writeText(rootJson.toString(2))
            val accountsDir = File(home, "accounts").apply { mkdirs() }
            File(accountsDir, "accounts.json").writeText(rootJson.toString(2))

            Log.i(TAG, "Successfully wrote accounts.json with ${jsonAccounts.length()} Hyper Launcher account(s).")
        } catch (e: Exception) {
            Log.e(TAG, "Failed to write accounts.json", e)
        }
    }

    private fun Intent?.extra(key: String): String? =
        this?.getStringExtra(key)?.takeIf { it.isNotBlank() }?.trim()

    private fun set(key: String, value: String?) {
        try {
            if (value == null) Os.unsetenv(key) else Os.setenv(key, value, true)
        } catch (e: Throwable) {
            Log.w(TAG, "Could not set $key", e)
        }
    }
}
