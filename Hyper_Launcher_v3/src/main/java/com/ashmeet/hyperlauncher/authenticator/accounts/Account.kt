package com.ashmeet.hyperlauncher.authenticator.accounts

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Build
import android.util.Log
import androidx.annotation.Keep
import com.ashmeet.hyperlauncher.authenticator.AuthType
import com.ashmeet.hyperlauncher.skin.model.SkinModelType
import com.ashmeet.hyperlauncher.utils.FileUtils
import com.ashmeet.hyperlauncher.utils.HyperUtils
import com.ashmeet.hyperlauncher.utils.JSONUtils
import org.apache.commons.io.IOUtils
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.net.URL

@Keep
class Account {
    @Transient
    var mSaveLocation: File? = null
    var accessToken: String = "0"
    var profileId: String = "00000000-0000-0000-0000-000000000000"
    var username: String = "Steve"
    var authType: AuthType = AuthType.LOCAL
    var isMicrosoft: Boolean = false
    var refreshToken: String = "0"
    var xuid: String? = null
    var expiresAt: Long = 0
    var skinPath: String? = null
    var capePath: String? = null
    var skinModel: SkinModelType? = null

    @Transient
    private var mIsUpdatingSkin = false

    fun updateSkinFace() {
        if (mIsUpdatingSkin) return
        mIsUpdatingSkin = true
        val skinFaceUrlTemplate = authType.skinUrl
        if (skinFaceUrlTemplate == null) {
            mIsUpdatingSkin = false
            return
        }
        val skinFaceUrl = String.format(skinFaceUrlTemplate, username)
        try {
            Log.i("SkinLoader", "Updating skin face...")
            val skinFile = skinFaceFile
            val skinFile3D = skinFaceFile3D

            val skinBytes = IOUtils.toByteArray(URL(skinFaceUrl))
            val skinBitmap = BitmapFactory.decodeByteArray(skinBytes, 0, skinBytes.size)
            if (skinBitmap == null) {
                mIsUpdatingSkin = false
                return
            }

            val renderer = SkinHeadRenderer()

            val skinFace = renderer.render2D(100, skinBitmap)
            if (skinFace != null) {
                FileOutputStream(skinFile).use { fileOutputStream ->
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                        skinFace.compress(Bitmap.CompressFormat.WEBP_LOSSY, 90, fileOutputStream)
                    }
                }
                skinFace.recycle()
            }

            val skinFace3D = renderer.render(100, skinBitmap)
            if (skinFace3D != null) {
                FileOutputStream(skinFile3D).use { fileOutputStream ->
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                        skinFace3D.compress(Bitmap.CompressFormat.WEBP_LOSSY, 90, fileOutputStream)
                    }
                }
                skinFace3D.recycle()
            }

            skinBitmap.recycle()
            Log.i("SkinLoader", "Update skin face success")
        } catch (e: IOException) {
            Log.w("SkinLoader", "Could not update skin face", e)
        } finally {
            mIsUpdatingSkin = false
        }
    }

    fun isLocal(): Boolean {
        return accessToken == "0"
    }

    fun toLocal(): Account {
        val localAccount = Account()
        localAccount.username = this.username
        localAccount.accessToken = "0"
        localAccount.profileId = "00000000-0000-0000-0000-000000000000"
        localAccount.authType = AuthType.LOCAL
        return localAccount
    }

    @Throws(IOException::class)
    fun save() {
        val location = mSaveLocation ?: throw IOException("Save location is not set")
        FileUtils.ensureParentDirectory(location)
        JSONUtils.writeToFile(location, this)
    }

    fun reload(): Account? {
        val location = mSaveLocation ?: return null
        return try {
            val account = JSONUtils.readFromFile(location, Account::class.java) ?: return null
            account.mSaveLocation = location
            account
        } catch (e: Exception) {
            null
        }
    }

    private val skinFaceFile: File
        get() = File(HyperUtils.DIR_CACHE, "skin-face-$profileId-${authType.name}.webp")

    private val skinFaceFile3D: File
        get() = File(HyperUtils.DIR_CACHE, "skin-face-3d-$profileId-${authType.name}.webp")
}
