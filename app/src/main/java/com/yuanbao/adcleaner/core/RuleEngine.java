package com.yuanbao.adcleaner.core;

import android.app.Notification;
import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.view.ViewGroup;
import android.webkit.WebResourceResponse;
import android.widget.TextView;
import android.widget.Toast;

import java.io.ByteArrayInputStream;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XC_MethodHook.MethodHookParam;
import de.robv.android.xposed.XposedHelpers;

/**
 * 规则引擎 v3.0.0 —— 只做安全动作，从根上消除黑屏与闪退。
 *
 * 修复的三个真因：
 *  1) 之前 hideView 用 "ad_"/"banner" 等过宽词 + hook View#setVisibility，
 *     会把整个内容容器设成 GONE → 打开 App 先黑屏。现在加 PROTECT 白名单，
 *     且只隐藏「叶子或小子 View」，大容器一律放过。
 *  2) 之前对 startActivity / addView / SDK init 直接 setResult(null)，
 *     让 View 树缺节点、调用方拿 null → 部分 App 一进就崩。现在默认
 *     完全不装载这些规则，只有显式开「强拦截」才启用，且带返回类型保护。
 *  3) 开屏是图片/视频 + 「跳过」按钮，不走 WebView/Dialog，旧规则拦不住。
 *     现在新增 auto_skip_splash：识别跳过按钮并自动 performClick。
 *
 * 所有规则命中 / 失败 / 跳过 / 异常全部写入 HookLog，可在 App 里查看。
 */
public final class RuleEngine {

    private final ModPrefs prefs;
    private final ClassLoader cl;
    private final RulePack.Merged words;
    private final boolean strong;
    private final String[] extra;
    private final Map<Integer, Boolean> idCache = new HashMap<>();
    private final Set<Integer> clicked = new HashSet<>();
    private final Map<String, String[]> cache = new HashMap<>();
    private int loaded = 0;

    public RuleEngine(ModPrefs prefs, ClassLoader classLoader) {
        this.prefs = prefs;
        this.cl = classLoader;
        this.words = RulePack.loadForHook();
        this.strong = prefs.strongMode();
        this.extra = prefs.extraWords();
    }

    public int loadedCount() { return loaded; }

    public void applyAll() {
        for (Rule r : AdRules.all()) {
            if (!prefs.ruleEnabled(r)) {
                HookLog.skip(r.id, r.action, "规则开关未开启");
                continue;
            }
            if (isStrong(r.action) && !strong) {
                HookLog.skip(r.id, r.action, "安全模式：强拦截规则未装载（可在设置里开启）");
                continue;
            }
            try {
                apply(r);
                loaded++;
                HookLog.success(r.id, r.action, "规则已装载", "");
            } catch (Throwable t) {
                HookLog.crash(r.id, r.action, t);
            }
        }
        if (strong) applyCustom();
        applyGlobalSdk();
        HookLog.log("engine", "start", HookLog.SUCCESS,
                "规则装载完成，共 " + loaded + " 条",
                "规则库=" + words.version + " / 特征=" + words.total()
                        + " / 强拦截=" + strong + " / 在线库=" + words.online
                        + " / 实时配置=" + prefs.hasLiveConfig());
    }

    private static boolean isStrong(String a) {
        return a.startsWith("STRONG_");
    }

    private void apply(Rule r) {
        switch (r.action) {
            case "HIDE_VIEW": hideView(r); break;
            case "SKIP_ATTACH": skipAttach(r); break;
            case "FILTER_TEXT": filterText(r); break;
            case "AUTO_SKIP": autoSkip(r); break;
            case "BLOCK_URL": blockUrl(r); break;
            case "WEBVIEW_INTERCEPT": webviewIntercept(r); break;
            case "BLOCK_NOTIFY": blockNotify(r); break;
            case "HIDE_FLOAT": hideFloat(r); break;
            case "FEED_TRIM": feedTrim(r); break;
            case "CRASH_GUARD": crashGuard(r); break;
            case "STRONG_DIALOG": strongDialog(r); break;
            case "STRONG_INTENT": strongIntent(r); break;
            case "STRONG_COUNT": strongCount(r); break;
            case "STRONG_SDK": break; // 由 applyGlobalSdk 统一处理
            case "STRONG_TOAST": strongToast(r); break;
            default: HookLog.fail(r.id, r.action, "未知 action");
        }
    }

