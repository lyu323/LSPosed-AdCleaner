package com.yuanbao.adcleaner.core;

import de.robv.android.xposed.XposedBridge;

/** 统一日志：调试日志受设置页开关控制，异常始终输出方便排查 */
public final class L {

    private static boolean debug = false;

    private L() {
    }

    public static void setDebug(boolean enabled) {
        debug = enabled;
    }

    public static void d(String msg) {
        if (debug) {
            XposedBridge.log("[AdCleaner] " + msg);
        }
    }

    public static void e(String msg, Throwable t) {
        XposedBridge.log("[AdCleaner] " + msg + " -> " + t);
    }
}
