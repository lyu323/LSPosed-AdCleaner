package com.yuanbao.adcleaner.core;

import android.content.Intent;
import android.view.View;

import java.util.HashMap;
import java.util.Map;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedHelpers;

/**
 * 规则引擎 v2.1.0：默认「安全模式」。
 *
 * 闪退根因复盘：之前对 addView / startActivity / SDK init 直接 setResult(null)，
 * 会让调用方拿到 null 或 View 树缺节点，部分 App 一进就崩。
 * 现在安全模式下只改参数（GONE / 文本置空），不吞掉任何调用；
 * 需要强拦截时由用户在「激进」预设里显式开启。
 */
public final class RuleEngine {

    private final ModPrefs prefs;
    private final ClassLoader classLoader;
    private final String[] extra;
    private final boolean global;
    private final boolean safe;
    private final Map<Integer, Boolean> idCache = new HashMap<>();
    private final Map<String, String[]> wordsCache = new HashMap<>();

    public RuleEngine(ModPrefs prefs, ClassLoader classLoader) {
        this.prefs = prefs;
        this.classLoader = classLoader;
        this.extra = prefs.extraWords();
        this.global = prefs.globalRules();
        this.safe = prefs.safeMode();
    }

    public void applyAll() {
        for (Rule r : AdRules.all()) {
            if ("BLOCK_SDK".equals(r.action) && !global) continue;
            if (!prefs.ruleEnabled(r)) continue;
            // 安全模式下跳过所有「吞调用」型规则
            if (safe && isBlocking(r.action)) {
                L.d("安全模式跳过高风险规则: " + r.id);
                continue;
            }
            try {
                apply(r);
            } catch (Throwable t) {
                L.e("装载规则失败 " + r.id, t);
            }
        }
        if (!safe) applyCustom();
        L.d("规则装载完成 | 全局库=" + global + " | 安全模式=" + safe
                + " | 内置特征=" + GlobalRules.featureCount());
    }