    // ---------------- 词库 ----------------

    private String[] w(String key) {
        String[] c = cache.get(key);
        if (c != null) return c;
        List<String> base;
        switch (key) {
            case "id": base = words.idWords; break;
            case "text": base = words.textWords; break;
            case "domain": base = words.domains; break;
            case "window": base = words.windowWords; break;
            case "sdk": base = words.sdkClasses; break;
            case "splash": base = words.splashActivities; break;
            case "skip": base = words.skipTexts; break;
            case "feed": base = words.feedWords; break;
            case "protect": base = words.protectWords; break;
            default: base = java.util.Collections.emptyList();
        }
        String[] out = new String[base.size() + extra.length];
        for (int i = 0; i < base.size(); i++) out[i] = String.valueOf(base.get(i)).toLowerCase();
        for (int i = 0; i < extra.length; i++) out[base.size() + i] = String.valueOf(extra[i]).toLowerCase();
        cache.put(key, out);
        return out;
    }

    private static boolean hit(String text, String[] ws) {
        if (text == null || ws == null || ws.length == 0) return false;
        String low = text.toLowerCase();
        for (String s : ws) if (s != null && !s.isEmpty() && low.contains(s)) return true;
        return false;
    }

    private static String idName(View v) {
        try { return v.getResources().getResourceEntryName(v.getId()); }
        catch (Throwable ignored) { return ""; }
    }

    /** 保护：根布局 / 内容容器 / 大 ViewGroup 一律不隐藏，这是黑屏的根治点 */
    private boolean protectedView(View v) {
        try {
            String id = idName(v);
            if (hit(id, w("protect"))) return true;
            if (v.getId() == android.R.id.content) return true;
            String cls = v.getClass().getName();
            if (hit(cls, w("protect"))) return true;
            if (v instanceof ViewGroup && ((ViewGroup) v).getChildCount() > 3) return true;
            if (v.getParent() == null) return true; // DecorView
        } catch (Throwable ignored) { }
        return false;
    }

    // ---------------- Hook 基础 ----------------

