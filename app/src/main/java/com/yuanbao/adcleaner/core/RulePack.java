package com.yuanbao.adcleaner.core;

import android.content.Context;
import android.content.SharedPreferences;

import com.yuanbao.adcleaner.BuildConfig;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * 在线规则库：不依赖发版即可更新识别特征。
 *
 * App 侧 download() 从 GitHub raw 拉 rules.json，写入：
 *   1) 应用私有 files/rules.json（UI 读取）
 *   2) /data/local/tmp/adcleaner/rules.json（root 环境，Hook 侧全局可读）
 * Hook 侧 loadForHook() 优先读全局文件，合并内置基线；读不到就用内置快照。
 */
public final class RulePack {

    public static final String KEY_VERSION = "rulepack_version";
    public static final String KEY_TIME = "rulepack_time";
    public static final String KEY_AUTO = "rulepack_auto";

    private static final String GLOBAL_DIR = "/data/local/tmp/adcleaner";
    private static final String GLOBAL_FILE = GLOBAL_DIR + "/rules.json";

    public static final class Status {
        public boolean ok;
        public String version;
        public String date;
        public int total;
        public String error;
    }

    private RulePack() { }

    public static String currentVersion(Context ctx) {
        return ctx.getSharedPreferences(ModPrefs.PREFS_NAME, Context.MODE_PRIVATE)
                .getString(KEY_VERSION, GlobalRules.BASELINE_VERSION);
    }

    public static String currentTime(Context ctx) {
        return ctx.getSharedPreferences(ModPrefs.PREFS_NAME, Context.MODE_PRIVATE)
                .getString(KEY_TIME, "内置快照");
    }

    /** App 侧：联网更新。必须在子线程调用 */
    public static Status download(Context ctx) {
        Status s = new Status();
        HttpURLConnection conn = null;
        try {
            URL u = new URL(BuildConfig.RULEPACK_URL + "?t=" + System.currentTimeMillis());
            conn = (HttpURLConnection) u.openConnection();
            conn.setConnectTimeout(12000);
            conn.setReadTimeout(15000);
            conn.setRequestMethod("GET");
            conn.setRequestProperty("User-Agent", "AdCleaner-Android");
            conn.setInstanceFollowRedirects(true);
            conn.connect();
            if (conn.getResponseCode() != 200) {
                s.error = "HTTP " + conn.getResponseCode();
                return s;
            }
            InputStream in = conn.getInputStream();
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[4096];
            int n;
            while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
            in.close();

            String text = new String(out.toByteArray(), StandardCharsets.UTF_8);
            JSONObject j = new JSONObject(text);
            s.version = j.optString("version", "unknown");
            s.date = j.optString("date", "");
            s.total = countAll(j);
            if (s.total < 10) { s.error = "规则库内容异常"; return s; }

            // 私有副本
            File local = new File(ctx.getFilesDir(), "rules.json");
            write(local, text);

            // root 全局副本：供所有 App 进程的 Hook 直接读，绕开 XSharedPreferences 失效问题
            writeGlobal(text);

            SharedPreferences.Editor e = ctx.getSharedPreferences(ModPrefs.PREFS_NAME, Context.MODE_PRIVATE).edit();
            e.putString(KEY_VERSION, s.version);
            e.putString(KEY_TIME, s.date);
            e.apply();
            PrefsBridge.publish(ctx);
            s.ok = true;
        } catch (Exception e) {
            s.error = e.getClass().getSimpleName();
        } finally {
            if (conn != null) conn.disconnect();
        }
        return s;
    }

    private static int countAll(JSONObject j) {
        int n = 0;
        for (String k : new String[]{"sdk_classes", "domains", "id_words", "text_words",
                "window_words", "splash_activities", "skip_texts", "sdk_hooks", "protect_words"}) {
            JSONArray a = j.optJSONArray(k);
            if (a != null) n += a.length();
        }
        return n;
    }

    private static void write(File f, String text) {
        try {
            FileOutputStream fos = new FileOutputStream(f);
            fos.write(text.getBytes(StandardCharsets.UTF_8));
            fos.close();
            f.setReadable(true, false);
        } catch (Throwable ignored) { }
    }

