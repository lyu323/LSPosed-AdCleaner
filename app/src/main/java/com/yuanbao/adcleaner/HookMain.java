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

/** xposed_init 指向的入口类（v3.2.0） */
public class HookMain implements IXposedHookLoadPackage {

    private static volatile boolean crashGuardInstalled = false;
    /** 同一进程只装载一次规则；LSPosed 会在宿主进程里再回调 WebView 包名 */
    private static volatile boolean rulesLoaded = false;

    @Override
    public void handleLoadPackage(final XC_LoadPackage.LoadPackageParam lp) {
        if (BuildConfig.MODULE_PACKAGE.equals(lp.packageName)) return;
        try {
            String proc = lp.processName == null ? lp.packageName : lp.processName;
            int colon = proc.indexOf(':');
            String hostPkg = colon > 0 ? proc.substring(0, colon) : proc;

            // ★ v3.2.0 根因修复：WebView / GMS 等 APK 被加载进宿主进程时，
            // LSPosed 会以 lp.packageName=com.google.android.webview 再回调一次，
            // 但 lp.processName 仍是 com.tencent.qqlive。
            // 之前把它当成独立应用：HookLog 身份被覆盖、规则用 WebView 的
            // ClassLoader 二次装载（所有 SDK 类找不到、一屏 ✗失败）、
            // 同一方法被 hook 两遍 → 重复点击/重复隐藏/卡顿/黑屏。
            // 现在只认「宿主自己那次回调」，寄生包一律跳过并留一条诊断。
            if (!lp.packageName.equals(hostPkg)) {
                HookLog.diag("engine", "parasitic_package",
                        "已忽略寄生包回调（避免重复装载规则 / 身份覆盖）",
                        "lpPkg=" + lp.packageName + " / 宿主=" + hostPkg
                                + " / 进程=" + proc + " / pid=" + android.os.Process.myPid());
                return;
            }

            ModPrefs prefs = new ModPrefs();
            String label = appLabel(hostPkg);
            HookLog.init(hostPkg, label, proc, prefs.debugLog());
            L.setDebug(prefs.debugLog());

            installDefaultCrashGuard(hostPkg, label);
            HookLog.checkLastExit();

            if (!prefs.masterEnabled()) {
                HookLog.skip("engine", "start", "模块总开关已关闭");
                return;
            }
            boolean inScope = prefs.inScope(hostPkg, lp.appInfo);
            String cat = ModPrefs.categoryOf(lp.appInfo);
            HookLog.diag("engine", "inject",
                    inScope ? "模块已注入宿主应用" : "不在作用域内（或被保护名单 / 分类排除）",
                    "宿主包=" + hostPkg + " / 应用名=" + label
                            + " / 进程=" + proc + " / 分类=" + cat
                            + " / 配置通道=" + (prefs.hasLiveConfig() ? "root 全局 JSON" : "XSharedPreferences")
                            + " / 仅前台=" + prefs.foregroundOnly()
                            + " / 强拦截安全化=" + prefs.safeStrong());

            if (!inScope) return;
            if (rulesLoaded) {
                HookLog.diag("engine", "duplicate", "同进程重复回调已跳过，规则只装载一次", "宿主=" + hostPkg);
                return;
            }
            rulesLoaded = true;

            ConfigBridge.createGlobalDir();
            RuleEngine engine = new RuleEngine(prefs, lp.classLoader, hostPkg, proc);
            engine.applyAll();
        } catch (Throwable t) {
            try { HookLog.crash("engine", "handleLoadPackage", t); }
            catch (Throwable ignored) { }
            try { L.e("handleLoadPackage 异常: " + lp.packageName, t); }
            catch (Throwable ignored) { }
        }
    }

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

    private static String appLabel(String pkg) {
        try {
            PackageManager pm = null;
            try {
                java.lang.reflect.Method m = Class.forName("android.app.ActivityThread")
                        .getDeclaredMethod("currentApplication");
                m.setAccessible(true);
                Application app = (Application) m.invoke(null);
                if (app != null) pm = app.getPackageManager();
            } catch (Throwable ignored) { }
            if (pm != null) {
                ApplicationInfo ai = pm.getApplicationInfo(pkg, 0);
                CharSequence s = pm.getApplicationLabel(ai);
                if (s != null && s.length() > 0) return s.toString();
            }
        } catch (Throwable ignored) { }
        return pkg;
    }
}
