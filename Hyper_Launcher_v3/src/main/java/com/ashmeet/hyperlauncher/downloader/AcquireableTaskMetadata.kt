package com.ashmeet.hyperlauncher.downloader

import java.io.File
import java.io.IOException

abstract class AcquireableTaskMetadata(mirrorType: Int) : TaskMetadata(File(""), null, mirrorType) {
    @Throws(IOException::class)
    abstract fun acquireMetadata()
}
