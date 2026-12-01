package com.yuanbao.adcleaner.core;

import android.content.pm.ApplicationInfo;

import com.yuanbao.adcleaner.BuildConfig;

import org.json.JSONObject;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import de.robv.android.xposed.XSharedPreferences;

/** Hook 侧配置读取 v3.2.0：全局 JSON 优先，XSharedPreferences 兜底 */
public final class ModPrefs {

    public static final String PREFS_NAME = PrefsBridge.PREFS_NAME;
    public static final String KEY_MASTER = "master_enabled";
    public static final String KEY_DEBUG = "debug_log";
    public static final String KEY_SCOPE = "scope_packages";
    public static final String KEY_CUSTOM = "custom_blocks";
    public static final String KEY_EXTRA = "extra_words";
    public static final String KEY_ALL_APPS = "all_apps";
    public static final String KEY_GLOBAL = "global_rules";
    public static final String KEY_EXCLUDE = "exclude_packages";
    public static final String KEY_PRESET = "preset_mode";
    public static final String KEY_STRONG = "strong_mode";
    public static final String KEY_CATEGORIES = "scope_categories";
    public static final String KEY_RULEPACK_AUTO = RulePack.KEY_AUTO;
    public static final String KEY_FOREGROUND_ONLY = "foreground_only";
    public static final String KEY_HOOK_WEBVIEW = "hook_webview";

    /** v3.2.0：强拦截安全化。开启后强拦截规则只「记录」不「吞调用」，
     *  杜绝 block_sdk_init / startActivity / Dialog.show 被 setResult(null) 后
     *  App 等回调超时 → 黑屏 / 久久进不去。默认强制开启。 */
    public static final String KEY_SAFE_STRONG = "safe_strong";
    /** v3.2.0：开屏延迟巡检。广告异步加载时规则只触发一次，补 4 次扫描。 */
    public static final String KEY_SPLASH_WATCH = "splash_watch";
    /** v3.2.0：命中推广文案时把所在小卡片一起隐藏，而不是只清文字。 */
    public static final String KEY_DEEP_TEXT_HIDE = "deep_text_hide";
    /** v3.2.0：大容器保护，禁止隐藏占满屏的根布局（防黑屏）。默认开。 */
    public static final String KEY_BIG_VIEW_GUARD = "big_view_guard";
    /** v3.2.0：Hook 点找不到时聚合为一条诊断，不再刷屏 ✗失败。 */
    public static final String KEY_QUIET_MISSING = "quiet_missing";

    public static final String CAT_USER = "user";
    public static final String CAT_SYSTEM = "system";
    public static final String CAT_GAME = "game";
    public static final String ALL_APPS_MARK = "__ALL__";

    private final XSharedPreferences xp;
    private final JSONObject cfg;

    public ModPrefs() {
        XSharedPreferences tmp = null;
        try {
            tmp = new XSharedPreferences(BuildConfig.MODULE_PACKAGE, PREFS_NAME);
            try { tmp.makeWorldReadable(); } catch (Throwable ignored) { }
            tmp.reload();
        } catch (Throwable ignored) { }
        xp = tmp;
        cfg = ConfigBridge.readForHook();
    }

    public boolean hasLiveConfig() { return cfg != null; }

    private boolean bool(String key, boolean def) {
        if (cfg != null && cfg.has(key)) {
            try { return cfg.getBoolean(key); } catch (Throwable ignored) { }
        }
        if (xp != null) { try { return xp.getBoolean(key, def); } catch (Throwable ignored) { } }
        return def;
    }

    private String str(String key, String def) {
        if (cfg != null && cfg.has(key)) {
            try { String v = cfg.getString(key); return v == null ? def : v; } catch (Throwable ignored) { }
        }
        if (xp != null) { try { String v = xp.getString(key, def); return v == null ? def : v; } catch (Throwable ignored) { } }
        return def;
    }

    public boolean masterEnabled() { return bool(KEY_MASTER, true); }
    public boolean debugLog() { return bool(KEY_DEBUG, false); }
    public boolean globalRules() { return bool(KEY_GLOBAL, true); }
    public boolean allApps() { return bool(KEY_ALL_APPS, true); }
    public boolean strongMode() { return bool(KEY_STRONG, false); }
    public boolean foregroundOnly() { return bool(KEY_FOREGROUND_ONLY, false); }
    public boolean hookWebview() { return bool(KEY_HOOK_WEBVIEW, false); }
    /** 安全护栏：默认 true，且即使旧配置里没有也强制 true */
    public boolean safeStrong() { return bool(KEY_SAFE_STRONG, true); }
    public boolean splashWatch() { return bool(KEY_SPLASH_WATCH, true); }
    public boolean deepTextHide() { return bool(KEY_DEEP_TEXT_HIDE, true); }
    public boolean bigViewGuard() { return bool(KEY_BIG_VIEW_GUARD, true); }
    public boolean quietMissing() { return bool(KEY_QUIET_MISSING, true); }
    public String preset() { return str(KEY_PRESET, "balanced"); }

    public boolean ruleEnabled(Rule r) { return bool(r.key(), r.defaultOn); }
    public String customBlocks() { return str(KEY_CUSTOM, ""); }

    public String[] extraWords() {
        String raw = str(KEY_EXTRA, "");
        if (raw.trim().isEmpty()) return new String[0];
        List<String> out = new ArrayList<>();
        for (String line : raw.split("[\\r\\n]+")) {
            String s = line.trim();
            if (s.isEmpty() || s.startsWith("//")) continue;
            for (String part : s.split("[\\s,;]+")) {
                String w = part.trim();
                if (!w.isEmpty()) out.add(w);
            }
        }
        return out.toArray(new String[0]);
    }

    private Set<String> splitSet(String key) {
        String raw = str(key, "");
        Set<String> out = new HashSet<>();
        for (String s : raw.split("[\\s,;]+")) {
            String p = s.trim();
            if (!p.isEmpty() && !ALL_APPS_MARK.equals(p)) out.add(p);
        }
        return out;
    }

    public Set<String> scope() { return splitSet(KEY_SCOPE); }
    public Set<String> excluded() { return splitSet(KEY_EXCLUDE); }
    public Set<String> categories() { return splitSet(KEY_CATEGORIES); }

    public static String categoryOf(ApplicationInfo ai) {
        if (ai == null) return CAT_USER;
        boolean system = (ai.flags & ApplicationInfo.FLAG_SYSTEM) != 0;
        boolean game = false;
        try {
            game = (ai.flags & ApplicationInfo.FLAG_IS_GAME) != 0
                    || ai.category == ApplicationInfo.CATEGORY_GAME;
        } catch (Throwable ignored) { }
        if (game) return CAT_GAME;
        return system ? CAT_SYSTEM : CAT_USER;
    }

    public boolean inScope(String packageName, ApplicationInfo ai) {
        if (packageName == null) return false;
        for (String p : GlobalRules.PROTECT_PACKAGES) {
            if (p.equals(packageName)) {
                if (isWebview(packageName) && hookWebview()) continue;
                return false;
            }
        }
        if (excluded().contains(packageName)) return false;
        if (allApps()) {
            Set<String> cats = categories();
            if (!cats.isEmpty() && !cats.contains(categoryOf(ai))) return false;
            return true;
        }
        return scope().contains(packageName);
    }

    private static boolean isWebview(String p) {
        return "com.google.android.webview".equals(p) || "com.android.webview".equals(p);
    }
}
