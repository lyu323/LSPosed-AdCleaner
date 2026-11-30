package com.yuanbao.adcleaner;

import com.yuanbao.adcleaner.core.L;
import com.yuanbao.adcleaner.core.ModPrefs;
import com.yuanbao.adcleaner.core.RuleEngine;

import de.robv.android.xposed.IXposedHookLoadPackage;
import de.robv.android.xposed.callbacks.XC_LoadPackage;

/** xposed_init 指向的入口类 */
public class HookMain implements IXposedHookLoadPackage {

    @Override
    public void handleLoadPackage(final XC_LoadPackage.LoadPackageParam lpparam) {
        if (BuildConfig.MODULE_PACKAGE.equals(lpparam.packageName)) {
            return;
        }
        try {
            ModPrefs prefs = new ModPrefs();
            L.setDebug(prefs.debugLog());

            if (!prefs.masterEnabled()) {
                L.d("总开关已关闭");
                return;
            }
            if (!prefs.inScope(lpparam.packageName)) {
                L.d("不在作用域内: " + lpparam.packageName);
                return;
            }

            L.d("生效 -> " + lpparam.packageName + " / " + lpparam.processName
                    + (prefs.allApps() ? " [全局模式]" : " [指定应用]"));
            new RuleEngine(prefs, lpparam.classLoader).applyAll();
        } catch (Throwable t) {
            L.e("handleLoadPackage 异常: " + lpparam.packageName, t);
        }
    }
}
