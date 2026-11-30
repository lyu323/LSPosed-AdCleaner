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

    /**
     * 设置页「命中词扩展」里用户追加的词，会合并进所有规则的命中判断。
     * 支持换行 / 逗号 / 分号分隔，// 开头整行是注释。
     */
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
