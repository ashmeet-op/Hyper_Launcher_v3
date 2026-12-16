package com.ashmeet.hyperlauncher.value

import androidx.annotation.Keep

@Keep
open class ClientInfo(
    @JvmField var sha1: String = "",
    @JvmField var size: Int = -1,
    @JvmField var url: String? = null
)
