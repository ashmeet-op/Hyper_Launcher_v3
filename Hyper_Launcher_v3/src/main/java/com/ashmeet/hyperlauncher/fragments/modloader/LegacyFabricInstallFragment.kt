package com.ashmeet.hyperlauncher.fragments.modloader

import com.ashmeet.hyperlauncher.modloaders.fabric.FabricUtils

class LegacyFabricInstallFragment : FabriclikeInstallFragment(FabricUtils.LEGACY_FABRIC_UTILS, TAG) {
    companion object {
        const val TAG = "LegacyFabricInstallFragment"
    }
}
