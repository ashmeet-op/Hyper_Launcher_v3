package com.ashmeet.hyperlauncher.modloaders.fabric

open class FabricVersion {
    var version: String = ""
    var stable: Boolean = false

    override fun toString(): String {
        return version
    }
}
