package com.yuanbao.adcleaner.core;

import android.content.Intent;
import android.view.View;

import java.util.HashMap;
import java.util.Map;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedHelpers;

/**
 * 规则引擎：把 AdRules 的数据翻译成 Hook。
 * v1.0.2：内置全局广告特征库自动生效，用户不用写任何类名 / 域名。
 */
public final class RuleEngine {

    private final ModPrefs prefs;
    private final ClassLoader classLoader;
    private final String[] extra;
    private final boolean global;
    private final Map<Integer, Boolean> idCache = new HashMap<>();
    private final Map<String, String[]> wordsCache = new HashMap<>();

    public RuleEngine(ModPrefs prefs, ClassLoader classLoader) {
        this.prefs = prefs;
        this.classLoader = classLoader;
        this.extra = prefs.extraWords();
        this.global = prefs.globalRules();
    }

    public void applyAll() {
        for (Rule r : AdRules.all()) {
            if ("BLOCK_SDK".equals(r.action) && !global) {
                L.d("全局特征库已关闭，跳过 SDK 拦截");
                continue;
            }
            if (!prefs.ruleEnabled(r)) {
                L.d("规则关闭: " + r.id);
                continue;
            }
            try {
                apply(r);
            } catch (Throwable t) {
                L.e("装载规则失败 " + r.id, t);
            }
        }
        applyCustom();
        L.d("规则装载完成，全局特征库 " + (global ? "开启" : "关闭")
                + "，内置特征 " + GlobalRules.featureCount() + " 条");
    }

    private void apply(Rule r) {
        switch (r.action) {
            case "HIDE_VIEW": hideView(r); break;
            case "SKIP_ATTACH": skipAttach(r); break;
            case "FILTER_TEXT": filterText(r); break;
            case "BLOCK_URL": blockUrl(r); break;
            case "BLOCK_DIALOG": blockDialog(r); break;
            case "BLOCK_INTENT": blockIntent(r); break;
            case "ZERO_COUNT": zeroCount(r); break;
            case "HIDE_FLOAT": hideFloat(r); break;
            case "BLOCK_SDK": applyGlobalSdk(); break;
            default: L.d("未知 action: " + r.action);
        }
    }

    /** 内置库词 + 用户追加词；关闭全局库时只用用户自己的词 */
    private String[] words(Rule r) {
        String[] cached = wordsCache.get(r.id);
        if (cached != null) return cached;

        String[] base = (global && r.keywords != null) ? r.keywords : new String[0];
        String[] merged = new String[base.length + extra.length];
        for (int i = 0; i < base.length; i++) {
            merged[i] = base[i] == null ? "" : base[i].toLowerCase();
        }
        for (int i = 0; i < extra.length; i++) {
            merged[base.length + i] = extra[i] == null ? "" : extra[i].toLowerCase();
        }
        wordsCache.put(r.id, merged);
        return merged;
    }

    private void hook(String className, String method, String[] paramTypes, XC_MethodHook callback) {
        if (className == null || className.isEmpty() || method == null || method.isEmpty()) return;
        Object[] args = new Object[paramTypes.length + 1];
        for (int i = 0; i < paramTypes.length; i++) args[i] = toType(paramTypes[i]);
        args[paramTypes.length] = callback;
        try {
            XposedHelpers.findAndHookMethod(className, classLoader, method, args);
            L.d("Hook 成功 " + className + "#" + method);
        } catch (Throwable t) {
            L.d("Hook 跳过 " + className + "#" + method + " : " + t.getClass().getSimpleName());
        }
    }

    private static Object toType(String s) {
        if ("int".equals(s)) return int.class;
        if ("long".equals(s)) return long.class;
        if ("boolean".equals(s)) return boolean.class;
        if ("float".equals(s)) return float.class;
        if ("double".equals(s)) return double.class;
        if ("byte[]".equals(s)) return byte[].class;
        return s;
    }

    private static boolean hit(String text, String[] words) {
        if (text == null || words == null || words.length == 0) return false;
        String low = text.toLowerCase();
        for (String w : words) {
            if (w != null && !w.isEmpty() && low.contains(w)) return true;
        }
        return false;
    }

    private static String idName(View v) {
        try {
            return v.getResources().getResourceEntryName(v.getId());
        } catch (Throwable ignored) {
            return "";
        }
    }

    /** 广告位 View 强制 GONE */
    private void hideView(final Rule r) {
        hook(r.targetClass, r.targetMethod, r.paramTypes, new XC_MethodHook() {
            @Override protected void beforeHookedMethod(MethodHookParam param) {
                try {
                    View v = (View) param.thisObject;
                    int id = v.getId();
                    if (id == View.NO_ID) return;
                    Boolean cached = idCache.get(id);
                    if (cached == null) {
                        cached = hit(idName(v), words(r));
                        idCache.put(id, cached);
                    }
                    if (cached) {
                        param.args[0] = View.GONE;
                        L.d("隐藏广告位 id=" + id);
                    }
                } catch (Throwable ignored) { }
            }
        });
    }

