package com.yuanbao.adcleaner.core;

import com.yuanbao.adcleaner.BuildConfig;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import de.robv.android.xposed.XSharedPreferences;

/**
 * 读取模块设置页写入的 SharedPreferences（Hook 侧专用）。
 * 配置的可读性由 core.PrefsBridge 在 UI 侧保存后保证。
 */
public final class ModPrefs {

    public static final String PREFS_NAME = PrefsBridge.PREFS_NAME;
    public static final String KEY_MASTER = "master_enabled";
    public static final String KEY_DEBUG = "debug_log";
    public static final String KEY_SCOPE = "scope_packages";
    public static final String KEY_CUSTOM = "custom_blocks";
    public static final String KEY_EXTRA = "extra_words";
    public static final String KEY_ALL_APPS = "all_apps";
    public static final String KEY_GLOBAL = "global_rules";
    /** v2.0.0：全局模式下的排除名单 */
    public static final String KEY_EXCLUDE = "exclude_packages";
    public static final String KEY_PRESET = "preset_mode";

    public static final String ALL_APPS_MARK = "__ALL__";

    private static final String[] SYSTEM_SKIP = {
            "android", "com.android.systemui", "com.android.phone",
            "com.android.settings", "org.lsposed.manager", "com.android.server"
    };

    private final XSharedPreferences xp;

    public ModPrefs() {
        xp = new XSharedPreferences(BuildConfig.MODULE_PACKAGE, PREFS_NAME);
        try {
            xp.makeWorldReadable();
        } catch (Throwable ignored) {
        }
        xp.reload();
    }

    public boolean masterEnabled() { return xp.getBoolean(KEY_MASTER, true); }
    public boolean debugLog() { return xp.getBoolean(KEY_DEBUG, false); }
    public boolean globalRules() { return xp.getBoolean(KEY_GLOBAL, true); }
    public boolean allApps() { return xp.getBoolean(KEY_ALL_APPS, true); }
    public String preset() { return xp.getString(KEY_PRESET, "balanced"); }

    public boolean ruleEnabled(Rule r) {
        return xp.getBoolean(r.key(), r.defaultOn);
    }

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

    public boolean inScope(String packageName) {
        if (packageName == null) return false;
        // 排除名单优先级最高，任何模式都生效
        if (excluded().contains(packageName)) {
            L.d("已排除: " + packageName);
            return false;
        }
        if (allApps()) {
            for (String s : SYSTEM_SKIP) {
                if (s.equals(packageName)) return false;
            }
            return true;
        }
        return scope().contains(packageName);
    }
}
