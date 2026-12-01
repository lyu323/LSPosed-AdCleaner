package com.yuanbao.adcleaner.core;

import android.app.Notification;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.webkit.WebResourceResponse;
import android.widget.TextView;
import android.widget.Toast;

import java.io.ByteArrayInputStream;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XC_MethodHook.MethodHookParam;
import de.robv.android.xposed.XposedHelpers;

/**
 * 规则引擎 v3.1.0
 *
 * 本轮修复（对应用户日志）：
 *  ① 「跳过按钮不可点击（无 OnClickListener）」：performClick 只试自身就判失败，
 *     且失败也加入去重集合 → 一次失败永远不重试。现在四级点击 + 3 次延时重试。
 *  ② 「日志全是 Android System WebView」：所有命中日志改走 HookLog.logView，
 *     由 View.getContext() 解析真实宿主包名与前台应用，不再用被覆盖的静态包名。
 *  ③ 「部分没效果 / 闪退」：filter_ad_text 之前把「去广告」「点击查看详情」
 *     清成空白，按钮错位甚至 NPE。现在强特征才清 + 按钮文案白名单。
 *  ④ 新增开屏容器隐藏、deeplink 拦截、进程退出诊断。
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
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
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
                HookLog.skip(r.id, r.action, "安全模式：强拦截规则未装载");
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
                        + " / 实时配置=" + prefs.hasLiveConfig()
                        + " / 仅前台=" + prefs.foregroundOnly());
    }

    private static boolean isStrong(String a) { return a.startsWith("STRONG_"); }

    private void apply(Rule r) {
        switch (r.action) {
            case "HIDE_VIEW": hideView(r); break;
            case "SKIP_ATTACH": skipAttach(r); break;
            case "FILTER_TEXT": filterText(r); break;
            case "AUTO_SKIP": autoSkip(r); break;
            case "HIDE_SPLASH": hideSplash(r); break;
            case "BLOCK_URL": blockUrl(r); break;
            case "WEBVIEW_INTERCEPT": webviewIntercept(r); break;
            case "BLOCK_NOTIFY": blockNotify(r); break;
            case "HIDE_FLOAT": hideFloat(r); break;
            case "FEED_TRIM": feedTrim(r); break;
            case "CRASH_GUARD": crashGuardHook(r); break;
            case "EXIT_GUARD": exitGuard(r); break;
            case "STRONG_DIALOG": strongDialog(r); break;
            case "STRONG_INTENT": strongIntent(r); break;
            case "STRONG_DEEPLINK": strongDeeplink(r); break;
            case "STRONG_COUNT": strongCount(r); break;
            case "STRONG_SDK": break;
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
            case "textStrong": base = words.textStrong; break;
            case "textProtect": base = words.textProtect; break;
            case "domain": base = words.domains; break;
            case "window": base = words.windowWords; break;
            case "sdk": base = words.sdkClasses; break;
            case "splash": base = words.splashActivities; break;
            case "skip": base = words.skipTexts; break;
            case "skipId": base = words.skipIds; break;
            case "feed": base = words.feedWords; break;
            case "protect": base = words.protectWords; break;
            default: base = Collections.emptyList();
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

    private boolean protectedView(View v) {
        try {
            String id = idName(v);
            if (hit(id, w("protect"))) return true;
            if (v.getId() == android.R.id.content) return true;
            if (hit(v.getClass().getName(), w("protect"))) return true;
            if (v instanceof ViewGroup && ((ViewGroup) v).getChildCount() > 3) return true;
            if (v.getParent() == null) return true;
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
        try { return p.method instanceof Method && ((Method) p.method).getReturnType() == void.class; }
        catch (Throwable e) { return false; }
    }

    private static View viewOf(MethodHookParam p) {
        try { return p.thisObject instanceof View ? (View) p.thisObject : null; }
        catch (Throwable e) { return null; }
    }

    // ---------------- 安全规则 ----------------

    private void hideView(final Rule r) {
        hook(r, "android.view.View", "setVisibility", new String[]{"int"}, new XC_MethodHook() {
            @Override protected void beforeHookedMethod(MethodHookParam p) {
                try {
                    View v = viewOf(p);
                    if (v == null || v.getId() == View.NO_ID) return;
                    Integer key = v.getId();
                    Boolean cached = idCache.get(key);
                    if (cached == null) {
                        cached = hit(idName(v), w("id")) && !protectedView(v);
                        idCache.put(key, cached);
                    }
                    if (cached) {
                        p.args[0] = View.GONE;
                        HookLog.successView(r.id, r.action, "隐藏广告位 View", "id=" + idName(v), v);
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
                        HookLog.successView(r.id, r.action, "挂载阶段隐藏广告 View", "id=" + idName(v), v);
                    }
                } catch (Throwable t) { HookLog.crash(r.id, r.action, t); }
            }
        };
        hook(r, "android.view.ViewGroup", "addView", new String[]{"android.view.View"}, cb);
        hook(r, "android.view.ViewGroup", "addView", new String[]{"android.view.View", "int"}, cb);
    }

    /** v3.1.0：只有强推广句才清，按钮文案一律保护 */
    private void filterText(final Rule r) {
        XC_MethodHook cb = new XC_MethodHook() {
            @Override protected void beforeHookedMethod(MethodHookParam p) {
                try {
                    Object a = p.args != null && p.args.length > 0 ? p.args[0] : null;
                    if (a == null) return;
                    String s = a.toString();
                    View v = viewOf(p);
                    if (!shouldFilter(s)) {
                        if (hit(s, w("textProtect"))) {
                            HookLog.logView(r.id, r.action, HookLog.SKIP,
                                    "按钮/功能文案已保护，不清空（修复误清导致空白与闪退）",
                                    s.substring(0, Math.min(40, s.length())), v);
                        }
                        return;
                    }
                    p.args[0] = "";
                    HookLog.successView(r.id, r.action, "清理广告推广文案",
                            s.substring(0, Math.min(40, s.length())), v);
                } catch (Throwable t) { HookLog.crash(r.id, r.action, t); }
            }
        };
        hook(r, "android.widget.TextView", "setText", new String[]{"java.lang.CharSequence"}, cb);
    }

    private boolean shouldFilter(String s) {
        if (s == null) return false;
        String t = s.trim();
        if (t.isEmpty() || t.length() > 80) return false;
        if (hit(t, w("textProtect"))) return false;
        if (isSkipText(t)) return false;
        return hit(t, w("textStrong"));
    }

    private boolean isSkipText(String s) {
        if (s == null) return false;
        String t = s.trim().toLowerCase();
        if (t.length() > 24) return false;
        for (String k : w("skip")) if (t.contains(k)) return true;
        // 倒计时型：「5s」「5秒」「跳过 3」
        if (t.matches(".*\\d+\\s*[s秒].*") && (t.contains("跳过") || t.contains("skip") || t.contains("关闭"))) return true;
        return false;
    }

    private boolean isSkipById(View v) {
        try { return hit(idName(v), w("skipId")); }
        catch (Throwable e) { return false; }
    }

    /**
     * ★ 开屏自动跳过 v3.1.0
     * 四级点击：自身 performClick → 父链 performClick → 反射 OnClickListener/OnTouchListener
     * → 构造 MotionEvent 走 dispatchTouchEvent；失败延时 200/700/1500ms 共 3 次重试。
     */
    private void autoSkip(final Rule r) {
        XC_MethodHook cb = new XC_MethodHook() {
            @Override protected void afterHookedMethod(MethodHookParam p) {
                try {
                    final View v = viewOf(p);
                    if (v == null) return;
                    Object a = p.args != null && p.args.length > 0 ? p.args[0] : null;
                    String s = a == null ? "" : a.toString().trim();
                    boolean byText = isSkipText(s);
                    boolean byId = isSkipById(v);
                    if (!byText && !byId) return;
                    int key = System.identityHashCode(v);
                    synchronized (clicked) { if (clicked.contains(key)) return; }
                    scheduleClick(r, v, s, byText ? "文案" : "资源id", 0);
                } catch (Throwable t) { HookLog.crash(r.id, r.action, t); }
            }
        };
        hook(r, "android.widget.TextView", "setText", new String[]{"java.lang.CharSequence"}, cb);
        hook(r, "android.widget.TextView", "setText",
                new String[]{"java.lang.CharSequence", "android.widget.TextView$BufferType"}, cb);
        // 无文字跳过按钮（ImageView / 自定义 View）：按 id 在 setVisibility 时识别
        hook(r, "android.view.View", "setVisibility", new String[]{"int"}, new XC_MethodHook() {
            @Override protected void afterHookedMethod(MethodHookParam p) {
                try {
                    final View v = viewOf(p);
                    if (v == null || v.getId() == View.NO_ID) return;
                    if (!isSkipById(v)) return;
                    int key = System.identityHashCode(v);
                    synchronized (clicked) { if (clicked.contains(key)) return; }
                    scheduleClick(r, v, "(无文字按钮)", "资源id", 0);
                } catch (Throwable t) { HookLog.crash(r.id, r.action, t); }
            }
        });
    }

    private void scheduleClick(final Rule r, final View v, final String text,
                               final String from, final int attempt) {
        Runnable task = new Runnable() {
            @Override public void run() {
                try {
                    int key = System.identityHashCode(v);
                    synchronized (clicked) { if (clicked.contains(key)) return; }
                    String how = tryClick(v);
                    if (how != null) {
                        synchronized (clicked) { clicked.add(key); }
                        HookLog.logView(r.id, r.action, HookLog.SUCCESS,
                                "自动跳过开屏成功（" + how + "）",
                                "识别=" + from + " / text=" + text
                                        + " / view=" + v.getClass().getName()
                                        + " / 重试次数=" + attempt, v);
                        return;
                    }
                    if (attempt < 3) {
                        long delay = attempt == 0 ? 200L : (attempt == 1 ? 700L : 1500L);
                        mainHandler.postDelayed(new Runnable() {
                            @Override public void run() {
                                scheduleClick(r, v, text, from, attempt + 1);
                            }
                        }, delay);
                    } else {
                        HookLog.failView(r.id, r.action,
                                "四级点击均失败（已重试 3 次）：View 无 clickable 祖先、无 OnClickListener / OnTouchListener，"
                                        + "该 App 可能用自绘按钮或手势回调", v);
                    }
                } catch (Throwable t) { HookLog.crash(r.id, r.action, t); }
            }
        };
        if (Looper.myLooper() == Looper.getMainLooper()) task.run();
        else mainHandler.post(task);
    }

    /** 返回成功的方式名，失败返回 null */
    private static String tryClick(View v) {
        // 1) 自身
        if (v.isClickable() && v.performClick()) return "自身 performClick";
        // 2) 父链 6 层
        View cur = v;
        for (int i = 0; i < 6; i++) {
            java.lang.reflect.Method gp;
            try {
                gp = View.class.getDeclaredMethod("getParent");
                gp.setAccessible(true);
                Object parent = gp.invoke(cur);
                if (!(parent instanceof View)) break;
                cur = (View) parent;
                if (cur.isClickable() && cur.performClick()) return "第" + (i + 1) + "层父 View performClick";
            } catch (Throwable ignored) { break; }
        }
        // 3) 反射真实 listener（自身 + 父链）
        cur = v;
        for (int i = 0; i < 6; i++) {
            String how = invokeListeners(cur);
            if (how != null) return how + (i == 0 ? "" : "(第" + i + "层父 View)");
            Object parent = getParentQuiet(cur);
            if (!(parent instanceof View)) break;
            cur = (View) parent;
        }
        // 4) 模拟触摸（自身 + 父链）
        cur = v;
        for (int i = 0; i < 4; i++) {
            if (dispatchTap(cur)) return "dispatchTouchEvent 模拟点击" + (i == 0 ? "" : "(第" + i + "层父 View)");
            Object parent = getParentQuiet(cur);
            if (!(parent instanceof View)) break;
            cur = (View) parent;
        }
        return null;
    }

    private static Object getParentQuiet(View v) {
        try { return v.getParent(); } catch (Throwable e) { return null; }
    }

    private static String invokeListeners(View v) {
        try {
            Field f = View.class.getDeclaredField("mListenerInfo");
            f.setAccessible(true);
            Object li = f.get(v);
            if (li == null) return null;
            try {
                Field cf = li.getClass().getDeclaredField("mOnClickListener");
                cf.setAccessible(true);
                View.OnClickListener l = (View.OnClickListener) cf.get(li);
                if (l != null) { l.onClick(v); return "反射 OnClickListener.onClick"; }
            } catch (Throwable ignored) { }
            try {
                Field tf = li.getClass().getDeclaredField("mOnTouchListener");
                tf.setAccessible(true);
                View.OnTouchListener tl = (View.OnTouchListener) tf.get(li);
                if (tl != null) {
                    long now = SystemClock.uptimeMillis();
                    MotionEvent down = MotionEvent.obtain(now, now, MotionEvent.ACTION_DOWN, 1, 1, 0);
                    MotionEvent up = MotionEvent.obtain(now, now + 20, MotionEvent.ACTION_UP, 1, 1, 0);
                    tl.onTouch(v, down);
                    tl.onTouch(v, up);
                    down.recycle(); up.recycle();
                    return "反射 OnTouchListener.onTouch";
                }
            } catch (Throwable ignored) { }
        } catch (Throwable ignored) { }
        return null;
    }

    private static boolean dispatchTap(View v) {
        try {
            long now = SystemClock.uptimeMillis();
            int w = v.getWidth() > 0 ? v.getWidth() / 2 : 1;
            int h = v.getHeight() > 0 ? v.getHeight() / 2 : 1;
            MotionEvent down = MotionEvent.obtain(now, now, MotionEvent.ACTION_DOWN, w, h, 0);
            MotionEvent up = MotionEvent.obtain(now, now + 30, MotionEvent.ACTION_UP, w, h, 0);
            boolean d = v.dispatchTouchEvent(down);
            boolean u = v.dispatchTouchEvent(up);
            down.recycle(); up.recycle();
            return d || u;
        } catch (Throwable e) { return false; }
    }

    /** 开屏广告容器整块隐藏（只动子 View，不动根布局） */
    private void hideSplash(final Rule r) {
        hook(r, "android.view.View", "setVisibility", new String[]{"int"}, new XC_MethodHook() {
            @Override protected void beforeHookedMethod(MethodHookParam p) {
                try {
                    View v = viewOf(p);
                    if (v == null || protectedView(v)) return;
                    String id = idName(v);
                    if (!hit(id, w("skipId")) && !hit(id, w("splash"))
                            && !hit(id, new String[]{"splash_ad_container", "tt_splash", "ad_splash"})) return;
                    p.args[0] = View.GONE;
                    HookLog.successView(r.id, r.action, "隐藏开屏广告容器", "id=" + id, v);
                } catch (Throwable t) { HookLog.crash(r.id, r.action, t); }
            }
        });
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
                        HookLog.successView(r.id, r.action, "拦截广告请求",
                                url.substring(0, Math.min(90, url.length())), viewOf(p));
                    }
                } catch (Throwable t) { HookLog.crash(r.id, r.action, t); }
            }
        });
    }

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
                        HookLog.success(r.id, r.action, "返回空资源拦截广告",
                                url.substring(0, Math.min(90, url.length())));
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
        } catch (Throwable t) { return null; }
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
                            if (ex != null) text = String.valueOf(ex.getCharSequence(Notification.EXTRA_TITLE))
                                    + " " + String.valueOf(ex.getCharSequence(Notification.EXTRA_TEXT));
                            if (hit(text, w("textStrong")) || hit(text, w("text"))) {
                                p.setResult(null);
                                HookLog.success(r.id, r.action, "拦截广告通知",
                                        text.substring(0, Math.min(50, text.length())));
                            }
                        } catch (Throwable t) { HookLog.crash(r.id, r.action, t); }
                    }
                });
    }

    private void hideFloat(final Rule r) {
        hook(r, "android.view.View", "setVisibility", new String[]{"int"}, new XC_MethodHook() {
            @Override protected void beforeHookedMethod(MethodHookParam p) {
                try {
                    View v = viewOf(p);
                    if (v == null || protectedView(v)) return;
                    String cls = v.getClass().getName();
                    if (hit(cls, w("sdk"))) {
                        p.args[0] = View.GONE;
                        HookLog.successView(r.id, r.action, "隐藏 SDK 悬浮广告", cls, v);
                    }
                } catch (Throwable t) { HookLog.crash(r.id, r.action, t); }
            }
        });
    }

    private void feedTrim(final Rule r) {
        hook(r, "android.view.View", "setVisibility", new String[]{"int"}, new XC_MethodHook() {
            @Override protected void beforeHookedMethod(MethodHookParam p) {
                try {
                    View v = viewOf(p);
                    if (v == null || protectedView(v)) return;
                    if (hit(idName(v), w("feed")) || hit(v.getClass().getName(), w("feed"))) {
                        p.args[0] = View.GONE;
                        HookLog.successView(r.id, r.action, "隐藏信息流广告条目", idName(v), v);
                    }
                } catch (Throwable t) { HookLog.crash(r.id, r.action, t); }
            }
        });
    }

    /** 保留 hook：App 后续再设置 UEH 时也包装（主动默认 UEH 已在 HookMain 装好） */
    private void crashGuardHook(final Rule r) {
        hook(r, "java.lang.Thread", "setDefaultUncaughtExceptionHandler",
                new String[]{"java.lang.Thread$UncaughtExceptionHandler"},
                new XC_MethodHook() {
                    @Override protected void beforeHookedMethod(MethodHookParam p) {
                        try {
                            final Thread.UncaughtExceptionHandler origin =
                                    (Thread.UncaughtExceptionHandler) p.args[0];
                            if (origin == null || origin.getClass().getName().contains("adcleaner")) return;
                            p.args[0] = new Thread.UncaughtExceptionHandler() {
                                @Override public void uncaughtException(Thread t, Throwable e) {
                                    try { HookLog.crashNow(r.id, "uncaughtException", e, t.getName(), HookLog.injectPkg()); }
                                    catch (Throwable ignored) { }
                                    if (origin != null) origin.uncaughtException(t, e);
                                }
                            };
                        } catch (Throwable t) { HookLog.crash(r.id, r.action, t); }
                    }
                });
    }

    /** 进程被主动结束也记录，绝不吞调用 */
    private void exitGuard(final Rule r) {
        XC_MethodHook cb = new XC_MethodHook() {
            @Override protected void beforeHookedMethod(MethodHookParam p) {
                try {
                    String arg = p.args != null && p.args.length > 0 ? String.valueOf(p.args[0]) : "-";
                    HookLog.exitNow(r.id, "进程主动结束（区分于闪退）",
                            "调用=" + p.method + " / 参数=" + arg
                                    + " / pid=" + android.os.Process.myPid(), HookLog.injectPkg());
                } catch (Throwable ignored) { }
            }
        };
        hook(r, "android.os.Process", "killProcess", new String[]{"int"}, cb);
        hook(r, "java.lang.System", "exit", new String[]{"int"}, cb);
        hook(r, "java.lang.Runtime", "halt", new String[]{"int"}, cb);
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
                            if (Intent.ACTION_MAIN.equals(action) || i.hasCategory(Intent.CATEGORY_LAUNCHER)) return;
                            String cls = i.getComponent().getClassName();
                            if (!hit(cls, w("window")) && !hit(cls, w("splash")) && !hit(cls, w("sdk"))) return;
                            if (!isVoid(p)) { HookLog.fail(r.id, r.action, "方法非 void，跳过拦截"); return; }
                            p.setResult(null);
                            HookLog.success(r.id, r.action, "拦截广告 Activity 跳转", cls);
                        } catch (Throwable t) { HookLog.crash(r.id, r.action, t); }
                    }
                });
    }

    private void strongDeeplink(final Rule r) {
        hook(r, "android.app.Activity", "startActivity", new String[]{"android.content.Intent"},
                new XC_MethodHook() {
                    @Override protected void beforeHookedMethod(MethodHookParam p) {
                        try {
                            Intent i = (Intent) p.args[0];
                            if (i == null || Intent.ACTION_MAIN.equals(i.getAction())
                                    || i.hasCategory(Intent.CATEGORY_LAUNCHER)) return;
                            Uri data = i.getData();
                            String s = data == null ? "" : data.toString().toLowerCase();
                            if (s.isEmpty()) s = String.valueOf(i.toUri(0)).toLowerCase();
                            if (!hit(s, new String[]{"tbopen", "taobao://", "tmall://", "alipays://",
                                    "market://", "appinstall", "adlanding", "landingpage", "download"})
                                    && !hit(s, w("domain"))) return;
                            if (!isVoid(p)) { HookLog.fail(r.id, r.action, "方法非 void，跳过拦截"); return; }
                            p.setResult(null);
                            HookLog.success(r.id, r.action, "拦截广告 deeplink 拉起",
                                    s.substring(0, Math.min(100, s.length())));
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
                    if (hit(sb.toString(), w("textStrong"))) p.setResult(null);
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
                        if (!isVoid(p)) { HookLog.fail("block_sdk_init", "STRONG_SDK", "非 void 返回，跳过"); return; }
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
                    try { if (isVoid(p)) p.setResult(null); } catch (Throwable ignored) { }
                }
            });
        }
    }
}
