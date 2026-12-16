package com.ashmeet.hyperlauncher.value

import androidx.annotation.Keep

@Keep
class LibraryArtifact(
    var path: String = "",
    sha1: String = "",
    size: Int = -1,
    url: String? = null
) : ClientInfo(sha1, size, url) {
    constructor() : this("", "", -1, null)
}
