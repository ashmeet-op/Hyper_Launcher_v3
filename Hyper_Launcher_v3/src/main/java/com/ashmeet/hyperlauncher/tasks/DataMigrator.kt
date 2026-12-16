package com.ashmeet.hyperlauncher.tasks

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.StatFs
import android.provider.DocumentsContract
import android.util.Log
import android.widget.Toast
import com.ashmeet.hyperlauncher.activity.HyperApplication
import com.ashmeet.hyperlauncher.tracker.TrackerLayout
import com.ashmeet.hyperlauncher.utils.HyperUtils
import net.ashmeet.hyperlauncher.R
import java.io.File
import java.io.IOException

class DataMigrator(private val activity: Activity, private val uri: Uri) {
    private var progress: Double = 0.0

    private fun updateProgress(step: Double, entry: String) {
        progress += step
        TrackerLayout.setTracker(
            TrackerLayout.DATA_MIGRATION,
            100.0.coerceAtMost(progress).toInt(),
            activity.getString(R.string.migration_progress_copying, entry)
        )
    }

    private fun getFilesUri(uri: Uri): Uri {
        val projection = arrayOf(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
        val to = arrayOf("files")
        activity.contentResolver.query(uri, projection, null, to, null)?.use { cursor ->
            if (!cursor.moveToFirst()) throw IllegalArgumentException()
            return DocumentsContract.buildChildDocumentsUriUsingTree(uri, cursor.getString(0))
        };  throw IllegalArgumentException()
    }

    private fun executeMigrate() {
        val root = File(HyperUtils.DIR_GAME_HOME)
        val stat = StatFs(root.absolutePath)
        val space = stat.availableBytes
        if (MIN_FREE_SPACE > space) {
            HyperUtils.dialogOnUiThread(
                activity,
                activity.getString(R.string.migration_progress_warning_title),
                activity.getString(R.string.migration_progress_space, MIN_FREE_SPACE - space)
            )
            return
        }
        Log.i("DataMigration", "Begin data migration!")
        TrackerLayout.setTracker(TrackerLayout.DATA_MIGRATION, 0)
        try {
            activity.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            val treeUri = DocumentsContract.buildDocumentUriUsingTree(uri, DocumentsContract.getTreeDocumentId(uri))
            val resolvedUri = resolveSourceUri(treeUri)
            copyFileTree(activity, getFilesUri(resolvedUri), root, 100.0)
            HyperUtils.runOnUiThread { Toast.makeText(activity, R.string.migration_progress_finish, Toast.LENGTH_LONG).show() }
        } catch (e: Exception) {
            Log.e("DataMigration", "Failed to import data to the launcher: ${e.message}")
            HyperUtils.runOnUiThread { Toast.makeText(activity, R.string.migration_progress_failed, Toast.LENGTH_LONG).show() }
            HyperUtils.showErrorRemote(e)
        }
        progress = 0.0
        Log.i("DataMigration", "End data migration!")
        TrackerLayout.clearTracker(TrackerLayout.DATA_MIGRATION)
    }

    private fun resolveSourceUri(treeUri: Uri): Uri {
        val targets = arrayOf("git.artdeell.mjlaunch", "git.artdeell.mojo")
        for (target in targets) {
            val found = findChild(treeUri, target)
            if (found != null) return found
        }
        return treeUri
    }

    private fun findChild(uri: Uri, name: String): Uri? {
        val projection = arrayOf(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
        val selectionArgs = arrayOf(name)
        try {
            activity.contentResolver.query(uri, projection, null, selectionArgs, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    return DocumentsContract.buildDocumentUriUsingTree(uri, cursor.getString(0))
                }
            }
        } catch (_: Exception) {
        }

        val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(uri, DocumentsContract.getDocumentId(uri))
        try {
            activity.contentResolver.query(childrenUri, TREE_PROJECTION, null, null, null)?.use { cursor ->
                while (cursor.moveToNext()) {
                    val displayName = cursor.getString(cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_DISPLAY_NAME))
                    if (name == displayName) {
                        val id = cursor.getString(cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_DOCUMENT_ID))
                        return DocumentsContract.buildDocumentUriUsingTree(uri, id)
                    }
                }
            }
        } catch (_: Exception) {
        }
        return null
    }

    fun migrateData() {
        val authority = uri.authority ?: return

        if (!authority.contains(activity.getString(R.string.group_id)) && "com.android.externalstorage.documents" != authority) {
            Toast.makeText(activity, R.string.migration_progress_foreign, Toast.LENGTH_LONG).show()
            return
        }

        if (authority == activity.getString(R.string.storageProviderAuthorities)) {
            Toast.makeText(activity, R.string.migration_progress_self, Toast.LENGTH_LONG).show()
            return
        }
        HyperApplication.sExecutorService.submit { executeMigrate() }
    }

    private fun sanitizeFilename(displayName: String?): String {
        if (displayName == null) return "unknown"
        val segments = displayName.split("/")
        val fileName = segments[segments.size - 1]
        return fileName.replace("..", "_").replace("/", "_")
    }

    private fun copyFileTree(activity: Activity, source: Uri, dest: File, progressPortion: Double) {
        val cr = activity.contentResolver
        cr.query(source, TREE_PROJECTION, null, null, null)?.use { cursor ->
            val count = cursor.count
            val step = progressPortion / count.toDouble()
            cursor.moveToPosition(-1)
            while (cursor.moveToNext()) {
                val rawFile = cursor.getString(cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_DISPLAY_NAME))
                val file = sanitizeFilename(rawFile)
                val type = cursor.getString(cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_MIME_TYPE))
                val id = cursor.getString(cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_DOCUMENT_ID))
                val size = cursor.getLong(cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_SIZE))
                val child = DocumentsContract.buildChildDocumentsUriUsingTree(source, id)
                if (type == DocumentsContract.Document.MIME_TYPE_DIR) {
                    val destDir = File(dest, file)

                    if (destDir.exists() && dest.name == "instances") continue
                    if (!destDir.exists() && !destDir.mkdirs()) {
                        throw IOException("Failed to create directory: $destDir")
                    }
                    copyFileTree(activity, child, destDir, step)
                } else {
                    val destFileName = if (file == "mojo_instance.json" || file == "mj_instance.json") {
                        "hyper_instance.json"
                    } else {
                        file
                    }
                    val destFile = File(dest, destFileName)

                    if (destFile.length() == size) continue
                    val inputStream = cr.openInputStream(child) ?: continue
                    HyperUtils.write(inputStream, destFile)
                }
                updateProgress(step, file)
            }
        } ?: throw IllegalArgumentException()
    }

    companion object {
        private const val MIN_FREE_SPACE = 2048
        private val TREE_PROJECTION = arrayOf(
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_MIME_TYPE,
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_SIZE
        )
    }
}
