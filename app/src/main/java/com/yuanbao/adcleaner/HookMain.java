package com.yuanbao.adcleaner;

import android.app.Application;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;

import com.yuanbao.adcleaner.core.ConfigBridge;
import com.yuanbao.adcleaner.core.HookLog;
import com.yuanbao.adcleaner.core.L;
import com.yuanbao.adcleaner.core.ModPrefs;
import com.yuanbao.adcleaner.core.RuleEngine;

import de.robv.android.xposed.IXposedHookLoadPackage;
import de.robv.android.xposed.callbacks.XC_LoadPackage;

/** xposed_init 指向的入口类（v3.1.0） */
public class HookMain implements IXposedHookLoadPackage {

    private static volatile boolean crashGuardInstalled = false;

    @Override
    public void handleLoadPackage(final XC_LoadPackage.LoadPackageParam lp) {
        if (BuildConfig.MODULE_PACKAGE.equals(lp.packageName)) return;
        try {
            ModPrefs prefs = new ModPrefs();
            String label = appLabel(lp);
            HookLog.init(lp.packageName, label, lp.processName, prefs.debugLog());
            L.setDebug(prefs.debugLog());

            // ★ 主动安装默认崩溃处理器：之前只 hook setDefaultUncaughtExceptionHandler，
            //   App 若从不主动设置（用系统默认 UEH），闪退就永远没日志。
            installDefaultCrashGuard(lp.packageName, label);
            // 进程心跳：native 崩溃 / 被系统杀也能在下次启动补一条疑似异常退出
            HookLog.checkLastExit();

            if (!prefs.masterEnabled()) {
                HookLog.skip("engine", "start", "模块总开关已关闭");
                return;
            }
            boolean inScope = prefs.inScope(lp.packageName, lp.appInfo);
            String cat = ModPrefs.categoryOf(lp.appInfo);
            // ★ 作用域诊断：用户能看到「到底注入了哪些包、是不是用户应用、有没有被排除」
            HookLog.log("engine", "start", inScope ? HookLog.SUCCESS : HookLog.SKIP,
                    inScope ? "模块已注入" : "不在作用域内（或被保护名单 / 分类排除）",
                    "注入包=" + lp.packageName
                            + " / 应用名=" + label
                            + " / 进程=" + lp.processName
                            + " / 分类=" + cat
                            + " / 配置通道=" + (prefs.hasLiveConfig() ? "root 全局 JSON" : "XSharedPreferences")
                            + " / 仅前台=" + prefs.foregroundOnly());

            if (!inScope) return;

            ConfigBridge.createGlobalDir();
            RuleEngine engine = new RuleEngine(prefs, lp.classLoader);
            engine.applyAll();
        } catch (Throwable t) {
            try { HookLog.crash("engine", "handleLoadPackage", t); }
            catch (Throwable ignored) { }
            try { L.e("handleLoadPackage 异常: " + lp.packageName, t); }
            catch (Throwable ignored) { }
        }
    }

    /** 主动包装默认 UEH，且不吞原处理器；带防递归标志 */
    private static void installDefaultCrashGuard(final String pkg, final String label) {
        if (crashGuardInstalled) return;
        try {
            final Thread.UncaughtExceptionHandler old =
                    Thread.getDefaultUncaughtExceptionHandler();
            if (old != null && old.getClass().getName().contains("adcleaner")) {
                crashGuardInstalled = true;
                return;
            }
            Thread.setDefaultUncaughtExceptionHandler(new Thread.UncaughtExceptionHandler() {
                @Override
                public void uncaughtException(Thread t, Throwable e) {
                    try { HookLog.crashNow("crash_guard", "uncaughtException", e, t.getName(), pkg); }
                    catch (Throwable ignored) { }
                    if (old != null) old.uncaughtException(t, e);
                }
            });
            crashGuardInstalled = true;
        } catch (Throwable ignored) { }
    }

    private static String appLabel(XC_LoadPackage.LoadPackageParam lp) {
        try {
            ApplicationInfo ai = lp.appInfo;
            if (ai == null) return lp.packageName;
            PackageManager pm = null;
            try {
                java.lang.reflect.Method m = Class.forName("android.app.ActivityThread")
                        .getDeclaredMethod("currentApplication");
                m.setAccessible(true);
                Application app = (Application) m.invoke(null);
                if (app != null) pm = app.getPackageManager();
            } catch (Throwable ignored) { }
            if (pm != null) {
                CharSequence s = pm.getApplicationLabel(ai);
                if (s != null && s.length() > 0) return s.toString();
            }
            CharSequence s2 = ai.loadLabel(null);
            if (s2 != null && s2.length() > 0) return s2.toString();
        } catch (Throwable ignored) { }
        return lp.packageName;
    }
}
