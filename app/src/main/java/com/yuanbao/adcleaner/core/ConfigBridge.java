package com.yuanbao.adcleaner.core;

import android.content.ContentValues;
import android.content.Context;
import android.net.Uri;

import com.yuanbao.adcleaner.BuildConfig;

import org.json.JSONObject;

import java.io.File;
import java.io.FileOutputStream;
import java.util.Map;
import java.nio.charset.StandardCharsets;

/**
 * v3.0.0 核心修复：配置跨进程可靠性。
 *
 * 之前 Hook 侧只用 XSharedPreferences 读模块 App 的 shared_prefs。
 * Android 11+ / SELinux 下目标 App 进程几乎必然读不到（目录 0700），
 * 表现就是「设置页改了完全没效果」——Hook 一直在跑默认值。
 *
 * 现在三通道：
 *   A) root 全局文件 /data/local/tmp/adcleaner/config.json（chmod 666，所有进程可读）
 *   B) ContentProvider（无 root 时，App 侧 insert，Hook 侧通过全局文件仍优先）
 *   C) XSharedPreferences（最后兜底）
 */
public final class ConfigBridge {

    public static final String GLOBAL_DIR = "/data/local/tmp/adcleaner";
    public static final String GLOBAL_CONFIG = GLOBAL_DIR + "/config.json";
    public static final String LOG_URI = "content://" + BuildConfig.MODULE_PACKAGE + ".logs/log";

    private ConfigBridge() { }

    /** App 侧：把当前 SharedPreferences 全量导出为 JSON，并推到 root 全局目录 */
    public static void publish(Context ctx) {
        PrefsBridge.publish(ctx);
        try {
            android.content.SharedPreferences sp =
                    ctx.getSharedPreferences(ModPrefs.PREFS_NAME, Context.MODE_PRIVATE);
            JSONObject j = new JSONObject();
            java.util.Map<String, ?> all = sp.getAll();
            for (java.util.Map.Entry<String, ?> e : all.entrySet()) {
                Object v = e.getValue();
                if (v == null) continue;
                j.put(e.getKey(), v);
            }
            j.put("_version", BuildConfig.APP_VERSION);
            j.put("_time", System.currentTimeMillis());
            String text = j.toString();

            // 私有副本（供 UI 与 Provider 使用）
            File local = new File(ctx.getFilesDir(), "config.json");
            writeQuiet(local, text);

            // root 全局副本：这是「没效果」的关键修复
            writeGlobalQuiet(text, GLOBAL_CONFIG);
        } catch (Throwable ignored) { }
    }

    /** Hook 侧：读全局 JSON；读不到返回 null，调用方退 XSharedPreferences */
    public static JSONObject readForHook() {
        String text = readQuiet(new File(GLOBAL_CONFIG));
        if (text == null) {
            text = readQuiet(new File("/data/data/" + BuildConfig.MODULE_PACKAGE + "/files/config.json"));
        }
        if (text == null) return null;
        try { return new JSONObject(text); }
        catch (Throwable e) { return null; }
    }

    public static void createGlobalDir() {
        try {
            Process p = Runtime.getRuntime().exec(new String[]{"su", "-c",
                    "mkdir -p " + GLOBAL_DIR + " && chmod 777 " + GLOBAL_DIR});
            try { p.waitFor(); } catch (InterruptedException ignored) { }
            p.destroy();
        } catch (Throwable ignored) { }
    }

    /** Hook 侧日志回传（无 root 时的兜底），失败静默 */
    public static void insertLog(Context ctx, ContentValues cv) {
        try {
            if (ctx == null) return;
            ctx.getContentResolver().insert(Uri.parse(LOG_URI), cv);
        } catch (Throwable ignored) { }
    }

    private static void writeGlobalQuiet(String text, String path) {
        try {
            Process p = Runtime.getRuntime().exec(new String[]{"su", "-c",
                    "mkdir -p " + GLOBAL_DIR + " && chmod 777 " + GLOBAL_DIR
                            + " && cat > " + path + " && chmod 666 " + path});
            p.getOutputStream().write(text.getBytes(StandardCharsets.UTF_8));
            p.getOutputStream().close();
            try { p.waitFor(); } catch (InterruptedException ignored) { }
            p.destroy();
        } catch (Throwable ignored) { }
    }

    private static void writeQuiet(File f, String text) {
        try {
            FileOutputStream fos = new FileOutputStream(f);
            fos.write(text.getBytes(StandardCharsets.UTF_8));
            fos.close();
            f.setReadable(true, false);
        } catch (Throwable ignored) { }
    }

    private static String readQuiet(File f) {
        try {
            if (!f.exists() || !f.canRead()) return null;
            byte[] b = new byte[(int) f.length()];
            java.io.FileInputStream in = new java.io.FileInputStream(f);
            int off = 0, n;
            while (off < b.length && (n = in.read(b, off, b.length - off)) > 0) off += n;
            in.close();
            return new String(b, StandardCharsets.UTF_8);
        } catch (Throwable e) { return null; }
    }
}
