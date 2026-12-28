package com.ashmeet.hyperlauncher.activity

import android.Manifest
import android.app.NotificationManager
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.system.Os
import android.util.Log
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.core.content.edit
import androidx.fragment.app.Fragment
import androidx.fragment.app.FragmentManager
import androidx.preference.Preference
import androidx.preference.PreferenceFragmentCompat
import com.ashmeet.hyperlauncher.authenticator.accounts.Accounts
import com.ashmeet.hyperlauncher.components.dialog.GenericComposeDialogFragment
import com.ashmeet.hyperlauncher.components.dialog.SimpleAlertDialog
import com.ashmeet.hyperlauncher.context.ContextAwareDoneListener
import com.ashmeet.hyperlauncher.context.ContextExecutor
import com.ashmeet.hyperlauncher.extra.ExtraConstants
import com.ashmeet.hyperlauncher.extra.ExtraCore
import com.ashmeet.hyperlauncher.extra.ExtraListener
import com.ashmeet.hyperlauncher.fragments.auth.AuthHostFragment
import com.ashmeet.hyperlauncher.fragments.home.MainMenuFragment
import com.ashmeet.hyperlauncher.fragments.installer.ContentInstallerFragment
import com.ashmeet.hyperlauncher.fragments.instances.InstanceDirectoryFragment
import com.ashmeet.hyperlauncher.fragments.servers.PartneredServersFragment
import com.ashmeet.hyperlauncher.fragments.settings.LauncherPreferenceFragment
import com.ashmeet.hyperlauncher.instances.InstanceInstaller
import com.ashmeet.hyperlauncher.instances.Instances
import com.ashmeet.hyperlauncher.modloaders.modpacks.cache.IconCacheJanitor
import com.ashmeet.hyperlauncher.screens.settings.preferences.LauncherPreferences
import com.ashmeet.hyperlauncher.tasks.AsyncVersionList
import com.ashmeet.hyperlauncher.tasks.HyperDownloader
import com.ashmeet.hyperlauncher.tasks.HyperExtras
import com.ashmeet.hyperlauncher.tracker.services.TrackerServiceKeeper
import com.ashmeet.hyperlauncher.tracker.state.TaskCountListener
import com.ashmeet.hyperlauncher.tracker.state.TrackerKeeper
import com.ashmeet.hyperlauncher.utils.Architecture
import com.ashmeet.hyperlauncher.utils.DiscordRpcManager
import com.ashmeet.hyperlauncher.utils.HyperUtils
import com.ashmeet.hyperlauncher.utils.NotificationUtils
import com.ashmeet.hyperlauncher.utils.ShortcutUtils
import com.ashmeet.hyperlauncher.utils.helper.LauncherComposeHelper
import com.ashmeet.hyperlauncher.utils.horizon.HorizonUtils
import com.google.android.material.snackbar.Snackbar
import com.google.android.play.core.appupdate.AppUpdateManagerFactory
import com.google.android.play.core.appupdate.AppUpdateOptions
import com.google.android.play.core.install.InstallStateUpdatedListener
import com.google.android.play.core.install.model.AppUpdateType
import com.google.android.play.core.install.model.InstallStatus
import com.google.android.play.core.install.model.UpdateAvailability
import net.ashmeet.hyperlauncher.BuildConfig
import net.ashmeet.hyperlauncher.R
import java.io.IOException

class LauncherActivity : BaseActivity(), PreferenceFragmentCompat.OnPreferenceStartFragmentCallback {

    private var mProgressServiceKeeper: TrackerServiceKeeper? = null
    private var mNotificationManager: NotificationManager? = null
    private lateinit var mRequestPermissionLauncher: ActivityResultLauncher<String>
    private lateinit var mUpdateActivityResultLauncher: ActivityResultLauncher<androidx.activity.result.IntentSenderRequest>


    private val mFragmentCallbackListener = object : FragmentManager.FragmentLifecycleCallbacks() {
        override fun onFragmentResumed(fm: FragmentManager, f: Fragment) {
            val isMain = f is MainMenuFragment
            LauncherComposeHelper.setSettingsIcon(
                if (isMain) com.ashmeet.hyperlauncher.utils.drawable.MaterialIconUtil.ICON_SETTINGS
                else com.ashmeet.hyperlauncher.utils.drawable.MaterialIconUtil.ICON_HOME
            )
            LauncherComposeHelper.setFileManagerVisible(isMain)
        }
    }


