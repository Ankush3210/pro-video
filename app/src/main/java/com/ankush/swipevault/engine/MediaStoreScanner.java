package com.ankush.swipevault.engine;

import android.content.ContentResolver;
import android.content.ContentUris;
import android.database.Cursor;
import android.net.Uri;
import android.provider.MediaStore;

import com.ankush.swipevault.data.FolderItem;
import com.ankush.swipevault.data.VideoItem;
import com.ankush.swipevault.theme.AppConfig;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public class MediaStoreScanner {

    public static class ScanResult {
        public final List<VideoItem> videos;
        public final List<FolderItem> folders;

        public ScanResult(List<VideoItem> videos, List<FolderItem> folders) {
            this.videos = videos;
            this.folders = folders;
        }
    }

    public static ScanResult scanAll(ContentResolver resolver, int sortMode) {
        List<VideoItem> videos = new ArrayList<>(16384);
        Map<String, FolderItem> folderMap = new LinkedHashMap<>();

        String[] projection = {
                MediaStore.Video.Media._ID,
                MediaStore.Video.Media.DISPLAY_NAME,
                MediaStore.Video.Media.DATA,
                MediaStore.Video.Media.BUCKET_DISPLAY_NAME,
                MediaStore.Video.Media.SIZE,
                MediaStore.Video.Media.DURATION
        };

        String orderClause = MediaStore.Video.Media.DATE_ADDED + " DESC";
        if (sortMode == AppConfig.SORT_OLDEST) {
            orderClause = MediaStore.Video.Media.DATE_ADDED + " ASC";
        } else if (sortMode == AppConfig.SORT_LARGEST) {
            orderClause = MediaStore.Video.Media.SIZE + " DESC";
        } else if (sortMode == AppConfig.SORT_LONGEST) {
            orderClause = MediaStore.Video.Media.DURATION + " DESC";
        }

        try (Cursor cursor = resolver.query(
                MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
                projection,
                null,
                null,
                orderClause
        )) {
            if (cursor != null) {
                int idCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media._ID);
                int nameCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.DISPLAY_NAME);
                int dataCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.DATA);
                int bucketCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.BUCKET_DISPLAY_NAME);
                int sizeCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.SIZE);
                int durCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.DURATION);

                while (cursor.moveToNext()) {
                    long id = cursor.getLong(idCol);
                    String path = cursor.getString(dataCol);
                    if (path == null) continue;

                    int lastSlash = path.lastIndexOf('/');
                    String folderPath = lastSlash > 0 ? path.substring(0, lastSlash) : "/storage/emulated/0";
                    String folderName = cursor.getString(bucketCol);
                    if (folderName == null || folderName.isEmpty()) {
                        int prevSlash = folderPath.lastIndexOf('/');
                        folderName = prevSlash >= 0 ? folderPath.substring(prevSlash + 1) : "Internal";
                    }

                    String name = cursor.getString(nameCol);
                    long size = cursor.getLong(sizeCol);
                    long dur = cursor.getLong(durCol);
                    Uri uri = ContentUris.withAppendedId(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, id);

                    videos.add(new VideoItem(id, uri, name != null ? name : "Video", path, folderName, folderPath, size, dur));

                    FolderItem f = folderMap.get(folderPath);
                    if (f == null) {
                        folderMap.put(folderPath, new FolderItem(folderName, folderPath, 1));
                    } else {
                        f.count++;
                    }
                }
            }
        }

        if (sortMode == AppConfig.SORT_SHUFFLE) {
            Collections.shuffle(videos);
        }

        List<FolderItem> folders = new ArrayList<>(folderMap.values());
        Collections.sort(folders, Comparator.comparingInt((FolderItem f) -> f.count).reversed());

        return new ScanResult(videos, folders);
    }
}
