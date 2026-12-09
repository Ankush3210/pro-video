package com.ankush.swipevault.data;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

public class VaultDatabaseHelper extends SQLiteOpenHelper {

    private static final String DB_NAME = "swipevault.db";
    private static final int DB_VERSION = 1;

    public VaultDatabaseHelper(Context context) {
        super(context, DB_NAME, null, DB_VERSION);
    }

    @Override
    public void onCreate(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE pinned_folders (" +
                "folder_path TEXT PRIMARY KEY," +
                "folder_name TEXT," +
                "pin_order INTEGER)");

        db.execSQL("CREATE TABLE video_favorites (" +
                "file_path TEXT PRIMARY KEY," +
                "added_at INTEGER)");

        db.execSQL("CREATE TABLE delete_audit_log (" +
                "id INTEGER PRIMARY KEY AUTOINCREMENT," +
                "file_name TEXT," +
                "old_path TEXT," +
                "deleted_at INTEGER)");
    }

    @Override
    public void onUpgrade(SQLiteDatabase db, int oldVersion, int newVersion) {
        db.execSQL("DROP TABLE IF EXISTS pinned_folders");
        db.execSQL("DROP TABLE IF EXISTS video_favorites");
        db.execSQL("DROP TABLE IF EXISTS delete_audit_log");
        onCreate(db);
    }

    public boolean isFolderPinned(String folderPath) {
        try (Cursor c = getReadableDatabase().query("pinned_folders", new String[]{"folder_path"},
                "folder_path=?", new String[]{folderPath}, null, null, null)) {
            return c.moveToFirst();
        }
    }

    public void togglePinFolder(String folderPath, String folderName) {
        SQLiteDatabase db = getWritableDatabase();
        if (isFolderPinned(folderPath)) {
            db.delete("pinned_folders", "folder_path=?", new String[]{folderPath});
        } else {
            ContentValues cv = new ContentValues();
            cv.put("folder_path", folderPath);
            cv.put("folder_name", folderName);
            cv.put("pin_order", System.currentTimeMillis());
            db.insertWithOnConflict("pinned_folders", null, cv, SQLiteDatabase.CONFLICT_REPLACE);
        }
    }

    public List<FolderItem> getPinnedFolders() {
        List<FolderItem> list = new ArrayList<>();
        try (Cursor c = getReadableDatabase().query("pinned_folders", null, null, null, null, null, "pin_order ASC", "6")) {
            while (c.moveToNext()) {
                list.add(new FolderItem(
                        c.getString(c.getColumnIndexOrThrow("folder_name")),
                        c.getString(c.getColumnIndexOrThrow("folder_path")),
                        0
                ));
            }
        }
        return list;
    }

    public Set<String> getFavoritePaths() {
        Set<String> set = new HashSet<>();
        try (Cursor c = getReadableDatabase().query("video_favorites", new String[]{"file_path"}, null, null, null, null, null)) {
            while (c.moveToNext()) {
                set.add(c.getString(0));
            }
        }
        return set;
    }

    public boolean toggleFavorite(String filePath) {
        SQLiteDatabase db = getWritableDatabase();
        boolean exists;
        try (Cursor c = db.query("video_favorites", new String[]{"file_path"}, "file_path=?", new String[]{filePath}, null, null, null)) {
            exists = c.moveToFirst();
        }
        if (exists) {
            db.delete("video_favorites", "file_path=?", new String[]{filePath});
            return false;
        } else {
            ContentValues cv = new ContentValues();
            cv.put("file_path", filePath);
            cv.put("added_at", System.currentTimeMillis());
            db.insert("video_favorites", null, cv);
            return true;
        }
    }

    public void logDeletion(String fileName, String oldPath) {
        ContentValues cv = new ContentValues();
        cv.put("file_name", fileName);
        cv.put("old_path", oldPath);
        cv.put("deleted_at", System.currentTimeMillis());
        getWritableDatabase().insert("delete_audit_log", null, cv);
    }
}
