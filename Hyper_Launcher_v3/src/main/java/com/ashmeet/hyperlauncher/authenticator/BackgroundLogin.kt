package com.ashmeet.hyperlauncher.authenticator

import com.ashmeet.hyperlauncher.authenticator.accounts.Account
import com.ashmeet.hyperlauncher.authenticator.listener.LoginListener

interface BackgroundLogin {
    fun createAccount(loginListener: LoginListener, code: String?)
    fun refreshAccount(loginListener: LoginListener, account: Account)

    interface Creator {
        fun create(): BackgroundLogin
    }
}
