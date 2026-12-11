package com.ashmeet.hyperlauncher.vulkan.driver

import java.nio.charset.StandardCharsets
import java.util.UUID

open class DisplayDriver : Driver {
    override var name: String? = null
    var author: String? = null
    var driverVersion: String? = null

    protected constructor()

    override val mainLibrary: String?
        get() = null

    override val hash: String?
        get() {
            val to = "$name::$author"
            return UUID.nameUUIDFromBytes(to.toByteArray(StandardCharsets.UTF_8)).toString()
        }
}