    private void hook(final Rule r, String cls, String method, String[] types, XC_MethodHook cb) {
        Object[] args = new Object[types.length + 1];
        for (int i = 0; i < types.length; i++) args[i] = toType(types[i]);
        args[types.length] = cb;
        try {
            XposedHelpers.findAndHookMethod(cls, cl, method, args);
        } catch (Throwable t) {
            HookLog.fail(r.id, r.action, "方法不存在或签名不匹配：" + cls + "#" + method);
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

    private static boolean isVoid(MethodHookParam p) {
        try {
            return p.method instanceof Method
                    && ((Method) p.method).getReturnType() == void.class;
        } catch (Throwable e) { return false; }
    }

    // ---------------- 安全规则 ----------------

    private void hideView(final Rule r) {
        hook(r, "android.view.View", "setVisibility", new String[]{"int"}, new XC_MethodHook() {
            @Override protected void beforeHookedMethod(final MethodHookParam p) {
                try {
                    View v = (View) p.thisObject;
                    if (v.getId() == View.NO_ID) return;
                    Integer key = v.getId();
                    Boolean cached = idCache.get(key);
                    if (cached == null) {
                        cached = hit(idName(v), w("id")) && !protectedView(v);
                        idCache.put(key, cached);
                    }
                    if (cached) {
                        p.args[0] = View.GONE;
                        HookLog.success(r.id, r.action, "隐藏广告位 View", "id=" + idName(v));
                    }
                } catch (Throwable t) { HookLog.crash(r.id, r.action, t); }
            }
        });
    }

    private void skipAttach(final Rule r) {
        XC_MethodHook cb = new XC_MethodHook() {
            @Override protected void beforeHookedMethod(MethodHookParam p) {
                try {
                    Object a = p.args != null && p.args.length > 0 ? p.args[0] : null;
                    if (!(a instanceof View)) return;
                    View v = (View) a;
                    if (v.getId() == View.NO_ID || protectedView(v)) return;
                    if (hit(idName(v), w("id"))) {
                        v.setVisibility(View.GONE);
                        HookLog.success(r.id, r.action, "挂载阶段隐藏广告 View", "id=" + idName(v));
                    }
                } catch (Throwable t) { HookLog.crash(r.id, r.action, t); }
            }
        };
        hook(r, "android.view.ViewGroup", "addView", new String[]{"android.view.View"}, cb);
        hook(r, "android.view.ViewGroup", "addView", new String[]{"android.view.View", "int"}, cb);
    }

    private void filterText(final Rule r) {
        hook(r, "android.widget.TextView", "setText", new String[]{"java.lang.CharSequence"},
                new XC_MethodHook() {
                    @Override protected void beforeHookedMethod(MethodHookParam p) {
                        try {
                            Object a = p.args[0];
                            if (a == null) return;
                            String s = a.toString();
                            if (hit(s, w("text")) && !isSkipText(s)) {
                                p.args[0] = "";
                                HookLog.success(r.id, r.action, "清理广告文案", s.substring(0, Math.min(40, s.length())));
                            }
                        } catch (Throwable t) { HookLog.crash(r.id, r.action, t); }
                    }
                });
    }

    private boolean isSkipText(String s) {
        if (s == null) return false;
        String t = s.trim().toLowerCase();
        if (t.length() > 14) return false;
        for (String k : w("skip")) if (t.contains(k)) return true;
        return false;
    }

    /** 核心：识别「跳过」按钮并自动点击，对图片/视频开屏广告最有效 */
    private void autoSkip(final Rule r) {
        XC_MethodHook cb = new XC_MethodHook() {
            @Override protected void afterHookedMethod(final MethodHookParam p) {
                try {
                    final View v = (View) p.thisObject;
                    Object a = p.args != null && p.args.length > 0 ? p.args[0] : null;
                    if (a == null) return;
                    String s = a.toString().trim();
                    if (!isSkipText(s)) return;
                    int key = System.identityHashCode(v);
                    synchronized (clicked) {
                        if (clicked.contains(key)) return;
                        clicked.add(key);
                    }
                    v.post(new Runnable() {
                        @Override public void run() {
                            try {
                                View target = v;
                                if (!v.isClickable() && v.getParent() instanceof View) {
                                    View parent = (View) v.getParent();
                                    if (parent.isClickable()) target = parent;
                                }
                                boolean ok = target.performClick();
                                HookLog.log(r.id, r.action,
                                        ok ? HookLog.SUCCESS : HookLog.FAIL,
                                        ok ? "自动点击跳过按钮成功" : "跳过按钮不可点击（无 OnClickListener）",
                                        "text=" + s + " / view=" + v.getClass().getName());
                            } catch (Throwable t) { HookLog.crash(r.id, r.action, t); }
                        }
                    });
                } catch (Throwable t) { HookLog.crash(r.id, r.action, t); }
            }
        };
        hook(r, "android.widget.TextView", "setText", new String[]{"java.lang.CharSequence"}, cb);
        hook(r, "android.widget.TextView", "setText", new String[]{"java.lang.CharSequence", "android.widget.TextView$BufferType"}, cb);
    }

    private void blockUrl(final Rule r) {
        hook(r, r.targetClass, r.targetMethod, r.paramTypes, new XC_MethodHook() {
            @Override protected void beforeHookedMethod(MethodHookParam p) {
                try {
                    Object a = p.args[0];
                    if (a == null) return;
                    String url = a.toString();
                    String low = url.toLowerCase();
                    if (!low.startsWith("http://") && !low.startsWith("https://")) return;
                    if (hit(url, w("domain"))) {
                        p.setResult(null);
                        HookLog.success(r.id, r.action, "拦截广告请求", url.substring(0, Math.min(90, url.length())));
                    }
                } catch (Throwable t) { HookLog.crash(r.id, r.action, t); }
            }
        });
    }

    /** 返回空 WebResourceResponse 而不是让 WebView 白屏 */
    private void webviewIntercept(final Rule r) {
        XC_MethodHook cb = new XC_MethodHook() {
            @Override protected void beforeHookedMethod(MethodHookParam p) {
                try {
                    String url = null;
                    for (Object a : p.args) {
                        if (a instanceof String) { url = (String) a; break; }
                        if (a != null && a.getClass().getName().contains("WebResourceRequest")) {
                            try {
                                Object u = a.getClass().getMethod("getUrl").invoke(a);
                                url = String.valueOf(u);
                            } catch (Throwable ignored) { }
                        }
                    }
                    if (url == null) return;
                    if (hit(url, w("domain"))) {
                        p.setResult(emptyResponse());
                        HookLog.success(r.id, r.action, "返回空资源拦截广告", url.substring(0, Math.min(90, url.length())));
                    }
                } catch (Throwable t) { HookLog.crash(r.id, r.action, t); }
            }
        };
        hook(r, "android.webkit.WebViewClient", "shouldInterceptRequest",
                new String[]{"android.webkit.WebView", "java.lang.String"}, cb);
        hook(r, "android.webkit.WebViewClient", "shouldInterceptRequest",
                new String[]{"android.webkit.WebView", "android.webkit.WebResourceRequest"}, cb);
    }

    private static WebResourceResponse emptyResponse() {
        try {
            return new WebResourceResponse("text/plain", "utf-8",
                    new ByteArrayInputStream("".getBytes(StandardCharsets.UTF_8)));
        } catch (Throwable t) {
            return null;
        }
    }

    private void blockNotify(final Rule r) {
        hook(r, "android.app.NotificationManager", "notify",
                new String[]{"java.lang.String", "int", "android.app.Notification"},
                new XC_MethodHook() {
                    @Override protected void beforeHookedMethod(MethodHookParam p) {
                        try {
                            Notification n = (Notification) p.args[2];
                            if (n == null) return;
                            Bundle ex = n.extras;
                            String text = "";
                            if (ex != null) {
                                text = String.valueOf(ex.getCharSequence(Notification.EXTRA_TITLE))
                                        + " " + String.valueOf(ex.getCharSequence(Notification.EXTRA_TEXT));
                            }
                            if (hit(text, w("text"))) {
                                p.setResult(null);
                                HookLog.success(r.id, r.action, "拦截广告通知", text.substring(0, Math.min(50, text.length())));
                            }
                        } catch (Throwable t) { HookLog.crash(r.id, r.action, t); }
                    }
                });
    }

    private void hideFloat(final Rule r) {
        hook(r, "android.view.View", "setVisibility", new String[]{"int"}, new XC_MethodHook() {
            @Override protected void beforeHookedMethod(MethodHookParam p) {
                try {
                    View v = (View) p.thisObject;
                    if (protectedView(v)) return;
                    String cls = v.getClass().getName();
                    if (hit(cls, w("sdk"))) {
                        p.args[0] = View.GONE;
                        HookLog.success(r.id, r.action, "隐藏 SDK 悬浮广告", cls);
                    }
                } catch (Throwable t) { HookLog.crash(r.id, r.action, t); }
            }
        });
    }

    private void feedTrim(final Rule r) {
        hook(r, "android.view.View", "setVisibility", new String[]{"int"}, new XC_MethodHook() {
            @Override protected void beforeHookedMethod(MethodHookParam p) {
                try {
                    View v = (View) p.thisObject;
                    if (protectedView(v)) return;
                    if (hit(idName(v), w("feed")) || hit(v.getClass().getName(), w("feed"))) {
                        p.args[0] = View.GONE;
                        HookLog.success(r.id, r.action, "隐藏信息流广告条目", idName(v));
                    }
                } catch (Throwable t) { HookLog.crash(r.id, r.action, t); }
            }
        });
    }

    /** 包装崩溃处理器记录闪退堆栈，原处理器照常执行 */
    private void crashGuard(final Rule r) {
        hook(r, "java.lang.Thread", "setDefaultUncaughtExceptionHandler",
                new String[]{"java.lang.Thread$UncaughtExceptionHandler"},
                new XC_MethodHook() {
                    @Override protected void beforeHookedMethod(MethodHookParam p) {
                        try {
                            final Thread.UncaughtExceptionHandler origin =
                                    (Thread.UncaughtExceptionHandler) p.args[0];
                            if (origin == null || origin.getClass().getName().startsWith("com.yuanbao.adcleaner")) return;
                            p.args[0] = new Thread.UncaughtExceptionHandler() {
                                @Override public void uncaughtException(Thread t, Throwable e) {
                                    try {
                                        StringBuilder sb = new StringBuilder();
                                        sb.append(e == null ? "unknown" : e.getClass().getName()).append(": ")
                                                .append(e == null ? "" : String.valueOf(e.getMessage()));
                                        if (e != null) {
                                            StackTraceElement[] st = e.getStackTrace();
                                            for (int i = 0; i < Math.min(8, st.length); i++)
                                                sb.append(" | ").append(st[i].toString());
                                        }
                                        HookLog.log(r.id, r.action, HookLog.CRASH,
                                                "目标 App 发生闪退", "thread=" + t.getName() + " / " + sb);
                                    } catch (Throwable ignored) { }
                                    if (origin != null) origin.uncaughtException(t, e);
                                }
                            };
                        } catch (Throwable t) { HookLog.crash(r.id, r.action, t); }
                    }
                });
    }

    // ---------------- 强拦截（默认不装载） ----------------

    private void strongDialog(final Rule r) {
        hook(r, "android.app.Dialog", "show", new String[0], new XC_MethodHook() {
            @Override protected void beforeHookedMethod(MethodHookParam p) {
                try {
                    if (hit(p.thisObject.getClass().getName(), w("window")) && isVoid(p)) {
                        p.setResult(null);
                        HookLog.success(r.id, r.action, "屏蔽广告弹窗", "");
                    }
                } catch (Throwable t) { HookLog.crash(r.id, r.action, t); }
            }
        });
    }

    private void strongIntent(final Rule r) {
        hook(r, "android.app.Activity", "startActivity", new String[]{"android.content.Intent"},
                new XC_MethodHook() {
                    @Override protected void beforeHookedMethod(MethodHookParam p) {
                        try {
                            Intent i = (Intent) p.args[0];
                            if (i == null || i.getComponent() == null) return;
                            String action = i.getAction();
                            // 启动流程白名单：绝不吞 MAIN / LAUNCHER，这是「打开就黑屏」的根治点
                            if (Intent.ACTION_MAIN.equals(action)) return;
                            if (i.hasCategory(Intent.CATEGORY_LAUNCHER)) return;
                            String cls = i.getComponent().getClassName();
                            if (!hit(cls, w("window")) && !hit(cls, w("splash")) && !hit(cls, w("sdk"))) return;
                            if (!isVoid(p)) {
                                HookLog.fail(r.id, r.action, "方法非 void，跳过拦截");
                                return;
                            }
                            p.setResult(null);
                            HookLog.success(r.id, r.action, "拦截广告 Activity 跳转", cls);
                        } catch (Throwable t) { HookLog.crash(r.id, r.action, t); }
                    }
                });
    }

    private void strongCount(final Rule r) {
        hook(r, "androidx.recyclerview.widget.RecyclerView$Adapter", "getItemCount", new String[0],
                new XC_MethodHook() {
                    @Override protected void afterHookedMethod(MethodHookParam p) {
                        try {
                            if (hit(p.thisObject.getClass().getName(), w("feed"))) p.setResult(0);
                        } catch (Throwable t) { HookLog.crash(r.id, r.action, t); }
                    }
                });
    }

    private void strongToast(final Rule r) {
        hook(r, "android.widget.Toast", "show", new String[0], new XC_MethodHook() {
            @Override protected void beforeHookedMethod(MethodHookParam p) {
                try {
                    Toast t = (Toast) p.thisObject;
                    View v = t.getView();
                    if (v == null || !isVoid(p)) return;
                    StringBuilder sb = new StringBuilder();
                    collect(v, sb);
                    if (hit(sb.toString(), w("text"))) p.setResult(null);
                } catch (Throwable t) { HookLog.crash(r.id, r.action, t); }
            }
        });
    }

    private static void collect(View v, StringBuilder sb) {
        if (v instanceof TextView) sb.append(((TextView) v).getText()).append(' ');
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) collect(g.getChildAt(i), sb);
        }
    }

