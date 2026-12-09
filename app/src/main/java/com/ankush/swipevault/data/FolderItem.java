package com.ankush.swipevault.data;

public class FolderItem {
    public final String name;
    public final String path;
    public int count;

    public FolderItem(String name, String path, int count) {
        this.name = name;
        this.path = path;
        this.count = count;
    }
}
