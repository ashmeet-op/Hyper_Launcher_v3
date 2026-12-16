package com.ashmeet.hyperlauncher.downloader

import java.io.File
import java.net.URL

open class TaskMetadata(
    var path: File = File(""),
    var url: URL? = null,
    var mirrorType: Int = 0,
    var size: Long = 0L,
    var sha1Hash: String? = null
) {
    constructor(path: File, url: URL?, mirrorType: Int) : this(path, url, mirrorType, 0L, null)

    constructor(path: File, url: URL?, size: Long, hash: String?, mirrorType: Int) : this(path, url, mirrorType, size, hash)

    override fun toString(): String {
        return "TaskMetadata{\nurl=$url;\npath=$path\nhash=$sha1Hash;\nsize=$size\n}"
    }
}
