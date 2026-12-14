package com.ashmeet.hyperlauncher.authenticator.accounts

import android.util.Log
import androidx.core.content.edit
import com.ashmeet.hyperlauncher.screens.settings.preferences.LauncherPreferences
import com.ashmeet.hyperlauncher.utils.FileUtils
import com.ashmeet.hyperlauncher.utils.HyperUtils
import com.ashmeet.hyperlauncher.utils.JSONUtils
import java.io.File
import java.io.IOException
import java.util.Collections
import java.util.UUID

class Accounts private constructor(val accounts: List<Account>, val selectionIndex: Int) {

    fun interface Setter {
        @Throws(IOException::class)
        fun writeAccount(account: Account)
    }

    companion object {
        private const val PROFILE_PREF_FILE = "selected_account_file"

        @JvmStatic
        @Throws(IOException::class)
        fun load(): Accounts {
            val accountsDir = File(HyperUtils.DIR_ACCOUNT_NEW ?: "")
            synchronized(Accounts::class.java) {
                FileUtils.ensureDirectory(accountsDir)
            }
            val accountFiles = accountsDir.listFiles() ?: throw IOException("Failed to create account directory")
            val selectedAccount = selectedAccountName
            val accountsList = ArrayList<Account>(accountFiles.size)
            var selectedAccountIdx = 0
            for (accFile in accountFiles) {
                val account = loadAccount(accFile) ?: continue
                accountsList.add(account)
                if (accFile.name == selectedAccount) {
                    selectedAccountIdx = accountsList.size - 1
                }
            }
            accountsList.trimToSize()
            return Accounts(Collections.unmodifiableList(accountsList), selectedAccountIdx)
        }

        @JvmStatic
        fun loadAccount(source: File?): Account? {
            if (source == null || !source.exists() || (source.length() == 0L)) {
                return null
            }
            val acc: Account? = try {
                JSONUtils.readFromFile(source, Account::class.java)
            } catch (e: Exception) {
                Log.w("Accounts", "Failed to load account from file: " + source.name, e)
                return null
            }
            if (acc == null) return null
            acc.mSaveLocation = source

            if (acc.expiresAt == 0L && acc.refreshToken != "0" && acc.refreshToken.isNotEmpty()) {
                acc.expiresAt = System.currentTimeMillis() + 86400000
                try {
                    acc.save()
                } catch (_: IOException) {
                }
            }
            return acc
        }

        private val selectedAccountName: String
            get() = LauncherPreferences.DEFAULT_PREF?.getString(PROFILE_PREF_FILE, "") ?: ""

        @JvmStatic
        fun getCurrent(): Account? {
            val selectedAccount = selectedAccountName
            return loadAccount(File(HyperUtils.DIR_ACCOUNT_NEW, selectedAccount))
        }

        private fun pickAccountPath(): File {
            var profilePath: File
            do {
                val profileName = UUID.randomUUID().toString()
                profilePath = File(HyperUtils.DIR_ACCOUNT_NEW, profileName)
            } while (profilePath.exists())
            return profilePath
        }

        @JvmStatic
        @Throws(IOException::class)
        fun create(setter: Setter): Account {
            val account = Account()
            setter.writeAccount(account)
            account.mSaveLocation = pickAccountPath()
            account.save()
            return account
        }

        @JvmStatic
        fun setCurrent(account: Account) {
            LauncherPreferences.DEFAULT_PREF
                ?.edit {
                    putString(PROFILE_PREF_FILE, account.mSaveLocation?.name ?: "")
                }
        }

        @JvmStatic
        fun delete() {
            val currentAccount = getCurrent()
            if (currentAccount != null) {
                delete(currentAccount)
            } else {
                val selected = selectedAccountName
                if (selected.isNotBlank()) {
                    val file = File(HyperUtils.DIR_ACCOUNT_NEW, selected)
                    if (file.exists()) {
                        file.delete()
                    }
                }
                LauncherPreferences.DEFAULT_PREF?.edit {
                    remove(PROFILE_PREF_FILE)
                }
            }
        }

        @JvmStatic
        fun delete(account: Account) {
            try {
                account.mSaveLocation?.let { file ->
                    if (file.exists()) {
                        file.delete()
                    }
                }
            } catch (e: Exception) {
                Log.w("Accounts", "Failed to delete account file", e)
            }

            val currentSelected = selectedAccountName
            if (currentSelected == account.mSaveLocation?.name) {
                LauncherPreferences.DEFAULT_PREF?.edit {
                    remove(PROFILE_PREF_FILE)
                }
                try {
                    val accountsDir = File(HyperUtils.DIR_ACCOUNT_NEW ?: "")
                    val remainingFiles = accountsDir.listFiles()?.filter { it.isFile } ?: emptyList()
                    if (remainingFiles.isNotEmpty()) {
                        LauncherPreferences.DEFAULT_PREF?.edit {
                            putString(PROFILE_PREF_FILE, remainingFiles[0].name)
                        }
                    }
                } catch (_: Exception) {}
            }
        }
    }
}
