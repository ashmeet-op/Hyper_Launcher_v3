package com.ashmeet.hyperlauncher.fragments.modloader

import net.ashmeet.hyperlauncher.R
import com.ashmeet.hyperlauncher.modloaders.forge.ForgeUtils

class ForgeInstallFragment : ForgelikeInstallFragment(ForgeUtils.FORGE_UTILS, TAG) {
    override fun getTitleText(): Int = R.string.forge_dl_select_version
    override fun getNoDataMsg(): Int = R.string.forge_dl_no_installer

    companion object {
        const val TAG = "ForgeInstallFragment"
    }
}
