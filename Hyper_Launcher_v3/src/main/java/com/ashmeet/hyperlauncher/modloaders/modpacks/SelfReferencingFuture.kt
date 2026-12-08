package com.ashmeet.hyperlauncher.modloaders.modpacks

import android.util.Log
import okhttp3.internal.notify
import okhttp3.internal.wait
import java.util.concurrent.ExecutorService
import java.util.concurrent.Future

class SelfReferencingFuture(private val mFutureInterface: FutureInterface) {
    private val mFutureLock = Any()
    private var mMyFuture: Future<*>? = null

    fun startOnExecutor(executorService: ExecutorService): Future<*> {
        val future = executorService.submit { run() }
        synchronized(mFutureLock) {
            mMyFuture = future
            mFutureLock.notify()
        }
        return future
    }

    private fun run() {
        try {
            synchronized(mFutureLock) {
                if (mMyFuture == null) mFutureLock.wait()
            }
            mFutureInterface.run(mMyFuture)
        } catch (_: InterruptedException) {
            Log.i("SelfReferencingFuture", "Interrupted while acquiring own Future")
        }
    }

    fun interface FutureInterface {
        fun run(myFuture: Future<*>?)
    }
}
