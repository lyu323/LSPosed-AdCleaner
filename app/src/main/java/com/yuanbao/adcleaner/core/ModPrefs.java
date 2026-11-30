package com.yuanbao.adcleaner.core;

import com.yuanbao.adcleaner.BuildConfig;

import java.util.HashSet;
import java.util.Set;

import de.robv.android.xposed.XSharedPreferences;

/**
 * 读取模块设置页写入的 SharedPreferences。
 * 注意：这个类只会被 Xposed 侧使用，UI 侧不要实例化它。
 */
public final class ModPrefs {

    public static final String PREFS_NAME = "adcleaner_settings";
    public static final String KEY_MASTER = "master_enabled";
    public static final String KEY_DEBUG = "debug_log";
    public static final String KEY_SCOPE = "scope_packages";
    public static final String KEY_CUSTOM = "custom_blocks";

    private final XSharedPreferences xp;

    public ModPrefs() {
        xp = new XSharedPreferences(BuildConfig.MODULE_PACKAGE, PREFS_NAME);
        // 老设备上兼容；Android 7+ 会抛异常，忽略即可（LSPosed 下不需要）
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

    public boolean ruleEnabled(Rule r) {
        return xp.getBoolean(r.key(), r.defaultOn);
    }

    public String customBlocks() {
        String v = xp.getString(KEY_CUSTOM, "");
        return v == null ? "" : v;
    }

    /** 作用域包名集合，支持换行 / 逗号 / 分号分隔 */
    public Set<String> scope() {
        String raw = xp.getString(KEY_SCOPE, AdRules.DEFAULT_SCOPE);
        Set<String> out = new HashSet<>();
        if (raw == null) {
            return out;
        }
        for (String s : raw.split("[\\s,;]+")) {
            String p = s.trim();
            if (!p.isEmpty()) {
                out.add(p);
            }
        }
        return out;
    }

    public boolean inScope(String packageName) {
        return packageName != null && scope().contains(packageName);
    }
}
