package com.yuanbao.adcleaner;

import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;

import com.yuanbao.adcleaner.core.ConfigBridge;
import com.yuanbao.adcleaner.core.HookLog;
import com.yuanbao.adcleaner.core.L;
import com.yuanbao.adcleaner.core.ModPrefs;
import com.yuanbao.adcleaner.core.RuleEngine;

import de.robv.android.xposed.IXposedHookLoadPackage;
import de.robv.android.xposed.callbacks.XC_LoadPackage;

/** xposed_init 指向的入口类（v3.0.0） */
public class HookMain implements IXposedHookLoadPackage {

    @Override
    public void handleLoadPackage(final XC_LoadPackage.LoadPackageParam lp) {
        if (BuildConfig.MODULE_PACKAGE.equals(lp.packageName)) return;
        try {
            ModPrefs prefs = new ModPrefs();
            String label = appLabel(lp);
            HookLog.init(lp.packageName, label, prefs.debugLog());
            L.setDebug(prefs.debugLog());

            if (!prefs.masterEnabled()) {
                HookLog.skip("engine", "start", "模块总开关已关闭");
                return;
            }
            if (!prefs.inScope(lp.packageName, lp.appInfo)) {
                HookLog.skip("engine", "start", "不在作用域内（或被保护名单排除）");
                return;
            }

            // 有 root 时确保全局目录存在，让配置与日志可读可写
            ConfigBridge.createGlobalDir();

            String cat = ModPrefs.categoryOf(lp.appInfo);
            HookLog.log("engine", "start", HookLog.SUCCESS,
                    "模块已注入：" + label,
                    "分类=" + cat + " / 配置通道=" + (prefs.hasLiveConfig() ? "root 全局 JSON" : "XSharedPreferences")
                            + " / process=" + lp.processName);

            RuleEngine engine = new RuleEngine(prefs, lp.classLoader);
            engine.applyAll();
        } catch (Throwable t) {
            // 入口兜底：任何异常都不能让目标 App 崩
            try { HookLog.crash("engine", "handleLoadPackage", t); }
            catch (Throwable ignored) { }
            try { L.e("handleLoadPackage 异常: " + lp.packageName, t); }
            catch (Throwable ignored) { }
        }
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
                android.app.Application app = (android.app.Application) m.invoke(null);
                if (app != null) pm = app.getPackageManager();
            } catch (Throwable ignored) { }
            if (pm != null) {
                CharSequence s = pm.getApplicationLabel(ai);
                if (s != null && s.length() > 0) return s.toString();
            }
            if (ai.loadLabel(null) != null) return ai.loadLabel(null).toString();
        } catch (Throwable ignored) { }
        return lp.packageName;
    }
}
