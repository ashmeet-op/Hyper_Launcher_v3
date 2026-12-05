package com.ashmeet.hyperlauncher.utils.skin

import android.util.Log
import com.ashmeet.hyperlauncher.authenticator.accounts.Account
import com.ashmeet.hyperlauncher.utils.skin.model.SkinModelType
import com.ashmeet.hyperlauncher.utils.skin.server.OfflineYggdrasilServer
import com.ashmeet.hyperlauncher.utils.HyperUtils
import com.ashmeet.hyperlauncher.utils.LocalUuidUtils
import com.ashmeet.hyperlauncher.utils.LocalUuidUtils.toFormattedUuid
import java.io.File

class SkinManager(private val analyzer: SkinAnalyzerFacade) {

    interface SkinAnalyzerFacade {
        fun prepareSkin(bytes: ByteArray): PlayerSkin?
        fun prepareCape(bytes: ByteArray): PlayerCape
    }

    val server = OfflineYggdrasilServer()
    private var port: Int = 0
    private var isStarted = false

    @Throws(InvalidSkinException::class)
    fun prepareAccount(
        username: String,
        skinFile: File? = null,
        capeFile: File? = null,
        modelOverride: SkinModelType? = null
    ): PreparedAccount {
        val skinBytes = skinFile?.takeIf { it.exists() }?.readBytes()
        val capeBytes = capeFile?.takeIf { it.exists() }?.readBytes()

        val skin: PlayerSkin? = skinBytes?.let {
            val base = analyzer.prepareSkin(it)
                ?: throw InvalidSkinException("${skinFile.name ?: "Skin file"} must be 64×64 or 64×32 pixels")

            if (modelOverride != null && modelOverride != base.model)
                base.copy(model = modelOverride)
            else base
        }

        val cape: PlayerCape? = capeBytes?.let { analyzer.prepareCape(it) }

        val model = skin?.model ?: SkinModelType.NONE
        val profileId = LocalUuidUtils.generateProfileId(username, model)

        server.addCharacter(
            username = username,
            profileId = profileId,
            skin = skin,
            cape = cape
        )

        val permanentSkin = skinFile?.takeIf { it.exists() }?.let {
            val file = File(HyperUtils.DIR_CACHE, "skin-$profileId.png")
            if (it.absolutePath != file.absolutePath) {
                it.copyTo(file, overwrite = true)
            }
            file.absolutePath
        }

        val permanentCape = capeFile?.takeIf { it.exists() }?.let {
            val file = File(HyperUtils.DIR_CACHE, "cape-$profileId.png")
            if (it.absolutePath != file.absolutePath) {
                it.copyTo(file, overwrite = true)
            }
            file.absolutePath
        }

        return PreparedAccount(
            username = username,
            profileId = profileId,
            formattedUuid = profileId.toFormattedUuid(),
            skinModel = model,
            skinPath = permanentSkin,
            capePath = permanentCape
        )
    }

    @Synchronized
    fun registerAndStartServer(account: Account): String? {
        val skinFile = account.skinPath?.let { File(it) }?.takeIf { it.exists() }
        val capeFile = account.capePath?.let { File(it) }?.takeIf { it.exists() }

        if (skinFile == null && capeFile == null && !account.isLocal()) {
            return null
        }

        val skinBytes = skinFile?.readBytes()
        val capeBytes = capeFile?.readBytes()

        val skin: PlayerSkin? = skinBytes?.let { analyzer.prepareSkin(it) }
        val cape: PlayerCape? = capeBytes?.let { analyzer.prepareCape(it) }

        val model = account.skinModel ?: skin?.model ?: SkinModelType.NONE
        val profileId = if (account.profileId.isEmpty() || account.profileId.contains("00000000")) {
            LocalUuidUtils.generateProfileId(account.username, model)
        } else {
            account.profileId
        }

        server.addCharacter(
            username = account.username,
            profileId = profileId,
            skin = skin,
            cape = cape
        )

        if (!isStarted) {
            try {
                port = server.start()
                isStarted = true
            } catch (e: Exception) {
                Log.e("SkinManager", "Failed to start offline Yggdrasil skin server", e)
                return null
            }
        }

        return authlibUrl
    }

    val authlibUrl: String get() = "http://127.0.0.1:$port"

    companion object {
        @JvmStatic
        val instance: SkinManager by lazy {
            SkinManager(androidSkinAnalyzerFacade)
        }
    }
}

data class PreparedAccount(
    val username: String,
    val profileId: String,
    val formattedUuid: String,
    val skinModel: SkinModelType,
    val skinPath: String?,
    val capePath: String?
)

class InvalidSkinException(message: String) : Exception(message)

@JvmField
val androidSkinAnalyzerFacade = object : SkinManager.SkinAnalyzerFacade {
    override fun prepareSkin(bytes: ByteArray) = AndroidSkinAnalyzer.prepareSkin(bytes)
    override fun prepareCape(bytes: ByteArray) = AndroidSkinAnalyzer.prepareCape(bytes)
}
