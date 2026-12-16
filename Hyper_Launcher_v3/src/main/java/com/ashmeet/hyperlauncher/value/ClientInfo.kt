package com.ashmeet.hyperlauncher.value

import androidx.annotation.Keep

@Keep
open class ClientInfo(
    var sha1: String = "",
    var size: Int = -1,
    var url: String? = null
)