    /** root 环境下把规则库写到全局可读目录；无 root 时静默失败，Hook 侧会走内置基线 */
    public static void writeGlobal(String text) {
        try {
            Process p = Runtime.getRuntime().exec(new String[]{"su", "-c",
                    "mkdir -p " + GLOBAL_DIR + " && chmod 777 " + GLOBAL_DIR
                            + " && cat > " + GLOBAL_FILE
                            + " && chmod 666 " + GLOBAL_FILE});
            p.getOutputStream().write(text.getBytes(StandardCharsets.UTF_8));
            p.getOutputStream().close();
            try { p.waitFor(); } catch (InterruptedException ignored) { }
            p.destroy();
        } catch (Throwable ignored) { }
    }

    /** Hook 侧：合并内置基线 + 在线库（只读，绝不联网） */
    public static Merged loadForHook() {
        Merged m = new Merged();
        m.version = GlobalRules.BASELINE_VERSION;
        m.sdkClasses = list(GlobalRules.SDK_CLASS_WORDS);
        m.domains = list(GlobalRules.AD_DOMAINS);
        m.idWords = list(GlobalRules.AD_ID_WORDS);
        m.textWords = list(GlobalRules.AD_TEXT_WORDS);
        m.windowWords = list(GlobalRules.AD_WINDOW_WORDS);
        m.splashActivities = list(GlobalRules.SPLASH_ACTIVITY_WORDS);
        m.skipTexts = list(GlobalRules.SKIP_TEXTS);
        m.sdkHooks = list(GlobalRules.SDK_HOOKS);
        m.protectWords = list(GlobalRules.PROTECT_WORDS);
        m.feedWords = list(GlobalRules.FEED_WORDS);

        String text = null;
        File g = new File(GLOBAL_FILE);
        if (g.exists() && g.canRead()) text = read(g);
        if (text == null) {
            File app = new File("/data/data/" + BuildConfig.MODULE_PACKAGE + "/files/rules.json");
            if (app.exists() && app.canRead()) text = read(app);
        }
        if (text == null) return m;

        try {
            JSONObject j = new JSONObject(text);
            m.version = j.optString("version", m.version);
            add(m.sdkClasses, j, "sdk_classes");
            add(m.domains, j, "domains");
            add(m.idWords, j, "id_words");
            add(m.textWords, j, "text_words");
            add(m.windowWords, j, "window_words");
            add(m.splashActivities, j, "splash_activities");
            add(m.skipTexts, j, "skip_texts");
            add(m.sdkHooks, j, "sdk_hooks");
            add(m.protectWords, j, "protect_words");
            add(m.feedWords, j, "feed_words");
            m.online = true;
        } catch (Throwable ignored) { }
        return m;
    }

    private static String read(File f) {
        try {
            byte[] b = new byte[(int) f.length()];
            InputStream in = new java.io.FileInputStream(f);
            int off = 0, n;
            while (off < b.length && (n = in.read(b, off, b.length - off)) > 0) off += n;
            in.close();
            return new String(b, StandardCharsets.UTF_8);
        } catch (Throwable e) { return null; }
    }

    private static List<String> list(String[] a) {
        return new ArrayList<>(Arrays.asList(a));
    }

    private static void add(List<String> out, JSONObject j, String key) {
        JSONArray a = j.optJSONArray(key);
        if (a == null) return;
        for (int i = 0; i < a.length(); i++) {
            String s = a.optString(i, "").trim().toLowerCase();
            if (!s.isEmpty() && !out.contains(s)) out.add(s);
        }
    }

    public static final class Merged {
        public boolean online;
        public String version;
        public List<String> sdkClasses, domains, idWords, textWords, windowWords,
                splashActivities, skipTexts, sdkHooks, protectWords, feedWords;

        public int total() {
            return sdkClasses.size() + domains.size() + idWords.size() + textWords.size()
                    + windowWords.size() + splashActivities.size() + skipTexts.size()
                    + sdkHooks.size() + protectWords.size() + feedWords.size();
        }
    }
}
