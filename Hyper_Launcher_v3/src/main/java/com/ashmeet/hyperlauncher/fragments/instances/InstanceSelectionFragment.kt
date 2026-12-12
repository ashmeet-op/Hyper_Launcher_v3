package com.ashmeet.hyperlauncher.fragments.instances

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.compose.ui.platform.ComposeView
import androidx.fragment.app.Fragment
import com.ashmeet.hyperlauncher.activity.HyperApplication
import com.ashmeet.hyperlauncher.components.dialog.DialogTextInput
import com.ashmeet.hyperlauncher.components.dialog.GenericComposeDialogFragment
import com.ashmeet.hyperlauncher.components.dialog.SimpleAlertDialog
import com.ashmeet.hyperlauncher.fragments.installer.ContentInstallerFragment
import com.ashmeet.hyperlauncher.fragments.selection.ProfileTypeSelectFragment
import com.ashmeet.hyperlauncher.instances.Instance
import com.ashmeet.hyperlauncher.instances.Instances
import com.ashmeet.hyperlauncher.screens.instances.InstanceSelectionScreen
import com.ashmeet.hyperlauncher.theme.PojavTheme
import com.ashmeet.hyperlauncher.utils.HyperUtils
import com.ashmeet.hyperlauncher.utils.ShortcutUtils
import net.ashmeet.hyperlauncher.R

class InstanceSelectionFragment : Fragment() {

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        return ComposeView(requireContext()).apply {
            setContent {
                PojavTheme {
                    InstanceSelectionScreen(
                        onBack = { parentFragmentManager.popBackStack() },
                        onCreateNew = {
                            HyperUtils.swapFragment(
                                requireActivity(),
                                ProfileTypeSelectFragment::class.java,
                                ProfileTypeSelectFragment.TAG,
                                null
                            )
                        },
                        onImportModpack = {
                            val args = Bundle().apply {
                                putString("type", "MODPACKS")
                                putBoolean("bypass", true)
                            }
                            HyperUtils.swapFragment(
                                requireActivity(),
                                ContentInstallerFragment::class.java,
                                ContentInstallerFragment.TAG,
                                args
                            )
                        },
                        onEditInstance = { instance ->
                            HyperApplication.sExecutorService.execute {
                                try {
                                    val loadedAll = Instances.loadAllInstances()
                                    val fullInstance = loadedAll.find { it.mInstanceRoot == instance.mInstanceRoot }
                                    if (fullInstance != null) {
                                        HyperUtils.runOnUiThread {
                                            Instances.setSelectedInstance(fullInstance)
                                            HyperUtils.swapFragment(
                                                requireActivity(),
                                                InstanceEditorFragment::class.java,
                                                InstanceEditorFragment.TAG,
                                                null
                                            )
                                        }
                                    }
                                } catch (e: Exception) {
                                    HyperUtils.runOnUiThread { HyperUtils.showError(requireContext(), e) }
                                }
                            }
                        },
                        onRenameInstance = { instance, onRefresh ->
                            HyperApplication.sExecutorService.execute {
                                try {
                                    val loadedAll = Instances.loadAllInstances()
                                    val fullInstance = loadedAll.find { it.mInstanceRoot == instance.mInstanceRoot }
                                    if (fullInstance != null) {
                                        HyperUtils.runOnUiThread {
                                            showRenameDialog(fullInstance, onRefresh)
                                        }
                                    }
                                } catch (e: Exception) {
                                    HyperUtils.runOnUiThread { HyperUtils.showError(requireContext(), e) }
                                }
                            }
                        },
                        onDeleteInstance = { instance, onRefresh ->
                            HyperApplication.sExecutorService.execute {
                                try {
                                    val loadedAll = Instances.loadAllInstances()
                                    val fullInstance = loadedAll.find { it.mInstanceRoot == instance.mInstanceRoot }
                                    if (fullInstance != null) {
                                        HyperUtils.runOnUiThread {
                                            showDeleteConfirmDialog(fullInstance, onRefresh)
                                        }
                                    }
                                } catch (e: Exception) {
                                    HyperUtils.runOnUiThread { HyperUtils.showError(requireContext(), e) }
                                }
                            }
                        },
                        onAddShortcut = { instance ->
                            ShortcutUtils.createShortcut(requireContext(), instance)
                        }
                    )
                }
            }
        }
    }

    private fun showRenameDialog(instance: Instance, onRefresh: () -> Unit) {
        val dialogFragment = GenericComposeDialogFragment {
            DialogTextInput(
                title = getString(R.string.global_name),
                initialValue = instance.name ?: "",
                onConfirm = { newName ->
                    if (newName.isNotBlank()) {
                        instance.name = newName
                        instance.maybeWrite()
                        Toast.makeText(requireContext(), R.string.global_save, Toast.LENGTH_SHORT).show()
                        onRefresh()
                    }
                    dismiss()
                },
                onDismiss = { dismiss() }
            )
        }
        dialogFragment.show(parentFragmentManager, "rename_dialog")
    }

    private fun showDeleteConfirmDialog(instance: Instance, onRefresh: () -> Unit) {
        val dialogFragment = GenericComposeDialogFragment {
            SimpleAlertDialog(
                title = getString(R.string.instance_delete),
                text = getString(R.string.instance_delete_confirmation),
                confirmText = getString(R.string.global_delete),
                dismissText = getString(android.R.string.cancel),
                isDestructive = true,
                onConfirm = {
                    Instances.removeInstance(instance)
                    Toast.makeText(requireContext(), R.string.global_delete, Toast.LENGTH_SHORT).show()
                    onRefresh()
                    dismiss()
                },
                onDismiss = { dismiss() }
            )
        }
        dialogFragment.show(parentFragmentManager, "delete_dialog")
    }

    companion object {
        const val TAG = "InstanceSelectionFragment"
    }
}
