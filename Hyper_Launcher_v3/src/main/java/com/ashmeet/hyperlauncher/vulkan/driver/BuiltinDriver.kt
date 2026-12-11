package com.ashmeet.hyperlauncher.vulkan.driver

import com.ashmeet.hyperlauncher.utils.GpuUtils
import com.ashmeet.hyperlauncher.utils.HyperUtils
import java.io.File

class BuiltinDriver : Driver {
    override val name: String
        get() = "Built-in"

    override val mainLibrary: String?
        get() = if (deviceHasDriver()) DRIVER_LIB else null

    override val hash: String?
        get() = null

    companion object {
        const val DRIVER_LIB = "libvulkan_freedreno.so"

        @JvmStatic
        fun deviceHasDriver(): Boolean {
            return GpuUtils.getGlInfo().isAdreno && File(HyperUtils.NATIVE_LIB_DIR, DRIVER_LIB).exists()
        }
    }
}
