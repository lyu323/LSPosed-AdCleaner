package com.yuanbao.adcleaner.core;

import android.content.pm.ApplicationInfo;

import com.yuanbao.adcleaner.BuildConfig;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import de.robv.android.xposed.XSharedPreferences;

/** Hook 侧配置读取（v2.1.0：安全模式 + 分类作用域） */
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
    /** v2.1.0：默认开，杜绝吞调用导致的闪退 */
    public static final String KEY_SAFE = "safe_mode";
    /** v2.1.0：分类作用域，逗号分隔 user/system/game，空=不启用分类过滤 */
    public static final String KEY_CATEGORIES = "scope_categories";

    public static final String CAT_USER = "user";
    public static final String CAT_SYSTEM = "system";
    public static final String CAT_GAME = "game";
    public static final String ALL_APPS_MARK = "__ALL__";

    private static final String[] SYSTEM_SKIP = {
            "android", "com.android.systemui", "com.android.phone",
            "com.android.settings", "org.lsposed.manager", "com.android.server",
            "com.android.inputmethod", "com.google.android.webview"
    };

    private final XSharedPreferences xp;

    public ModPrefs() {
        xp = new XSharedPreferences(BuildConfig.MODULE_PACKAGE, PREFS_NAME);
        try { xp.makeWorldReadable(); } catch (Throwable ignored) { }
        xp.reload();
    }

    public boolean masterEnabled() { return xp.getBoolean(KEY_MASTER, true); }
    public boolean debugLog() { return xp.getBoolean(KEY_DEBUG, false); }
    public boolean globalRules() { return xp.getBoolean(KEY_GLOBAL, true); }
    public boolean allApps() { return xp.getBoolean(KEY_ALL_APPS, true); }
    /** 默认安全，读不到配置时也走安全路径 */
    public boolean safeMode() { return xp.getBoolean(KEY_SAFE, true); }
    public String preset() { return xp.getString(KEY_PRESET, "balanced"); }

    public boolean ruleEnabled(Rule r) { return xp.getBoolean(r.key(), r.defaultOn); }

    public String customBlocks() {
        String v = xp.getString(KEY_CUSTOM, "");
        return v == null ? "" : v;
    }

    public String[] extraWords() {
        String raw = xp.getString(KEY_EXTRA, "");
        if (raw == null || raw.trim().isEmpty()) return new String[0];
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
        String raw = xp.getString(key, "");
        Set<String> out = new HashSet<>();
        if (raw == null) return out;
        for (String s : raw.split("[\\s,;]+")) {
            String p = s.trim();
            if (!p.isEmpty() && !ALL_APPS_MARK.equals(p)) out.add(p);
        }
        return out;
    }

    public Set<String> scope() { return splitSet(KEY_SCOPE); }
    public Set<String> excluded() { return splitSet(KEY_EXCLUDE); }
    public Set<String> categories() { return splitSet(KEY_CATEGORIES); }

    /** 与 AppPicker 一致的分类判定 */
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

    /**
     * v2.1.0：支持按分类放行。
     * 优先级：排除名单 > 系统关键进程 > 分类过滤 > 全部/指定名单
     */
    public boolean inScope(String packageName, ApplicationInfo ai) {
        if (packageName == null) return false;
        if (excluded().contains(packageName)) return false;

        if (allApps()) {
            for (String s : SYSTEM_SKIP) if (s.equals(packageName)) return false;
            Set<String> cats = categories();
            if (!cats.isEmpty() && !cats.contains(categoryOf(ai))) {
                L.d("分类未命中: " + packageName + " / " + categoryOf(ai));
                return false;
            }
            return true;
        }
        return scope().contains(packageName);
    }
}
