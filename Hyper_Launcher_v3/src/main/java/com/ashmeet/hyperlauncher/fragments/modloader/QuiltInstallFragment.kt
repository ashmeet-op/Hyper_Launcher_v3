package com.ashmeet.hyperlauncher.fragments.modloader

import com.ashmeet.hyperlauncher.modloaders.fabric.FabricUtils

class QuiltInstallFragment : FabriclikeInstallFragment(FabricUtils.QUILT_UTILS, TAG) {
    companion object {
        const val TAG = "QuiltInstallFragment"
    }
}