    /** SDK 初始化拦截：只有强拦截模式才真正 setResult，且非 void 一律跳过 */
    private void applyGlobalSdk() {
        if (!prefs.ruleEnabled(findRule("block_sdk_init"))) return;
        if (!strong) {
            HookLog.skip("block_sdk_init", "STRONG_SDK", "安全模式：SDK 拦截未装载");
            return;
        }
        for (String s : words.sdkHooks) {
            String[] p = s.split("#", 3);
            if (p.length < 2) continue;
            String cls = p[0].trim(), method = p[1].trim();
            if (cls.isEmpty() || method.isEmpty()) continue;
            String[] types = (p.length == 3 && !p[2].trim().isEmpty())
                    ? p[2].trim().split("\\s*,\\s*") : new String[0];
            hook(findRule("block_sdk_init"), cls, method, types, new XC_MethodHook() {
                @Override protected void beforeHookedMethod(MethodHookParam p) {
                    try {
                        if (!isVoid(p)) {
                            HookLog.fail("block_sdk_init", "STRONG_SDK", "非 void 返回，跳过");
                            return;
                        }
                        p.setResult(null);
                        HookLog.success("block_sdk_init", "STRONG_SDK", "跳过 SDK 初始化", "");
                    } catch (Throwable t) { HookLog.crash("block_sdk_init", "STRONG_SDK", t); }
                }
            });
        }
    }

    private static Rule findRule(String id) {
        for (Rule r : AdRules.all()) if (r.id.equals(id)) return r;
        return AdRules.all().get(0);
    }

    private void applyCustom() {
        String raw = prefs.customBlocks();
        if (raw.trim().isEmpty()) return;
        for (String line : raw.split("[\\r\\n]+")) {
            String s = line.trim();
            if (s.isEmpty() || s.startsWith("//")) continue;
            String[] parts = s.split("#", 3);
            if (parts.length < 2) continue;
            String cls = parts[0].trim(), method = parts[1].trim();
            if (cls.isEmpty() || method.isEmpty()) continue;
            String[] types = (parts.length == 3 && !parts[2].trim().isEmpty())
                    ? parts[2].trim().split("\\s*,\\s*") : new String[0];
            hook(findRule("block_sdk_init"), cls, method, types, new XC_MethodHook() {
                @Override protected void beforeHookedMethod(MethodHookParam p) {
                    try {
                        if (!isVoid(p)) return;
                        p.setResult(null);
                    } catch (Throwable ignored) { }
                }
            });
        }
    }
}
