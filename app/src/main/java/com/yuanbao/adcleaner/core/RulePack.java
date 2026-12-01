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
import java.util.HashSet;
import java.util.Set;
import java.util.Arrays;
import java.util.List;

/** 在线规则库 v3.2.0：GitHub raw 拉取，与内置基线合并，不发版也能更新 */
public final class RulePack {

    public static final String KEY_VERSION = "rulepack_version";
    public static final String KEY_TIME = "rulepack_time";
    public static final String KEY_AUTO = "rulepack_auto";

    private static final String GLOBAL_DIR = "/data/local/tmp/adcleaner";
    private static final String GLOBAL_FILE = GLOBAL_DIR + "/rules.json";

    /** 这些分组是「类名 / 类名#方法」，大小写敏感，绝不能 toLowerCase。
     *  v3.1.0 把所有分组统一小写，导致 com.bytedance...TTAdSdk#init 变成
     *  ...ttadsdk#init，在线 SDK 拦截 15 条全部找不到类（日志里一屏 ✗失败）。 */
    private static final Set<String> CASE_SENSITIVE =
            new HashSet<>(Arrays.asList("sdk_hooks", "sdk_classes", "protect_words"));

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
            if (conn.getResponseCode() != 200) { s.error = "HTTP " + conn.getResponseCode(); return s; }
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

            write(new File(ctx.getFilesDir(), "rules.json"), text);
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
                "text_strong", "text_protect", "window_words", "splash_activities",
                "skip_texts", "skip_ids", "sdk_hooks", "protect_words", "feed_words",
                "container_words", "late_texts"}) {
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

    public static Merged loadForHook() {
        Merged m = new Merged();
        m.version = GlobalRules.BASELINE_VERSION;
        m.sdkClasses = list(GlobalRules.SDK_CLASS_WORDS);
        m.domains = list(GlobalRules.AD_DOMAINS);
        m.idWords = list(GlobalRules.AD_ID_WORDS);
        m.textWords = list(GlobalRules.AD_TEXT_WORDS);
        m.textStrong = list(GlobalRules.TEXT_STRONG_WORDS);
        m.textProtect = list(GlobalRules.TEXT_PROTECT_WORDS);
        m.windowWords = list(GlobalRules.AD_WINDOW_WORDS);
        m.splashActivities = list(GlobalRules.SPLASH_ACTIVITY_WORDS);
        m.skipTexts = list(GlobalRules.SKIP_TEXTS);
        m.skipIds = list(GlobalRules.SKIP_ID_WORDS);
        m.sdkHooks = list(GlobalRules.SDK_HOOKS);
        m.protectWords = list(GlobalRules.PROTECT_WORDS);
        m.feedWords = list(GlobalRules.FEED_WORDS);
        m.containerWords = list(GlobalRules.CONTAINER_WORDS);
        m.lateTexts = list(GlobalRules.LATE_AD_TEXTS);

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
            add(m.textStrong, j, "text_strong");
            add(m.textProtect, j, "text_protect");
            add(m.windowWords, j, "window_words");
            add(m.splashActivities, j, "splash_activities");
            add(m.skipTexts, j, "skip_texts");
            add(m.skipIds, j, "skip_ids");
            add(m.sdkHooks, j, "sdk_hooks");
            add(m.protectWords, j, "protect_words");
            add(m.feedWords, j, "feed_words");
            add(m.containerWords, j, "container_words");
            add(m.lateTexts, j, "late_texts");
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

    private static List<String> list(String[] a) { return new ArrayList<>(Arrays.asList(a)); }

    private static void add(List<String> out, JSONObject j, String key) {
        JSONArray a = j.optJSONArray(key);
        if (a == null) return;
        boolean keepCase = CASE_SENSITIVE.contains(key);
        for (int i = 0; i < a.length(); i++) {
            String raw = a.optString(i, "").trim();
            if (raw.isEmpty()) continue;
            String s = keepCase ? raw : raw.toLowerCase();
            if (!containsIgnoreCase(out, s)) out.add(s);
        }
    }

    /** 去重：内置基线与在线库重复条目（忽略大小写）只保留一条，避免规则被 hook 两遍 */
    private static boolean containsIgnoreCase(List<String> out, String s) {
        for (String o : out) if (o.equalsIgnoreCase(s)) return true;
        return false;
    }

    public static final class Merged {
        public boolean online;
        public String version;
        public List<String> sdkClasses, domains, idWords, textWords, textStrong,
                textProtect, windowWords, splashActivities, skipTexts, skipIds,
                sdkHooks, protectWords, feedWords, containerWords, lateTexts;

        public int total() {
            return sdkClasses.size() + domains.size() + idWords.size() + textWords.size()
                    + textStrong.size() + textProtect.size() + windowWords.size()
                    + splashActivities.size() + skipTexts.size() + skipIds.size()
                    + sdkHooks.size() + protectWords.size() + feedWords.size()
                    + containerWords.size() + lateTexts.size();
        }
    }
}
