package com.ashmeet.hyperlauncher.authenticator.listener

import com.ashmeet.hyperlauncher.authenticator.accounts.Account

interface LoginListener {
    fun onLoginDone(account: Account?)
    fun onLoginError(errorMessage: Throwable)
    fun onLoginProgress(step: Int)
    fun setMaxLoginProgress(max: Int)
}
