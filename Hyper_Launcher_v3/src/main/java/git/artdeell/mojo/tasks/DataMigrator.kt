package git.artdeell.mojo.tasks

import android.annotation.SuppressLint
import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.StatFs
import android.provider.DocumentsContract
import android.util.Log
import android.widget.Toast
import com.ashmeet.hyperlauncher.activity.HyperApplication.Companion.sExecutorService
import com.ashmeet.hyperlauncher.tracker.TrackerLayout
import com.ashmeet.hyperlauncher.utils.HyperUtils
import net.ashmeet.hyperlauncher.R
import java.io.File
import java.io.IOException
import kotlin.math.min

/**
 * A class for migrating data from other launcher installations
 */
class DataMigrator
/** Initialize data migrator
 * @param activity App activity
 * @param uri Uri to the external root directory of the source installation (i.e. /sdcard/Android/data/git.artdeell.../). Must have "files" subdir
 */(private val activity: Activity, private val uri: Uri) {
    private var progress = 0.0

    private fun updateProgress(step: Double, entry: String?) {
        progress += step
        TrackerLayout.setTracker(
            TrackerLayout.DATA_MIGRATION, min(100, progress.toInt()), activity.getString(
                R.string.migration_progress_copying, entry
            )
        )
    }

    private fun getFilesUri(uri: Uri): Uri {
        // Extract files subdirectory not to confuse copyFileTree
        // Actually it shouldn't confuse anymore, but we copy files directly into "files" subdir already
        val projection = arrayOf<String?>(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
        val to = arrayOf<String?>("files")
        val cursor = activity.contentResolver.query(uri, projection, null, to, null)
        requireNotNull(cursor)
        cursor.moveToFirst()
        return DocumentsContract.buildChildDocumentsUriUsingTree(uri, cursor.getString(0))
    }

    private fun executeMigrate() {
        val root = File(HyperUtils.DIR_GAME_HOME)
        val stat = StatFs(root.absolutePath)
        val space = stat.availableBytes
        if (MIN_FREE_SPACE > space) {
            HyperUtils.dialogOnUiThread(
                activity, activity.getString(R.string.migration_progress_warning_title),
                activity.getString(R.string.migration_progress_space, MIN_FREE_SPACE - space)
            )
            return
        }
        Log.i("DataMigration", "Begin data migration!")
        TrackerLayout.setTracker(TrackerLayout.DATA_MIGRATION, 0)
        try {
            activity.contentResolver
                .takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            copyFileTree(
                activity,
                getFilesUri(
                    DocumentsContract.buildDocumentUriUsingTree(
                        uri,
                        DocumentsContract.getTreeDocumentId(uri)
                    )
                ),
                root,
                100.0
            )
            renameMojoInstanceFiles(root)
            HyperUtils.runOnUiThread {
                Toast.makeText(
                    activity,
                    R.string.migration_progress_finish,
                    Toast.LENGTH_LONG
                ).show()
            }
        } catch (e: Exception) {
            Log.e("DataMigration", "Failed to import data to the launcher: " + e.message)
            HyperUtils.runOnUiThread {
                Toast.makeText(
                    activity,
                    R.string.migration_progress_failed,
                    Toast.LENGTH_LONG
                ).show()
            }
            HyperUtils.showErrorRemote(e)
        }
        progress = 0.0
        Log.i("DataMigration", "End data migration!")
        TrackerLayout.clearTracker(TrackerLayout.DATA_MIGRATION)
    }

    private fun renameMojoInstanceFiles(root: File) {
        val instancesDir = File(root, "instances")
        if (instancesDir.exists() && instancesDir.isDirectory) {
            instancesDir.listFiles()?.forEach { instanceFolder ->
                if (instanceFolder.isDirectory) {
                    val hyperFile = File(instanceFolder, "hyper_instance.json")
                    val mojoFile = File(instanceFolder, "mojo_instance.json")
                    if (mojoFile.exists() && !hyperFile.exists()) {
                        mojoFile.renameTo(hyperFile)
                    }
                    val mjFile = File(instanceFolder, "mj_instance.json")
                    if (mjFile.exists() && !hyperFile.exists()) {
                        mjFile.renameTo(hyperFile)
                    }
                }
            }
        }
    }

    /**
     * Migrate data from other MojoLauncher installations.
     */
    fun migrateData() {
        sExecutorService.submit { this.executeMigrate() }
    }

    // Copy a file tree into the home directory
    // The progress bar here works easy & dumb: each entry is a portion of initial 100 percents
    // Each file will increment the progress by this portion, each directory will receive the portion
    // to further divide it by files/folders amount in this directory
    // both files in the end will increment the progress bar by the portion this call received
    // Folder1(100%)
    //          -> Folder2(50%), File2(50%)
    //                  -> Folder3(25%), File3(25%)
    //                          -> (File4(12,5%), File5(12,5%)
    // Surprisingly no LLM model told me about this algorithm lol
    @SuppressLint("UnsafeContentProviderFilename", "PathTraversal",
        "UnsanitizedFilenameFromContentProvider"
    )
    @Throws(IOException::class)
    private fun copyFileTree(activity: Activity, source: Uri, dest: File, progressPortion: Double) {
        val cr = activity.contentResolver
        cr.query(source, TREE_PROJECTION, null, null, null).use { cursor ->
            requireNotNull(cursor)
            val count = cursor.count
            val step = progressPortion / count.toDouble()
            cursor.moveToPosition(-1)
            while (cursor.moveToNext()) {
                val rawFile =
                    cursor.getString(cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_DISPLAY_NAME)) ?: continue
                val file = File(rawFile).name
                val type =
                    cursor.getString(cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_MIME_TYPE))
                val id =
                    cursor.getString(cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_DOCUMENT_ID))
                val size =
                    cursor.getLong(cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_SIZE))
                val child = DocumentsContract.buildChildDocumentsUriUsingTree(source, id)
                if (type == DocumentsContract.Document.MIME_TYPE_DIR) {
                    val destDir = File(dest, file)
                    // Prevent instance collisions
                    if (destDir.exists() && dest.name == "instances") continue
                    if (!destDir.exists()) destDir.mkdirs()
                    copyFileTree(activity, child, destDir, step)
                } else {
                    val destFileName = if (file == "mojo_instance.json" || file == "mj_instance.json") {
                        "hyper_instance.json"
                    } else {
                        file
                    }
                    val destFile = File(dest, destFileName)
                    // Ignore files with the same size
                    // I mean this check may trigger for non-equal files, but this is designed only for clean import anyway
                    if (destFile.length() == size) continue
                    val inputStream = cr.openInputStream(child) ?: continue
                    HyperUtils.write(inputStream, destFile)
                }
                updateProgress(step, file)
            }
        }
    }

    companion object {
        private const val MIN_FREE_SPACE = 2048 // required free space in megabytes
        private val TREE_PROJECTION = arrayOf<String?>(
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_MIME_TYPE,
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_SIZE
        )
    }
}
