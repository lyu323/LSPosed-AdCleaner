package com.yuanbao.adcleaner.core;

import android.content.Context;

import java.io.File;

/**
 * 让 Hook 侧（运行在目标 App 进程）能读到模块设置。
 *
 * Android 7+ 已禁止 MODE_WORLD_READABLE，模块自己保存的 shared_prefs
 * 默认是 0600 / 目录 0700，目标 App 进程的 XSharedPreferences 读不到，
 * 表现就是「设置页改了但规则不生效」。
 * 这里由模块自身进程在每次保存后把目录和 xml 直接 chmod 为可读，
 * 不依赖已废弃的 MODE_WORLD_READABLE。
 *
 * 纯 Android 类，不引用任何 Xposed API，UI 侧可安全调用。
 */
public final class PrefsBridge {

    public static final String PREFS_NAME = "adcleaner_settings";

    private PrefsBridge() {
    }

    /** 在保存设置之后调用；重复调用无副作用 */
    public static void publish(Context ctx) {
        try {
            File data = ctx.getFilesDir().getParentFile();
            if (data == null) return;
            File dir = new File(data, "shared_prefs");
            if (!dir.exists()) return;

            // 其它 uid 需要能进入目录并读取 xml
            dir.setReadable(true, false);
            dir.setExecutable(true, false);

            File xml = new File(dir, PREFS_NAME + ".xml");
            if (xml.exists()) {
                xml.setReadable(true, false);
            }
        } catch (Throwable ignored) {
            // 个别 ROM 上 chmod 失败不影响 UI；Hook 侧仍会用默认配置
        }
    }
}
