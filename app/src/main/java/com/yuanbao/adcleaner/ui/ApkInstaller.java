package com.yuanbao.adcleaner.ui;

import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;

import androidx.core.content.FileProvider;

import java.io.File;

/** 把下载好的 APK 交给系统安装器，全程不离开模块 App */
public final class ApkInstaller {

    private ApkInstaller() {
    }

    public static boolean install(Context ctx, File apk) {
        if (apk == null || !apk.exists() || apk.length() < 100 * 1024) return false;
        try {
            apk.setReadable(true, false);
            Uri uri;
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                uri = FileProvider.getUriForFile(ctx,
                        ctx.getPackageName() + ".fileprovider", apk);
            } else {
                uri = Uri.fromFile(apk);
            }

            Intent i = new Intent(Intent.ACTION_VIEW);
            i.setDataAndType(uri, "application/vnd.android.package-archive");
            i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            // 部分 ROM 需要显式允许来自本应用的安装请求
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                i.putExtra(Intent.EXTRA_NOT_UNKNOWN_SOURCE, true);
            }
            ctx.startActivity(i);
            return true;
        } catch (Exception e) {
            return false;
        }
    }
}
