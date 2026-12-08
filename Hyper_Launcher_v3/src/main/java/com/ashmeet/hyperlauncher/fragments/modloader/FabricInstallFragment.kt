package com.ashmeet.hyperlauncher.fragments.modloader

import com.ashmeet.hyperlauncher.modloaders.fabric.FabricUtils

class FabricInstallFragment : FabriclikeInstallFragment(FabricUtils.FABRIC_UTILS, TAG) {
    companion object {
        const val TAG = "FabricInstallFragment"
    }
}
