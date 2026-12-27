package com.ashmeet.hyperlauncher.context

import android.content.Context
import android.content.DialogInterface
import android.os.Looper
import androidx.appcompat.app.AlertDialog
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.LifecycleOwner
import com.ashmeet.hyperlauncher.utils.HyperUtils
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import okhttp3.internal.notifyAll
import okhttp3.internal.wait
import java.util.concurrent.atomic.AtomicBoolean

abstract class LifecycleAwareAlertDialog : LifecycleEventObserver {
    private var mLifecycle: Lifecycle? = null
    private var mDialog: AlertDialog? = null
    private var mLifecycleEnded = false

    fun show(lifecycle: Lifecycle, context: Context, dialogCreator: DialogCreator) {
        mLifecycleEnded = false
        mLifecycle = lifecycle
        if (lifecycle.currentState == Lifecycle.State.DESTROYED) {
            mLifecycleEnded = true
            dialogHidden(mLifecycleEnded)
            return
        }
        val builder = MaterialAlertDialogBuilder(context)
        builder.setOnDismissListener(wrapDismissListener(null))
        dialogCreator.createDialog(this, builder)
        lifecycle.addObserver(this)
        mDialog = builder.show()
    }

    protected abstract fun dialogHidden(lifecycleEnded: Boolean)

    protected fun dispatchDialogHidden() {
        Exception().printStackTrace()
        dialogHidden(mLifecycleEnded)
        mLifecycle?.removeObserver(this)
    }

    override fun onStateChanged(source: LifecycleOwner, event: Lifecycle.Event) {
        if (event == Lifecycle.Event.ON_DESTROY) {
            mDialog?.dismiss()
            mLifecycleEnded = true
        }
    }

    fun wrapDismissListener(listener: DialogInterface.OnCancelListener?): DialogInterface.OnDismissListener {
        return DialogInterface.OnDismissListener { dialog ->
            dispatchDialogHidden()
            listener?.onCancel(dialog)
        }
    }

    fun interface DialogCreator {
        fun createDialog(
            alertDialog: LifecycleAwareAlertDialog,
            dialogBuilder: MaterialAlertDialogBuilder
        )
    }

    companion object {
        @JvmStatic
        @Throws(InterruptedException::class)
        fun haltOnDialog(
            lifecycle: Lifecycle,
            context: Context,
            dialogCreator: DialogCreator
        ): Boolean {
            val waitLock = Any()
            val hasLifecycleEnded = AtomicBoolean(false)

            val showDialogRunnable = Runnable {
                val lifecycleAwareDialog = object : LifecycleAwareAlertDialog() {
                    override fun dialogHidden(lifecycleEnded: Boolean) {
                        hasLifecycleEnded.set(lifecycleEnded)
                        synchronized(waitLock) {
                            waitLock.notifyAll()
                        }
                    }
                }
                lifecycleAwareDialog.show(lifecycle, context, dialogCreator)
            }

            if (Looper.myLooper() == Looper.getMainLooper()) {
                showDialogRunnable.run()
            } else {
                synchronized(waitLock) {
                    HyperUtils.runOnUiThread(showDialogRunnable)
                    waitLock.wait()
                }
            }
            return hasLifecycleEnded.get()
        }
    }
}
