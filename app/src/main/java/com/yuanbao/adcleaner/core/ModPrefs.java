package com.yuanbao.adcleaner.core;

import com.yuanbao.adcleaner.BuildConfig;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import de.robv.android.xposed.XSharedPreferences;

/**
 * 读取模块设置页写入的 SharedPreferences。
 * 注意：这个类只会被 Xposed 侧使用，UI 侧不要实例化它。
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

    /** 作用域里的「全部应用」标记 */
    public static final String ALL_APPS_MARK = "__ALL__";

    /** 全局模式下仍要跳过的系统关键进程，避免误伤 */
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

    public boolean masterEnabled() {
        return xp.getBoolean(KEY_MASTER, true);
    }

    public boolean debugLog() {
        return xp.getBoolean(KEY_DEBUG, false);
    }

    /** 全局内置广告特征库，默认开 */
    public boolean globalRules() {
        return xp.getBoolean(KEY_GLOBAL, true);
    }

    /** 应用到全部应用，默认开（新手零配置） */
    public boolean allApps() {
        return xp.getBoolean(KEY_ALL_APPS, true);
    }

    public boolean ruleEnabled(Rule r) {
        return xp.getBoolean(r.key(), r.defaultOn);
    }

    public String customBlocks() {
        String v = xp.getString(KEY_CUSTOM, "");
        return v == null ? "" : v;
    }

    /** 设置页追加的命中词，支持换行 / 逗号 / 分号，// 开头整行注释 */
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

    public Set<String> scope() {
        String raw = xp.getString(KEY_SCOPE, "");
        Set<String> out = new HashSet<>();
        if (raw == null) return out;
        for (String s : raw.split("[\\s,;]+")) {
            String p = s.trim();
            if (!p.isEmpty() && !ALL_APPS_MARK.equals(p)) out.add(p);
        }
        return out;
    }

    public boolean inScope(String packageName) {
        if (packageName == null) return false;
        if (allApps()) {
            for (String s : SYSTEM_SKIP) {
                if (s.equals(packageName)) return false;
            }
            return true;
        }
        return scope().contains(packageName);
    }
}
