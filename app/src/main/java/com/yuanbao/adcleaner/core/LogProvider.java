package com.yuanbao.adcleaner.core;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.content.UriMatcher;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.net.Uri;

import java.io.File;
import java.io.FileOutputStream;
import java.io.OutputStreamWriter;
import java.nio.charset.StandardCharsets;

/** 无 root 设备上的日志回传通道；有 root 时 Hook 侧直接写 /data/local/tmp，不走这里 */
public final class LogProvider extends ContentProvider {

    private static final int LOG = 1;
    private static final UriMatcher M = new UriMatcher(UriMatcher.NO_MATCH);

    @Override
    public boolean onCreate() {
        M.addURI(authorityOf(), "log", LOG);
        return true;
    }

    private String authorityOf() {
        return getContext() == null ? "" : getContext().getPackageName() + ".logs";
    }

    @Override
    public Uri insert(Uri uri, ContentValues values) {
        if (M.match(uri) != LOG || values == null) return null;
        String line = values.getAsString("line");
        if (line != null) append(line);
        return uri;
    }

    private void append(String line) {
        try {
            File f = new File(getContext().getFilesDir(), "logs.jsonl");
            if (f.exists() && f.length() > 2L * 1024 * 1024) f.delete();
            FileOutputStream fos = new FileOutputStream(f, true);
            OutputStreamWriter w = new OutputStreamWriter(fos, StandardCharsets.UTF_8);
            w.write(line);
            w.flush();
            w.close();
            f.setReadable(true, false);
        } catch (Throwable ignored) { }
    }

    @Override
    public Cursor query(Uri uri, String[] projection, String selection,
                        String[] selectionArgs, String sortOrder) {
        return new MatrixCursor(new String[]{"_id"});
    }

    @Override
    public int update(Uri uri, ContentValues values, String selection, String[] selectionArgs) {
        return 0;
    }

    @Override
    public int delete(Uri uri, String selection, String[] selectionArgs) { return 0; }

    @Override
    public String getType(Uri uri) { return "vnd.android.cursor.item/adcleaner.log"; }
}
