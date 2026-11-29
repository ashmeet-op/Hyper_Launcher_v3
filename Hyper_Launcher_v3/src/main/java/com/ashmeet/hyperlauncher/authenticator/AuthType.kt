package com.ashmeet.hyperlauncher.authenticator

import androidx.annotation.Keep
import com.ashmeet.hyperlauncher.authenticator.impl.ElyByBackgroundLogin
import com.ashmeet.hyperlauncher.authenticator.impl.MicrosoftBackgroundLogin
import com.google.gson.annotations.SerializedName
import net.ashmeet.hyperlauncher.R

@Keep
enum class AuthType(
    private val mCreator: BackgroundLogin.Creator?,
    val iconResource: Int,
    val injectorUrl: String?,
    val skinUrl: String?
) {
    @SerializedName("microsoft")
    MICROSOFT(
        MicrosoftBackgroundLogin.CREATOR,
        R.drawable.ic_auth_ms,
        null,
        "https://mineskin.eu/skin/%s"
    ),

    @SerializedName("elyby")
    ELY_BY(
        ElyByBackgroundLogin.CREATOR,
        R.drawable.ic_auth_elyby,
        "ely.by",
        "https://skinsystem.ely.by/skins/%s.png"
    ),

    @SerializedName("local")
    LOCAL(
        null,
        0,
        null,
        null
    );

    fun createAuth(): BackgroundLogin {
        val creator = mCreator ?: throw RuntimeException("This account does not support login")
        return creator.create()
    }
}