    private val mBackPreferenceListener = ExtraListener<String> { _, value ->
        if (value == "true") onBackPressedDispatcher.onBackPressed()
        false
    }


    private val mSelectAuthMethod = ExtraListener<Boolean> { _, value ->

        val manager = supportFragmentManager
        if (!value || manager.isStateSaved) return@ExtraListener false
        val fragment = manager.findFragmentById(R.id.container_fragment)

        if (fragment !is MainMenuFragment) return@ExtraListener false

        HyperUtils.swapFragment(this, AuthHostFragment::class.java, AuthHostFragment.TAG, null)
        false
    }


    private val mSettingButtonListener = View.OnClickListener {
        val manager = supportFragmentManager
        if (manager.isStateSaved) return@OnClickListener
        val fragment = manager.findFragmentById(R.id.container_fragment)
        if (fragment is MainMenuFragment) {
            HyperUtils.swapFragment(this, LauncherPreferenceFragment::class.java, SETTING_FRAGMENT_TAG, null)
        } else {

            HyperUtils.backToMainMenu(this)
        }
    }


    private val mInstanceDirectoryButtonListener = View.OnClickListener {
        val manager = supportFragmentManager
        if (manager.isStateSaved) return@OnClickListener
        val fragment = manager.findFragmentById(R.id.container_fragment)
        if (fragment is MainMenuFragment) {
            HyperUtils.swapFragment(this, InstanceDirectoryFragment::class.java, InstanceDirectoryFragment.TAG, null)
        }
    }


    private val mContentInstallerButtonListener = View.OnClickListener {
        val manager = supportFragmentManager
        if (manager.isStateSaved) return@OnClickListener
        val fragment = manager.findFragmentById(R.id.container_fragment)
        if (fragment is MainMenuFragment) {
            HyperUtils.swapFragment(this, ContentInstallerFragment::class.java, ContentInstallerFragment.TAG, null)
        }
    }


    private val mRecordingsGalleryButtonListener = View.OnClickListener {
        val manager = supportFragmentManager
        if (manager.isStateSaved) return@OnClickListener
        val fragment = manager.findFragmentById(R.id.container_fragment)
        if (fragment is MainMenuFragment) {
            HyperUtils.swapFragment(this, PartneredServersFragment::class.java, PartneredServersFragment.TAG, null)
        }
    }

    private val mLaunchGameListener = ExtraListener<Boolean> { _, _ ->
        if (TrackerKeeper.getTaskCount() > 0) {
            Toast.makeText(this, R.string.tasks_ongoing, Toast.LENGTH_LONG).show()
            return@ExtraListener false
        }

        val selectedInstance = Instances.loadSelectedInstance()

        if (selectedInstance == null) {
            Toast.makeText(this, R.string.no_instance, Toast.LENGTH_LONG).show()
            return@ExtraListener false
        }

        val installer = selectedInstance.installer
        if (installer != null) {
            installer.start()
            return@ExtraListener false
        }

        if (!HyperUtils.isValidString(selectedInstance.versionId)) {
            Toast.makeText(this, R.string.error_no_version, Toast.LENGTH_LONG).show()
            return@ExtraListener false
        }

        if (HorizonUtils.isHorizonInstance(selectedInstance)) {
            HorizonUtils.launchHorizon(this, selectedInstance.name)
            return@ExtraListener false
        }

        if (Accounts.getCurrent() == null) {
            Toast.makeText(this, R.string.no_saved_accounts, Toast.LENGTH_LONG).show()
            ExtraCore.setValue(ExtraConstants.SELECT_AUTH_METHOD, true)
            return@ExtraListener false
        }
        val normalizedVersionId = HyperExtras.normalizeVersionId(selectedInstance.versionId)
        val mcVersion = HyperExtras.getListedVersion(normalizedVersionId)
        HyperDownloader().start(
            this.assets,
            mcVersion,
            normalizedVersionId,
            ContextAwareDoneListener(this, normalizedVersionId)
        )
        false
    }

    private val mDoubleLaunchPreventionListener = TaskCountListener { taskCount ->


        if (taskCount > 0) {
            HyperUtils.runOnUiThread {
                mNotificationManager?.cancel(NotificationUtils.NOTIFICATION_ID_GAME_START)
            }
        }
        false
    }