    /** 会 setResult(null) / 改返回值的规则，安全模式一律不装 */
    private static boolean isBlocking(String action) {
        return "SKIP_ATTACH".equals(action) || "BLOCK_URL".equals(action)
                || "BLOCK_DIALOG".equals(action) || "BLOCK_INTENT".equals(action)
                || "ZERO_COUNT".equals(action) || "BLOCK_SDK".equals(action)
                || "BLOCK_TOAST".equals(action);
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
            case "BLOCK_TOAST": blockToast(r); break;
            default: L.d("未知 action: " + r.action);
        }
    }

    private String[] words(Rule r) {
        String[] cached = wordsCache.get(r.id);
        if (cached != null) return cached;
        String[] base = (global && r.keywords != null) ? r.keywords : new String[0];
        String[] merged = new String[base.length + extra.length];
        for (int i = 0; i < base.length; i++) merged[i] = base[i] == null ? "" : base[i].toLowerCase();
        for (int i = 0; i < extra.length; i++) merged[base.length + i] = extra[i] == null ? "" : extra[i].toLowerCase();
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
            L.d("Hook 跳过 " + className + "#" + method);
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
        for (String w : words) if (w != null && !w.isEmpty() && low.contains(w)) return true;
        return false;
    }

    private static String idName(View v) {
        try { return v.getResources().getResourceEntryName(v.getId()); }
        catch (Throwable ignored) { return ""; }
    }

    /** 只改参数，不动调用链：最安全 */
    private void hideView(final Rule r) {
        hook(r.targetClass, r.targetMethod, r.paramTypes, new XC_MethodHook() {
            @Override protected void beforeHookedMethod(MethodHookParam param) {
                try {
                    View v = (View) param.thisObject;
                    int id = v.getId();
                    if (id == View.NO_ID) return;
                    Boolean cached = idCache.get(id);
                    if (cached == null) { cached = hit(idName(v), words(r)); idCache.put(id, cached); }
                    if (cached) param.args[0] = View.GONE;
                } catch (Throwable ignored) { }
            }
        });
    }

    /**
     * v2.1.0 修复：不再 setResult(null)。
     * 之前让 View 没进父容器，App 后续 getParent()/findViewById 直接 NPE。
     * 现在照常 addView，只是把子 View 先隐藏，View 树完整。
     */
    private void skipAttach(final Rule r) {
        XC_MethodHook cb = new XC_MethodHook() {
            @Override protected void beforeHookedMethod(MethodHookParam param) {
                try {
                    Object first = param.args != null && param.args.length > 0 ? param.args[0] : null;
                    if (!(first instanceof View)) return;
                    View v = (View) first;
                    if (v.getId() == View.NO_ID) return;
                    if (hit(idName(v), words(r))) v.setVisibility(View.GONE);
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

    private void hideFloat(final Rule r) {
        hook(r.targetClass, r.targetMethod, r.paramTypes, new XC_MethodHook() {
            @Override protected void beforeHookedMethod(MethodHookParam param) {
                try {
                    if (hit(param.thisObject.getClass().getName(), words(r))) param.args[0] = View.GONE;
                } catch (Throwable ignored) { }
            }
        });
    }

    private void filterText(final Rule r) {
        hook(r.targetClass, r.targetMethod, r.paramTypes, new XC_MethodHook() {
            @Override protected void beforeHookedMethod(MethodHookParam param) {
                try {
                    Object arg = param.args[0];
                    if (arg != null && hit(arg.toString(), words(r))) param.args[0] = "";
                } catch (Throwable ignored) { }
            }
        });
    }

    /** 只拦 http/https，放过 javascript: / file: / data:，避免 WebView 白屏 */
    private void blockUrl(final Rule r) {
        hook(r.targetClass, r.targetMethod, r.paramTypes, new XC_MethodHook() {
            @Override protected void beforeHookedMethod(MethodHookParam param) {
                try {
                    Object arg = param.args[0];
                    if (arg == null) return;
                    String url = arg.toString();
                    String low = url.toLowerCase();
                    if (!low.startsWith("http://") && !low.startsWith("https://")) return;
                    if (hit(url, words(r))) { param.setResult(null); L.d("拦截 URL: " + url); }
                } catch (Throwable ignored) { }
            }
        });
    }

    private void blockDialog(final Rule r) {
        hook(r.targetClass, r.targetMethod, r.paramTypes, new XC_MethodHook() {
            @Override protected void beforeHookedMethod(MethodHookParam param) {
                try {
                    if (hit(param.thisObject.getClass().getName(), words(r))) param.setResult(null);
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
                            && hit(i.getComponent().getClassName(), words(r))) param.setResult(null);
                } catch (Throwable ignored) { }
            }
        });
    }

    private void zeroCount(final Rule r) {
        hook(r.targetClass, r.targetMethod, r.paramTypes, new XC_MethodHook() {
            @Override protected void afterHookedMethod(MethodHookParam param) {
                try {
                    if (hit(param.thisObject.getClass().getName(), words(r))) param.setResult(0);
                } catch (Throwable ignored) { }
            }
        });
    }

    /**
     * v2.1.0 修复：方法若非 void（如 SDK init 返回管理器实例），
     * 绝不 setResult(null)，否则调用方拿到 null 必崩。
     */
    private void applyGlobalSdk() {
        for (String s : GlobalRules.SDK_HOOKS) {
            String[] p = s.split("#", 3);
            if (p.length < 2) continue;
            final String cls = p[0].trim();
            final String method = p[1].trim();
            if (cls.isEmpty() || method.isEmpty()) continue;
            String[] types = (p.length == 3 && !p[2].trim().isEmpty())
                    ? p[2].trim().split("\\s*,\\s*") : new String[0];
            hook(cls, method, types, new XC_MethodHook() {
                @Override protected void beforeHookedMethod(MethodHookParam param) {
                    try {
                        if (param.method instanceof java.lang.reflect.Method
                                && ((java.lang.reflect.Method) param.method).getReturnType() != void.class) {
                            L.d("跳过非 void SDK 方法: " + cls + "#" + method);
                            return;
                        }
                        param.setResult(null);
                    } catch (Throwable ignored) { }
                }
            });
        }
    }

    private void blockToast(final Rule r) {
        hook(r.targetClass, r.targetMethod, r.paramTypes, new XC_MethodHook() {
            @Override protected void beforeHookedMethod(MethodHookParam param) {
                try {
                    android.widget.Toast t = (android.widget.Toast) param.thisObject;
                    View v = t.getView();
                    if (v == null) return;
                    StringBuilder sb = new StringBuilder();
                    collectText(v, sb);
                    if (hit(sb.toString(), words(r))) param.setResult(null);
                } catch (Throwable ignored) { }
            }
        });
    }

    private static void collectText(View v, StringBuilder sb) {
        if (v instanceof android.widget.TextView) sb.append(((android.widget.TextView) v).getText()).append(' ');
        if (v instanceof android.view.ViewGroup) {
            android.view.ViewGroup g = (android.view.ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) collectText(g.getChildAt(i), sb);
        }
    }

    private void applyCustom() {
        String raw = prefs.customBlocks();
        if (raw.trim().isEmpty()) return;
        for (String line : raw.split("[\\r\\n]+")) {
            final String s = line.trim();
            if (s.isEmpty() || s.startsWith("//")) continue;
            String[] parts = s.split("#", 3);
            if (parts.length < 2) continue;
            final String cls = parts[0].trim();
            final String method = parts[1].trim();
            if (cls.isEmpty() || method.isEmpty()) continue;
            String[] types = (parts.length == 3 && !parts[2].trim().isEmpty())
                    ? parts[2].trim().split("\\s*,\\s*") : new String[0];
            hook(cls, method, types, new XC_MethodHook() {
                @Override protected void beforeHookedMethod(MethodHookParam param) {
                    try {
                        if (param.method instanceof java.lang.reflect.Method
                                && ((java.lang.reflect.Method) param.method).getReturnType() != void.class) return;
                        param.setResult(null);
                    } catch (Throwable ignored) { }
                }
            });
        }
    }
}
