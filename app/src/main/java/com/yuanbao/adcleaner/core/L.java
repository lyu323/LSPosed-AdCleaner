package com.yuanbao.adcleaner.core;

import de.robv.android.xposed.XposedBridge;

/** 统一日志：调试日志受开关控制，异常始终输出 */
public final class L {

    private static boolean debug = false;

    private L() { }

    public static void setDebug(boolean enabled) { debug = enabled; }

    public static void d(String msg) {
        if (debug) {
            try { XposedBridge.log("[AdCleaner] " + msg); }
            catch (Throwable ignored) { }
        }
    }

    public static void e(String msg, Throwable t) {
        try { XposedBridge.log("[AdCleaner] " + msg + " -> " + t); }
        catch (Throwable ignored) { }
        HookLog.crash("engine", "load", t);
    }
}
