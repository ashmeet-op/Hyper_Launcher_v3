package com.ashmeet.hyperbackend.tasks;

import static com.ashmeet.hyperlauncher.activity.HyperApplication.sExecutorService;

import android.app.Activity;
import android.content.ContentResolver;
import android.content.Intent;
import android.database.Cursor;
import android.net.Uri;
import android.os.StatFs;
import android.provider.DocumentsContract;
import android.util.Log;
import android.widget.Toast;

import com.ashmeet.hyperlauncher.tracker.TrackerLayout;

import net.ashmeet.hyperlauncher.R;
import com.ashmeet.hyperlauncher.utils.HyperUtils;

import java.io.File;
import java.io.IOException;
import java.util.Objects;


public class DataMigrator {
    private final Uri uri;
    private final Activity activity;
    private double progress;
    private static final int MIN_FREE_SPACE = 2048;
    private static final String[] TREE_PROJECTION = {
                DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                DocumentsContract.Document.COLUMN_MIME_TYPE,
                DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                DocumentsContract.Document.COLUMN_SIZE
    };

    public DataMigrator(Activity activity, Uri uri){
        this.activity = activity;
        this.uri = uri;
    }

    private void updateProgress(double step, String entry){
        progress += step;
        TrackerLayout.setTracker(TrackerLayout.DATA_MIGRATION, Math.min(100, (int) progress), activity.getString(R.string.migration_progress_copying, entry));
    }

    private Uri getFilesUri(Uri uri){
        String[] projection = {DocumentsContract.Document.COLUMN_DOCUMENT_ID};
        String[] to = {"files"};
        try (Cursor cursor = activity.getContentResolver().query(uri, projection, null, to, null)) {
            if (cursor == null) throw new IllegalArgumentException();
            cursor.moveToFirst();
            return DocumentsContract.buildChildDocumentsUriUsingTree(uri, cursor.getString(0));
        }
    }

    private void executeMigrate(){
        File root = new File(HyperUtils.DIR_GAME_HOME);
        StatFs stat = new StatFs(root.getAbsolutePath());
        long space = stat.getAvailableBytes();
        if(MIN_FREE_SPACE > space){
            HyperUtils.dialogOnUiThread(activity, activity.getString(R.string.migration_progress_warning_title),
                    activity.getString(R.string.migration_progress_space, MIN_FREE_SPACE - space));
            return;
        }
        Log.i("DataMigration", "Begin data migration!");
        TrackerLayout.setTracker(TrackerLayout.DATA_MIGRATION, 0);
        try {
            activity.getContentResolver().takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION);
            Uri treeUri = DocumentsContract.buildDocumentUriUsingTree(uri, DocumentsContract.getTreeDocumentId(uri));
            Uri resolvedUri = resolveSourceUri(treeUri);
            copyFileTree(activity, getFilesUri(resolvedUri), root, 100);
            HyperUtils.runOnUiThread(() -> Toast.makeText(activity, R.string.migration_progress_finish, Toast.LENGTH_LONG).show());
        } catch (Exception e) {
            Log.e("DataMigration", "Failed to import data to the launcher: " + e.getMessage());
            HyperUtils.runOnUiThread(() -> Toast.makeText(activity, R.string.migration_progress_failed, Toast.LENGTH_LONG).show());
            HyperUtils.showErrorRemote(e);
        }
        progress = 0;
        Log.i("DataMigration", "End data migration!");
        TrackerLayout.clearTracker(TrackerLayout.DATA_MIGRATION);
    }

    private Uri resolveSourceUri(Uri treeUri) {

        String[] targets = {"git.artdeell.mjlaunch", "git.artdeell.mojo"};
        for (String target : targets) {
            Uri found = findChild(treeUri, target);
            if (found != null) return found;
        }
        return treeUri;
    }

    private Uri findChild(Uri uri, String name) {
        String[] projection = {DocumentsContract.Document.COLUMN_DOCUMENT_ID};
        String[] selectionArgs = {name};
        try (Cursor cursor = activity.getContentResolver().query(uri, projection, null, selectionArgs, null)) {
            if (cursor != null && cursor.moveToFirst()) {
                return DocumentsContract.buildDocumentUriUsingTree(uri, cursor.getString(0));
            }
        } catch (Exception ignored) {
        }


        Uri childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(uri, DocumentsContract.getDocumentId(uri));
        try (Cursor cursor = activity.getContentResolver().query(childrenUri, TREE_PROJECTION, null, null, null)) {
            if (cursor != null) {
                while (cursor.moveToNext()) {
                    String displayName = cursor.getString(cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_DISPLAY_NAME));
                    if (name.equals(displayName)) {
                        String id = cursor.getString(cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_DOCUMENT_ID));
                        return DocumentsContract.buildDocumentUriUsingTree(uri, id);
                    }
                }
            }
        } catch (Exception ignored) {
        }
        return null;
    }


    public void migrateData(){
        String authority = uri.getAuthority();
        if(authority == null) return;

        if(!authority.contains(activity.getString(R.string.group_id)) && !"com.android.externalstorage.documents".equals(authority)) {
            Toast.makeText(activity, R.string.migration_progress_foreign, Toast.LENGTH_LONG).show();
            return;
        }

        if(authority.equals(activity.getString(R.string.storageProviderAuthorities))){
            Toast.makeText(activity, R.string.migration_progress_self, Toast.LENGTH_LONG).show();
            return;
        }
        sExecutorService.submit(this::executeMigrate);
    }

    private String sanitizeFilename(String displayName) {
        if (displayName == null) return "unknown";
        String[] segments = displayName.split("/");
        String fileName = segments[segments.length - 1];
        return fileName.replace("..", "_").replace("/", "_");
    }

    private void copyFileTree(Activity activity, Uri source, File dest, double progressPortion) throws IOException {
        ContentResolver cr = activity.getContentResolver();
        try(Cursor cursor = cr.query(source, TREE_PROJECTION, null, null, null)) {
            if (cursor == null) throw new IllegalArgumentException();
            int count = cursor.getCount();
            double step = progressPortion / (double) count;
            cursor.moveToPosition(-1);
            while (cursor.moveToNext()) {
                String rawFile = cursor.getString(cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_DISPLAY_NAME));
                String file = sanitizeFilename(rawFile);
                String type = cursor.getString(cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_MIME_TYPE));
                String id = cursor.getString(cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_DOCUMENT_ID));
                long size = cursor.getLong(cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_SIZE));
                Uri child = DocumentsContract.buildChildDocumentsUriUsingTree(source, id);
                if (type.equals(DocumentsContract.Document.MIME_TYPE_DIR)) {
                    File destDir = new File(dest, file);

                    if(destDir.exists() && dest.getName().equals("instances"))
                        continue;
                    if (!destDir.exists() && !destDir.mkdirs()) {
                        throw new IOException("Failed to create directory: " + destDir);
                    }
                    copyFileTree(activity, child, destDir, step);
                }

                else {
                    final String destFileName;
                    if (file.equals("mojo_instance.json") || file.equals("mj_instance.json")) {
                        destFileName = "hyper_instance.json";
                    } else {
                        destFileName = file;
                    }
                    File destFile = new File(dest, destFileName);


                    if(destFile.length() == size) continue;
                    HyperUtils.write(Objects.requireNonNull(cr.openInputStream(child)), destFile);
                }
                updateProgress(step, file);
            }
        }
    }
}
