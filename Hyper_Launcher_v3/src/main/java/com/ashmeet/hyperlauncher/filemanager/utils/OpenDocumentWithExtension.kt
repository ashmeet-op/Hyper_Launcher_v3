package com.ashmeet.hyperlauncher.filemanager.utils

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.webkit.MimeTypeMap
import androidx.activity.result.contract.ActivityResultContract
import com.ashmeet.hyperlauncher.activity.HyperApplication
import java.util.concurrent.Future

class OpenDocumentWithExtension(extension: String) : ActivityResultContract<Any?, Uri?>() {
    private val extensionMimeTypeFuture: Future<String> = HyperApplication.sExecutorService.submit<String> {
        var extensionMimeType = MimeTypeMap.getSingleton().getMimeTypeFromExtension(extension)
        if (extensionMimeType == null) extensionMimeType = "*/*"
        extensionMimeType
    }

    override fun createIntent(context: Context, input: Any?): Intent {
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT)
        intent.addCategory(Intent.CATEGORY_OPENABLE)
        try {
            intent.type = extensionMimeTypeFuture.get()
        } catch (e: Exception) {
            throw RuntimeException(e)
        }
        return intent
    }

    override fun getSynchronousResult(context: Context, input: Any?): SynchronousResult<Uri?>? {
        return null
    }

    override fun parseResult(resultCode: Int, intent: Intent?): Uri? {
        if (intent == null || resultCode != Activity.RESULT_OK) return null
        return intent.data
    }
}