    /** 广告 View 在 addView 阶段直接拦下 */
    private void skipAttach(final Rule r) {
        XC_MethodHook cb = new XC_MethodHook() {
            @Override protected void beforeHookedMethod(MethodHookParam param) {
                try {
                    Object first = param.args != null && param.args.length > 0 ? param.args[0] : null;
                    if (!(first instanceof View)) return;
                    View v = (View) first;
                    if (v.getId() == View.NO_ID) return;
                    if (hit(idName(v), words(r))) {
                        param.setResult(null);
                        L.d("阻止广告 View 挂载 id=" + v.getId());
                    }
                } catch (Throwable ignored) { }
            }
        };
        String[][] sigs = {
                {"android.view.View"},
                {"android.view.View", "int"},
                {"android.view.View", "android.view.ViewGroup$LayoutParams"}
        };
        for (String[] s : sigs) hook("android.view.ViewGroup", "addView", s, cb);
    }

    /** 类名含广告 SDK 特征的 View 显示时隐藏（悬浮广告） */
    private void hideFloat(final Rule r) {
        hook(r.targetClass, r.targetMethod, r.paramTypes, new XC_MethodHook() {
            @Override protected void beforeHookedMethod(MethodHookParam param) {
                try {
                    String cls = param.thisObject.getClass().getName();
                    if (hit(cls, words(r))) {
                        param.args[0] = View.GONE;
                        L.d("隐藏悬浮广告 " + cls);
                    }
                } catch (Throwable ignored) { }
            }
        });
    }

    private void filterText(final Rule r) {
        hook(r.targetClass, r.targetMethod, r.paramTypes, new XC_MethodHook() {
            @Override protected void beforeHookedMethod(MethodHookParam param) {
                try {
                    Object arg = param.args[0];
                    if (arg != null && hit(arg.toString(), words(r))) {
                        param.args[0] = "";
                        L.d("清理文案: " + arg);
                    }
                } catch (Throwable ignored) { }
            }
        });
    }

    private void blockUrl(final Rule r) {
        hook(r.targetClass, r.targetMethod, r.paramTypes, new XC_MethodHook() {
            @Override protected void beforeHookedMethod(MethodHookParam param) {
                try {
                    Object arg = param.args[0];
                    if (arg != null && hit(arg.toString(), words(r))) {
                        param.setResult(null);
                        L.d("拦截 URL: " + arg);
                    }
                } catch (Throwable ignored) { }
            }
        });
    }

    private void blockDialog(final Rule r) {
        hook(r.targetClass, r.targetMethod, r.paramTypes, new XC_MethodHook() {
            @Override protected void beforeHookedMethod(MethodHookParam param) {
                try {
                    String cls = param.thisObject.getClass().getName();
                    if (hit(cls, words(r))) {
                        param.setResult(null);
                        L.d("拦截弹窗: " + cls);
                    }
                } catch (Throwable ignored) { }
            }
        });
    }

    private void blockIntent(final Rule r) {
        hook(r.targetClass, r.targetMethod, r.paramTypes, new XC_MethodHook() {
            @Override protected void beforeHookedMethod(MethodHookParam param) {
                try {
                    Intent i = (Intent) param.args[0];
                    if (i != null && i.getComponent() != null
                            && hit(i.getComponent().getClassName(), words(r))) {
                        param.setResult(null);
                        L.d("拦截跳转: " + i.getComponent().getClassName());
                    }
                } catch (Throwable ignored) { }
            }
        });
    }

    private void zeroCount(final Rule r) {
        hook(r.targetClass, r.targetMethod, r.paramTypes, new XC_MethodHook() {
            @Override protected void afterHookedMethod(MethodHookParam param) {
                try {
                    String cls = param.thisObject.getClass().getName();
                    if (hit(cls, words(r))) {
                        param.setResult(0);
                        L.d("精简列表: " + cls);
                    }
                } catch (Throwable ignored) { }
            }
        });
    }

    /** 批量拦截内置广告 SDK 的初始化 / 加载方法 */
    private void applyGlobalSdk() {
        for (String s : GlobalRules.SDK_HOOKS) {
            String[] p = s.split("#", 3);
            if (p.length < 2) continue;
            final String cls = p[0].trim();
            final String method = p[1].trim();
            if (cls.isEmpty() || method.isEmpty()) continue;
            String[] types = new String[0];
            if (p.length == 3 && !p[2].trim().isEmpty()) {
                types = p[2].trim().split("\\s*,\\s*");
            }
            hook(cls, method, types, new XC_MethodHook() {
                @Override protected void beforeHookedMethod(MethodHookParam param) {
                    param.setResult(null);
                    L.d("全局拦截 SDK " + cls + "#" + method);
                }
            });
        }
    }

    /** 用户自定义拦截：类名#方法名[#参数类型] */
    private void applyCustom() {
        String raw = prefs.customBlocks();
        if (raw.trim().isEmpty()) return;
        for (String line : raw.split("[\\r\\n]+")) {
            final String s = line.trim();
            if (s.isEmpty() || s.startsWith("//")) continue;
            String[] parts = s.split("#", 3);
            if (parts.length < 2) {
                L.d("自定义规则格式错误: " + s);
                continue;
            }
            final String cls = parts[0].trim();
            final String method = parts[1].trim();
            if (cls.isEmpty() || method.isEmpty()) continue;
            String[] types = new String[0];
            if (parts.length == 3 && !parts[2].trim().isEmpty()) {
                types = parts[2].trim().split("\\s*,\\s*");
            }
            hook(cls, method, types, new XC_MethodHook() {
                @Override protected void beforeHookedMethod(MethodHookParam param) {
                    param.setResult(null);
                    L.d("自定义拦截 " + cls + "#" + method);
                }
            });
        }
    }
}
