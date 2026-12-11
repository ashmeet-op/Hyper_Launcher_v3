package com.ashmeet.hyperlauncher.vulkan.driver

interface Driver {
    val name: String?
    val mainLibrary: String?
    val hash: String?
}
