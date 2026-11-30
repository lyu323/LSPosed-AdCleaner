package com.yuanbao.adcleaner.core;

import android.content.Intent;
import android.view.View;

import java.util.HashMap;
import java.util.Map;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedHelpers;

/**
 * 规则引擎：把 AdRules 里的数据翻译成 Hook。
 * 支持自定义拦截，新增目标大多不用改这里。
 */
public final class RuleEngine {

    private final ModPrefs prefs;
    private final ClassLoader classLoader;
    /** 资源 id -> 是否广告位，避免每次 setVisibility 都查资源表 */
    private final Map<Integer, Boolean> idCache = new HashMap<>();

    public RuleEngine(ModPrefs prefs, ClassLoader classLoader) {
        this.prefs = prefs;
        this.classLoader = classLoader;
    }

    public void applyAll() {
        for (Rule r : AdRules.all()) {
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
    }

    private void apply(Rule r) {
        switch (r.action) {
            case "HIDE_VIEW":
                hideView(r);
                break;
            case "FILTER_TEXT":
                filterText(r);
                break;
            case "BLOCK_URL":
                blockUrl(r);
                break;
            case "BLOCK_DIALOG":
                blockDialog(r);
                break;
            case "BLOCK_INTENT":
                blockIntent(r);
                break;
            case "ZERO_COUNT":
                zeroCount(r);
                break;
            default:
                L.d("未知 action: " + r.action);
        }
    }

    /** 统一的 Hook 注册，目标类不存在时只记日志，不影响其它规则 */
    private void hook(String className, String method, String[] paramTypes, XC_MethodHook callback) {
        Object[] args = new Object[paramTypes.length + 1];
        for (int i = 0; i < paramTypes.length; i++) {
            args[i] = toType(paramTypes[i]);
        }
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
        return s; // 交给 XposedHelpers 按类名解析
    }

    private static boolean hit(String text, String[] words) {
        if (text == null || words == null) return false;
        String low = text.toLowerCase();
        for (String w : words) {
            if (w != null && !w.isEmpty() && low.contains(w.toLowerCase())) {
                return true;
            }
        }
        return false;
    }

    /** 广告位 View 强制 GONE */
    private void hideView(final Rule r) {
        hook(r.targetClass, r.targetMethod, r.paramTypes, new XC_MethodHook() {
            @Override
            protected void beforeHookedMethod(MethodHookParam param) {
                try {
                    View v = (View) param.thisObject;
                    int id = v.getId();
                    if (id == View.NO_ID) return;

                    Boolean cached = idCache.get(id);
                    if (cached == null) {
                        String name = "";
                        try {
                            name = v.getResources().getResourceEntryName(id);
                        } catch (Throwable ignored) {
                        }
                        cached = hit(name, r.keywords);
                        idCache.put(id, cached);
                    }
                    if (cached) {
                        param.args[0] = View.GONE;
                        L.d("隐藏广告位 id=" + id);
                    }
                } catch (Throwable ignored) {
                }
            }
        });
    }

    /** 广告文案置空 */
    private void filterText(final Rule r) {
        hook(r.targetClass, r.targetMethod, r.paramTypes, new XC_MethodHook() {
            @Override
            protected void beforeHookedMethod(MethodHookParam param) {
                try {
                    Object arg = param.args[0];
                    if (arg != null && hit(arg.toString(), r.keywords)) {
                        param.args[0] = "";
                        L.d("清理文案: " + arg);
                    }
                } catch (Throwable ignored) {
                }
            }
        });
    }

    /** 广告域名不加载 */
    private void blockUrl(final Rule r) {
        hook(r.targetClass, r.targetMethod, r.paramTypes, new XC_MethodHook() {
            @Override
            protected void beforeHookedMethod(MethodHookParam param) {
                try {
                    Object arg = param.args[0];
                    if (arg != null && hit(arg.toString(), r.keywords)) {
                        param.setResult(null);
                        L.d("拦截 URL: " + arg);
                    }
                } catch (Throwable ignored) {
                }
            }
        });
    }

    /** 广告类名的 Dialog 不弹出 */
    private void blockDialog(final Rule r) {
        hook(r.targetClass, r.targetMethod, r.paramTypes, new XC_MethodHook() {
            @Override
            protected void beforeHookedMethod(MethodHookParam param) {
                try {
                    String cls = param.thisObject.getClass().getName();
                    if (hit(cls, r.keywords)) {
                        param.setResult(null);
                        L.d("拦截弹窗: " + cls);
                    }
                } catch (Throwable ignored) {
                }
            }
        });
    }

    /** 跳转到广告 Activity 的 Intent 拦掉 */
    private void blockIntent(final Rule r) {
        hook(r.targetClass, r.targetMethod, r.paramTypes, new XC_MethodHook() {
            @Override
            protected void beforeHookedMethod(MethodHookParam param) {
                try {
                    Intent i = (Intent) param.args[0];
                    if (i != null && i.getComponent() != null
                            && hit(i.getComponent().getClassName(), r.keywords)) {
                        param.setResult(null);
                        L.d("拦截跳转: " + i.getComponent().getClassName());
                    }
                } catch (Throwable ignored) {
                }
            }
        });
    }

    /** 推荐流 adapter 返回 0 条 */
    private void zeroCount(final Rule r) {
        hook(r.targetClass, r.targetMethod, r.paramTypes, new XC_MethodHook() {
            @Override
            protected void afterHookedMethod(MethodHookParam param) {
                try {
                    String cls = param.thisObject.getClass().getName();
                    if (hit(cls, r.keywords)) {
                        param.setResult(0);
                        L.d("精简列表: " + cls);
                    }
                } catch (Throwable ignored) {
                }
            }
        });
    }

    /**
     * 自定义拦截，格式（每行一条，// 开头的行是注释）：
     *   完整类名#方法名
     *   完整类名#方法名#参数类型1,参数类型2
     * 例：
     *   com.foo.AdManager#loadAd
     *   com.foo.AdView#showAd#boolean
     */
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
                @Override
                protected void beforeHookedMethod(MethodHookParam param) {
                    param.setResult(null);
                    L.d("自定义拦截 " + cls + "#" + method);
                }
            });
        }
    }
}
