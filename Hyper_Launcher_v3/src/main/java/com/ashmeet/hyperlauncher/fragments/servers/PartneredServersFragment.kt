package com.ashmeet.hyperlauncher.fragments.servers

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.compose.ui.platform.ComposeView
import androidx.fragment.app.Fragment
import com.ashmeet.hyperlauncher.screens.servers.PartneredServersScreen
import com.ashmeet.hyperlauncher.theme.PojavTheme

class PartneredServersFragment : Fragment() {

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        return ComposeView(requireContext()).apply {
            setContent {
                PojavTheme {
                    PartneredServersScreen(
                    )
                }
            }
        }
    }

    companion object {
        const val TAG = "PartneredServersFragment"
    }
}