    override fun setFullscreen(): Boolean {
        return LauncherPreferences.PREF_FULLSCREEN_LAUNCHER
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(null)
        LauncherComposeHelper.setContent(
            this,
            { mSettingButtonListener.onClick(null) },
            { mContentInstallerButtonListener.onClick(null) },
            { mInstanceDirectoryButtonListener.onClick(null) },
            { mRecordingsGalleryButtonListener.onClick(null) },
            object : LauncherComposeHelper.OnFragmentViewCreatedListener {
                override fun onCreated(view: ViewGroup) {
                    val fm = supportFragmentManager
                    val f = fm.findFragmentById(R.id.container_fragment)
                    if (f == null) {
                        fm.beginTransaction()
                            .setReorderingAllowed(true)
                            .replace(R.id.container_fragment, MainMenuFragment::class.java, null, MainMenuFragment.TAG)
                            .commitAllowingStateLoss()
                    } else {
                        fm.beginTransaction()
                            .setReorderingAllowed(true)
                            .replace(R.id.container_fragment, f, f.tag)
                            .commitAllowingStateLoss()
                    }
                }
            }
        )

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (supportFragmentManager.backStackEntryCount > 0) {
                    if (findViewById<View>(R.id.container_fragment) == null) {
                        Log.w("LauncherActivity", "onBackPressed: container not ready, ignoring")
                        return
                    }
                    supportFragmentManager.popBackStack()
                } else {
                    isEnabled = false
                    onBackPressedDispatcher.onBackPressed()
                    isEnabled = true
                }
            }
        })

        try {
            Os.setenv("TMPDIR", HyperUtils.DIR_CACHE?.absolutePath ?: "", true)
        } catch (e: Exception) {
            throw RuntimeException(e)
        }

        IconCacheJanitor.runJanitor()

        window.setBackgroundDrawable(null)
        mRequestPermissionLauncher = registerForActivityResult(
            ActivityResultContracts.RequestPermission()
        ) { isAllowed ->
            if (!isAllowed) HyperUtils.runOnUiThread {
                Toast.makeText(this, R.string.notification_permission_toast, Toast.LENGTH_LONG).show()
            }
        }
        mUpdateActivityResultLauncher = registerForActivityResult(
            ActivityResultContracts.StartIntentSenderForResult()
        ) { result ->
            if (result.resultCode != RESULT_OK) {
                Log.w("LauncherActivity", "Update flow failed! Result code: ${result.resultCode}")
            }
        }
        checkNotificationPermission {
            checkPreviousInstalls {
                checkX8664Warning()
            }
        }

        mNotificationManager = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
        TrackerKeeper.addTaskCountListener(mDoubleLaunchPreventionListener)
        mProgressServiceKeeper = TrackerServiceKeeper(this).also {
            TrackerKeeper.addTaskCountListener(it)
        }

        ExtraCore.addExtraListener(ExtraConstants.BACK_PREFERENCE, mBackPreferenceListener)
        ExtraCore.addExtraListener(ExtraConstants.SELECT_AUTH_METHOD, mSelectAuthMethod)
        ExtraCore.addExtraListener(ExtraConstants.LAUNCH_GAME, mLaunchGameListener)

        AsyncVersionList().getVersionList { versions ->
            ExtraCore.setValue(ExtraConstants.RELEASE_TABLE, versions)
        }

        checkForAppUpdate()
        handleIntent(intent)
    }

    private fun checkForAppUpdate() {
        val appUpdateManager = AppUpdateManagerFactory.create(this)
        
        val installStateUpdatedListener = InstallStateUpdatedListener { state ->
            if (state.installStatus() == InstallStatus.DOWNLOADED) {
                Snackbar.make(
                    findViewById(android.R.id.content),
                    "An update has been downloaded.",
                    Snackbar.LENGTH_INDEFINITE
                ).setAction("RESTART") {
                    appUpdateManager.completeUpdate()
                }.show()
            }
        }
        
        try {
            appUpdateManager.registerListener(installStateUpdatedListener)
        } catch (_: Exception) {}

        appUpdateManager.appUpdateInfo.addOnSuccessListener { appUpdateInfo ->
            if (appUpdateInfo.updateAvailability() == UpdateAvailability.UPDATE_AVAILABLE &&
                appUpdateInfo.isUpdateTypeAllowed(AppUpdateType.FLEXIBLE)) {
                try {
                    appUpdateManager.startUpdateFlowForResult(
                        appUpdateInfo,
                        mUpdateActivityResultLauncher,
                        AppUpdateOptions.newBuilder(AppUpdateType.FLEXIBLE).build()
                    )
                } catch (e: Exception) {
                    Log.e("LauncherActivity", "Failed to start update flow", e)
                }
            }
        }.addOnFailureListener {
            Log.e("LauncherActivity", "Failed to check for app update", it)
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIntent(intent)
    }

    private fun handleIntent(intent: Intent?) {
        if (intent == null) return
        val uri = intent.data
        if (uri != null && uri.scheme == "hyperlauncher" && uri.host == "discord-callback") {
            val fragment = uri.fragment ?: ""
            var token: String? = null
            if (fragment.isNotEmpty()) {
                val params = fragment.split("&")
                for (param in params) {
                    val parts = param.split("=")
                    if (parts.size == 2 && parts[0] == "access_token") {
                        token = parts[1]
                        break
                    }
                }
            }
            if (token.isNullOrEmpty()) {
                token = uri.getQueryParameter("access_token") ?: uri.getQueryParameter("code")
            }

            if (!token.isNullOrEmpty()) {
                LauncherPreferences.prefs.edit { putString("discord_token", token) }
                LauncherPreferences.PREF_DISCORD_TOKEN = token
                if (LauncherPreferences.PREF_ENABLE_RPC) {
                    DiscordRpcManager.startRpc()
                }
                Toast.makeText(this, "Logged in to Discord successfully!", Toast.LENGTH_LONG).show()
            }
        }

        val instanceName = intent.getStringExtra(ShortcutUtils.EXTRA_INSTANCE_NAME)
        if (instanceName != null) {
            HyperApplication.sExecutorService.execute {
                try {
                    val instances = Instances.loadAllInstances()
                    for (instance in instances) {
                        if (instance.mInstanceRoot?.name == instanceName) {
                            Instances.setSelectedInstance(instance)
                            HyperUtils.runOnUiThread { ExtraCore.setValue(ExtraConstants.LAUNCH_GAME, true) }
                            break
                        }
                    }
                } catch (e: IOException) {
                    Log.e("LauncherActivity", "Failed to load instances for shortcut", e)
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        ContextExecutor.setActivity(this)
        InstanceInstaller.postInstallCheck(this)

        val appUpdateManager = AppUpdateManagerFactory.create(this)
        appUpdateManager.appUpdateInfo.addOnSuccessListener { appUpdateInfo ->
            if (appUpdateInfo.installStatus() == InstallStatus.DOWNLOADED) {
                Snackbar.make(
                    findViewById(android.R.id.content),
                    "An update has been downloaded.",
                    Snackbar.LENGTH_INDEFINITE
                ).setAction("RESTART") {
                    appUpdateManager.completeUpdate()
                }.show()
            }
        }
    }

    override fun onPause() {
        super.onPause()
        ContextExecutor.clearActivity()
    }

    override fun onStart() {
        super.onStart()
        supportFragmentManager.registerFragmentLifecycleCallbacks(mFragmentCallbackListener, true)
    }

    override fun onDestroy() {
        super.onDestroy()
        mProgressServiceKeeper?.let { TrackerKeeper.removeTaskCountListener(it) }
        ExtraCore.removeExtraListenerFromValue(ExtraConstants.BACK_PREFERENCE, mBackPreferenceListener)
        ExtraCore.removeExtraListenerFromValue(ExtraConstants.SELECT_AUTH_METHOD, mSelectAuthMethod)
        ExtraCore.removeExtraListenerFromValue(ExtraConstants.LAUNCH_GAME, mLaunchGameListener)

        supportFragmentManager.unregisterFragmentLifecycleCallbacks(mFragmentCallbackListener)
    }

    override fun onPreferenceStartFragment(caller: PreferenceFragmentCompat, pref: Preference): Boolean {
        val fragmentName = pref.fragment ?: return false
        return try {
            @Suppress("UNCHECKED_CAST")
            val fragmentClass = classLoader.loadClass(fragmentName) as Class<out Fragment>
            HyperUtils.swapFragment(this, fragmentClass, null, pref.extras)
            true
        } catch (e: ClassNotFoundException) {
            Log.e("LauncherActivity", "Could not find fragment class: $fragmentName", e)
            false
        }
    }

    fun askForPermission(minApi: Int, permission: String) {
        if (Build.VERSION.SDK_INT < minApi) return
        mRequestPermissionLauncher.launch(permission)
    }

    fun checkForPermission(minApi: Int, permission: String): Boolean {
        return Build.VERSION.SDK_INT < minApi ||
                ContextCompat.checkSelfPermission(this, permission) != PackageManager.PERMISSION_DENIED
    }

    private fun checkNotificationPermission(onComplete: () -> Unit) {
        if (LauncherPreferences.PREF_SKIP_NOTIFICATION_PERMISSION_CHECK ||
            checkForPermission(33, Manifest.permission.POST_NOTIFICATIONS)
        ) {
            onComplete()
            return
        }
        showNotificationPermissionReasoning(onComplete)
    }

    private fun checkPreviousInstalls(onComplete: () -> Unit) {
        if (!LauncherPreferences.PREF_MIGRATION_NOTICE) {
            onComplete()
            return
        }
        HyperApplication.sExecutorService.execute {
            val packages = arrayOf("git.artdeell.mjlaunch", "git.artdeell.mojo")
            var foundPackage = false
            for (s in packages) {
                if (s == BuildConfig.APPLICATION_ID) continue

                packageManager.getLaunchIntentForPackage(s) ?: continue
                foundPackage = true
                HyperUtils.runOnUiThread {
                    val dialogFragment = GenericComposeDialogFragment {
                        SimpleAlertDialog(
                            title = getString(R.string.migration_progress_warning_title),
                            text = getString(R.string.migration_notice),
                            confirmText = getString(android.R.string.ok),
                            onConfirm = {
                                LauncherPreferences.DEFAULT_PREF?.edit { putBoolean("migrationNotice", false) }
                                LauncherPreferences.PREF_MIGRATION_NOTICE = false
                                dismiss()
                                onComplete()
                            },
                            onDismiss = {
                                LauncherPreferences.PREF_MIGRATION_NOTICE = false
                                dismiss()
                                onComplete()
                            }
                        )
                    }
                    dialogFragment.show(supportFragmentManager, "migration_notice_dialog")
                }
                break
            }
            if (!foundPackage) {
                onComplete()
            }
        }
    }

    private fun showNotificationPermissionReasoning(onDismissed: () -> Unit) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            HyperUtils.runOnUiThread {
                val dialogFragment = GenericComposeDialogFragment {
                    SimpleAlertDialog(
                        title = getString(R.string.notification_permission_dialog_title),
                        text = getString(R.string.notification_permission_dialog_text),
                        confirmText = getString(android.R.string.ok),
                        dismissText = getString(android.R.string.cancel),
                        onConfirm = {
                            dismiss()
                            askForPermission(33, Manifest.permission.POST_NOTIFICATIONS)
                            onDismissed()
                        },
                        onDismiss = {
                            dismiss()
                            handleNoNotificationPermission()
                            onDismissed()
                        }
                    )
                }
                dialogFragment.show(supportFragmentManager, "notification_permission_dialog")
            }
        } else {
            onDismissed()
        }
    }

    private fun handleNoNotificationPermission() {
        LauncherPreferences.PREF_SKIP_NOTIFICATION_PERMISSION_CHECK = true
        LauncherPreferences.DEFAULT_PREF?.edit {
            putBoolean(LauncherPreferences.PREF_KEY_SKIP_NOTIFICATION_CHECK, true)
        }
    }

    private fun checkX8664Warning() {
        if (Architecture.getDeviceArchitecture() == Architecture.ARCH_X86_64) {
            val shown = LauncherPreferences.DEFAULT_PREF?.getBoolean("x86_64_warning_shown", false) ?: false
            if (!shown) {
                HyperUtils.runOnUiThread {
                    val dialogFragment = GenericComposeDialogFragment {
                        SimpleAlertDialog(
                            title = "x86_64 Architecture Warning",
                            text = "Some native libraries may be missing on x86_64. Please use a native launcher for Windows or Linux if supported.",
                            confirmText = getString(android.R.string.ok),
                            onConfirm = {
                                LauncherPreferences.DEFAULT_PREF?.edit { putBoolean("x86_64_warning_shown", true) }
                                dismiss()
                            },
                            onDismiss = {
                                dismiss()
                            }
                        )
                    }
                    dialogFragment.show(supportFragmentManager, "x86_64_warning_dialog")
                }
            }
        }
    }

    companion object {
        const val SETTING_FRAGMENT_TAG = "SETTINGS_FRAGMENT"
    }
}
