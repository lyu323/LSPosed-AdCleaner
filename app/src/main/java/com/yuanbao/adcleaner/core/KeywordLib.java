package com.yuanbao.adcleaner.core;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * v2.2.0：识别库不再写死在 APK 里。
 * 内置特征 + 设置页「更新识别库」下载的 keywords.json（存在 SharedPreferences，
 * 由 PrefsBridge.publish 保证跨进程可读）→ 以后不用发新版就能加新广告平台。
 */
public final class KeywordLib {

    public int version;
    public String updated;
    private final Map<String, String[]> groups = new HashMap<>();

    private KeywordLib(int version, String updated) {
        this.version = version;
        this.updated = updated;
    }

    public static KeywordLib fromPrefs(ModPrefs prefs) {
        int v = GlobalRules.BUILTIN_VERSION;
        String up = GlobalRules.BUILTIN_DATE;
        KeywordLib lib = new KeywordLib(v, up);
        lib.put("ids", GlobalRules.AD_ID_WORDS);
        lib.put("texts", GlobalRules.AD_TEXT_WORDS);
        lib.put("domains", GlobalRules.AD_DOMAINS);
        lib.put("windows", GlobalRules.AD_WINDOW_WORDS);
        lib.put("sdk", GlobalRules.SDK_CLASS_WORDS);
        lib.put("feed", GlobalRules.FEED_WORDS);
        lib.put("splash", GlobalRules.SPLASH_WORDS);
        lib.put("notify", GlobalRules.NOTIFY_WORDS);

        String raw = prefs.libJson();
        if (raw != null && !raw.isEmpty()) {
            try {
                JSONObject j = new JSONObject(raw);
                v = j.optInt("version", v);
                up = j.optString("updated", up);
                lib.version = v;
                lib.updated = up;
                for (String k : new String[]{"ids", "texts", "domains", "windows",
                        "sdk", "feed", "splash", "notify", "hooks", "css"}) {
                    JSONArray a = j.optJSONArray(k);
                    if (a == null) continue;
                    List<String> merged = new ArrayList<>();
                    String[] old = lib.groups.get(k);
                    if (old != null) for (String s : old) merged.add(s);
                    for (int i = 0; i < a.length(); i++) {
                        String s = a.optString(i, "").trim();
                        if (!s.isEmpty() && !merged.contains(s)) merged.add(s);
                    }
                    lib.groups.put(k, merged.toArray(new String[0]));
                }
            } catch (Throwable ignored) { }
        }
        return lib;
    }

    private void put(String k, String[] v) { groups.put(k, v == null ? new String[0] : v); }

    public String[] words(String group) {
        String[] a = groups.get(group);
        return a == null ? new String[0] : a;
    }

    /** 按规则的关键词组名取词；在线库同名字段会自动并入 */
    public String[] words(Rule r) {
        String key = r.wordsGroup == null ? "" : r.wordsGroup;
        String[] base = r.keywords == null ? new String[0] : r.keywords;
        String[] extra = words(key);
        String[] out = new String[base.length + extra.length];
        for (int i = 0; i < base.length; i++) out[i] = base[i] == null ? "" : base[i].toLowerCase();
        for (int i = 0; i < extra.length; i++) out[base.length + i] =
                extra[i] == null ? "" : extra[i].toLowerCase();
        // 自定义命中词扩展对所有规则生效
        return out;
    }

    public String[] sdkHooks() {
        String[] h = words("hooks");
        return h.length > 0 ? h : GlobalRules.SDK_HOOKS;
    }

    public String cssBlock() {
        String[] c = words("css");
        if (c.length == 0) return GlobalRules.DEFAULT_CSS;
        StringBuilder sb = new StringBuilder();
        for (String s : c) sb.append(s).append(' ');
        return sb.toString().replace("'", "\\'");
    }

    public int total() {
        int n = 0;
        for (String[] a : groups.values()) n += a.length;
        return n;
    }
}
