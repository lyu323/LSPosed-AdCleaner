package com.yuanbao.adcleaner.core;

import android.app.Activity;
import android.app.Notification;
import android.content.Intent;
import android.graphics.Rect;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.util.DisplayMetrics;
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
import java.util.ArrayDeque;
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
 * 规则引擎 v3.2.0
 *
 * 本轮修复（对应用户日志）：
 *  ① 强拦截=true 时 block_sdk_init 把 SDK init 吞掉 → App 等回调超时 → 黑屏，
 *     超时兜底后广告 SDK 重试 → 「久一点又出现开屏广告 / 久久进不去」。
 *     现在所有「吞方法调用」的规则默认关闭，且安全护栏下只记录不拦截。
 *  ② WebView 寄生包回调导致同进程规则装载两遍、SDK 类找不到刷一屏 ✗失败。
 *     HookMain 已过滤；这里再把「Hook 点不存在」聚合为一条诊断。
 *  ③ hide 系列可能把整页根布局 GONE → 一进去黑屏。新增大布局保护。
 *  ④ 广告异步加载：规则只在 setText / setVisibility 触发一次 → 延迟弹出的
 *     开屏广告拦不到。新增 onResume 后 300/1000/2200/4000ms 四次 View 树巡检。
 *  ⑤ 只清「摇一摇 / 立即领取」文字但广告卡片还在 → 看着「没效果」。
 *     新增 deep_text_hide：命中推广文案把所在小卡片整块 GONE。
 *  ⑥ auto_skip_splash 点到第 5 层父 View（大容器）→ 误触。父链点击加尺寸上限。
 */
public final class RuleEngine {

    private final ModPrefs prefs;
    private final ClassLoader cl;
    private final RulePack.Merged words;
    private final boolean strong;
    private final boolean safeStrong;
    private final boolean bigGuard;
    private final boolean quietMissing;
    private final String hostPkg;
    private final String procName;
    private final String[] extra;
    private final Map<Integer, Boolean> idCache = new HashMap<>();
    private final Set<Integer> clicked = new HashSet<>();
    private final Set<Integer> hidden = Collections.synchronizedSet(new HashSet<Integer>());
    private final Set<Integer> watched = Collections.synchronizedSet(new HashSet<Integer>());
    private final Map<String, String[]> cache = new HashMap<>();
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private final int[] missing = new int[1];
    private int loaded = 0;

    public RuleEngine(ModPrefs prefs, ClassLoader classLoader, String hostPkg, String procName) {
        this.prefs = prefs;
        this.cl = classLoader;
        this.hostPkg = hostPkg;
        this.procName = procName;
        this.words = RulePack.loadForHook();
        this.strong = prefs.strongMode();
        this.safeStrong = prefs.safeStrong();
        this.bigGuard = prefs.bigViewGuard();
        this.quietMissing = prefs.quietMissing();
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
                HookLog.success(r.id, r.action, "规则已装载",
                        safeStrong && isStrong(r.action) ? "安全护栏：只记录不拦截" : "");
            } catch (Throwable t) {
                HookLog.crash(r.id, r.action, t);
            }
        }
        applyGlobalSdk();
        applyCustom();
        if (missing[0] > 0) {
            HookLog.diag("engine", "hook_missing",
                    "共 " + missing[0] + " 个可选 Hook 点不存在（目标 App 未接入该组件，属正常）",
                    "已聚合为一条诊断，不再刷屏；宿主=" + hostPkg);
        }
        HookLog.diag("engine", "ready", "规则装载完成，共 " + loaded + " 条",
                "规则库=" + words.version + " / 特征=" + words.total()
                        + " / 强拦截=" + strong + " / 安全护栏=" + safeStrong
                        + " / 在线库=" + words.online
                        + " / 实时配置=" + prefs.hasLiveConfig()
                        + " / 仅前台=" + prefs.foregroundOnly()
                        + " / 延迟巡检=" + prefs.splashWatch()
                        + " / 宿主=" + hostPkg + " / 进程=" + procName);
    }

    private static boolean isStrong(String a) { return a.startsWith("STRONG_"); }

    private void apply(Rule r) {
        switch (r.action) {
            case "HIDE_VIEW": hideView(r); break;
            case "SKIP_ATTACH": skipAttach(r); break;
            case "FILTER_TEXT": filterText(r); break;
            case "DEEP_TEXT_HIDE": break; // 由 filterText 内部统一处理
            case "AUTO_SKIP": autoSkip(r); break;
            case "SPLASH_WATCH": splashWatch(r); break;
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
            case "container": base = words.containerWords; break;
            case "late": base = words.lateTexts; break;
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

    /** ★ 大布局保护：绝不隐藏整个页面根布局（用户日志里的「一进去黑屏」） */
    private boolean safeToHide(View v) {
        try {
            if (v == null) return false;
            if (v.getId() == android.R.id.content) return false;
            String cn = v.getClass().getName();
            if (cn.contains("DecorView") || cn.contains("PhoneWindow")) return false;
            String id = idName(v);
            if (hit(id, w("protect")) || hit(cn, w("protect"))) return false;
            if (!bigGuard) return true;

            // 是 DecorView / content 的直接子级，且占满屏 → 主界面根，禁止
            Object parent = getParentQuiet(v);
            boolean topLevel = parent == null
                    || (parent instanceof View && ((View) parent).getClass().getName().contains("DecorView"))
                    || (parent instanceof View && ((View) parent).getId() == android.R.id.content);
            DisplayMetrics dm = v.getResources().getDisplayMetrics();
            int w = v.getWidth() > 0 ? v.getWidth() : v.getMeasuredWidth();
            int h = v.getHeight() > 0 ? v.getHeight() : v.getMeasuredHeight();
            boolean full = w > 0 && h > 0
                    && w >= (int) (dm.widthPixels * 0.88f)
                    && h >= (int) (dm.heightPixels * 0.88f);
            if (topLevel && full) return false;

            // 占满屏且子 View 很多 → 大概率主容器
            if (full && v instanceof ViewGroup && ((ViewGroup) v).getChildCount() > 6) return false;
            return true;
        } catch (Throwable ignored) { return false; }
    }

    /** 主动隐藏（延迟巡检用）：带大布局保护 + 去重，成功返回 true */
    private boolean hide(Rule r, View v, String why, String detail) {
        if (v == null || !safeToHide(v)) return false;
        int k = System.identityHashCode(v);
        if (!hidden.add(k)) return false;
        try {
            v.setVisibility(View.GONE);
            HookLog.logView(r.id, r.action, HookLog.SUCCESS, why,
                    detail + " / view=" + v.getClass().getName(), v);
            return true;
        } catch (Throwable t) { HookLog.crash(r.id, r.action, t); return false; }
    }

    /** beforeHookedMethod 专用：只改 p.args[0]，不主动调 setVisibility，避免递归触发 Hook */
    private boolean hideInBefore(Rule r, View v, String why, String detail, MethodHookParam p) {
        if (v == null || !safeToHide(v)) return false;
        int k = System.identityHashCode(v);
        if (!hidden.add(k)) return false;
        try {
            p.args[0] = View.GONE;
            HookLog.logView(r.id, r.action, HookLog.SUCCESS, why,
                    detail + " / view=" + v.getClass().getName(), v);
            return true;
        } catch (Throwable t) { HookLog.crash(r.id, r.action, t); return false; }
    }

    // ---------------- Hook 基础 ----------------

    private void hook(final Rule r, String cls, String method, String[] types, XC_MethodHook cb) {
        Object[] args = new Object[types.length + 1];
        for (int i = 0; i < types.length; i++) args[i] = toType(types[i]);
        args[types.length] = cb;
        try {
            XposedHelpers.findAndHookMethod(cls, cl, method, args);
        } catch (Throwable t) {
            // ★ v3.2.0：Hook 点不存在是正常现象（App 没接这个 SDK / 没用这个组件），
            // 之前逐条记 ✗失败，30 条刷屏把真实日志全淹了。现在聚合计数。
            missing[0]++;
            if (!quietMissing) HookLog.skip(r.id, r.action, "可选 Hook 点不存在：" + cls + "#" + method);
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

    /** ★ 安全护栏：所有「吞方法调用」的强拦截统一走这里 */
    private void swallow(Rule r, MethodHookParam p, String what) {
        if (safeStrong) {
            HookLog.diag(r.id, r.action, "安全护栏：已识别但只记录不拦截（防黑屏/卡启动）", what);
            return;
        }
        if (!isVoid(p)) {
            HookLog.fail(r.id, r.action, "方法非 void，跳过拦截（返回对象给 App 可能 NPE）");
            return;
        }
        try {
            p.setResult(null);
            HookLog.success(r.id, r.action, "已拦截（高风险模式）", what);
        } catch (Throwable t) { HookLog.crash(r.id, r.action, t); }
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
                        cached = hit(idName(v), w("id"));
                        idCache.put(key, cached);
                    }
                    if (cached) {
                        hideInBefore(r, v, "隐藏广告位 View", "id=" + idName(v), p);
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
                    if (v.getId() == View.NO_ID) return;
                    if (hit(idName(v), w("id"))) hide(r, v, "挂载阶段隐藏广告 View", "id=" + idName(v));
                    if (prefs.splashWatch()) scheduleWatch(r, v);
                } catch (Throwable t) { HookLog.crash(r.id, r.action, t); }
            }
        };
        hook(r, "android.view.ViewGroup", "addView", new String[]{"android.view.View"}, cb);
        hook(r, "android.view.ViewGroup", "addView", new String[]{"android.view.View", "int"}, cb);
    }

    /** 推广文案：清文字 + 把所在小卡片整块隐藏（用户日志里「摇一摇」只清文字没效果） */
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
                                    "按钮/功能文案已保护，不清空",
                                    s.substring(0, Math.min(40, s.length())), v);
                        }
                        return;
                    }
                    p.args[0] = "";
                    HookLog.logView(r.id, r.action, HookLog.SUCCESS, "清理广告推广文案",
                            s.substring(0, Math.min(40, s.length())), v);
                    if (prefs.deepTextHide() && prefs.ruleEnabled(findRule("deep_text_hide"))) {
                        hideParentCard(findRule("deep_text_hide"), v, s);
                    }
                } catch (Throwable t) { HookLog.crash(r.id, r.action, t); }
            }
        };
        hook(r, "android.widget.TextView", "setText", new String[]{"java.lang.CharSequence"}, cb);
    }

    /** 从 TextView 向上找最多 3 层的小卡片（不全屏、不过大）并隐藏 */
    private void hideParentCard(Rule r, View leaf, String text) {
        View cur = leaf;
        for (int i = 0; i < 3 && cur != null; i++) {
            Object parent = getParentQuiet(cur);
            if (!(parent instanceof View)) break;
            cur = (View) parent;
            if (!safeToHide(cur)) continue;
            DisplayMetrics dm = cur.getResources().getDisplayMetrics();
            int w = cur.getWidth() > 0 ? cur.getWidth() : cur.getMeasuredWidth();
            int h = cur.getHeight() > 0 ? cur.getHeight() : cur.getMeasuredHeight();
            if (w > 0 && h > 0 && w < dm.widthPixels * 0.95f && h < dm.heightPixels * 0.5f) {
                if (hide(r, cur, "隐藏推广文案所在卡片", "text=" + text.substring(0, Math.min(20, text.length())))) return;
            }
        }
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
        if (t.matches(".*\\d+\\s*[s秒].*") && (t.contains("跳过") || t.contains("skip") || t.contains("关闭"))) return true;
        return false;
    }

    private boolean isSkipById(View v) {
        try { return hit(idName(v), w("skipId")); }
        catch (Throwable e) { return false; }
    }

    // ---------------- 开屏自动跳过 ----------------

    private void autoSkip(final Rule r) {
        XC_MethodHook cb = new XC_MethodHook() {
            @Override protected void afterHookedMethod(MethodHookParam p) {
                try {
                    final View v = viewOf(p);
                    if (v == null) return;
                    Object a = p.args != null && p.args.length > 0 ? p.args[0] : null;
                    String s = a == null ? "" : a.toString().trim();
                    if (!isSkipText(s) && !isSkipById(v)) return;
                    scheduleClick(r, v, s, isSkipText(s) ? "文案" : "资源id", 0);
                } catch (Throwable t) { HookLog.crash(r.id, r.action, t); }
            }
        };
        hook(r, "android.widget.TextView", "setText", new String[]{"java.lang.CharSequence"}, cb);
        hook(r, "android.widget.TextView", "setText",
                new String[]{"java.lang.CharSequence", "android.widget.TextView$BufferType"}, cb);
        hook(r, "android.view.View", "setVisibility", new String[]{"int"}, new XC_MethodHook() {
            @Override protected void afterHookedMethod(MethodHookParam p) {
                try {
                    final View v = viewOf(p);
                    if (v == null || v.getId() == View.NO_ID || !isSkipById(v)) return;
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
                        // 点完顺手把开屏广告容器也隐藏，防止广告 View 还在
                        if (prefs.splashWatch()) scanOnce(r, v.getRootView(), 1);
                        return;
                    }
                    if (attempt < 3) {
                        long delay = attempt == 0 ? 200L : (attempt == 1 ? 700L : 1500L);
                        mainHandler.postDelayed(new Runnable() {
                            @Override public void run() { scheduleClick(r, v, text, from, attempt + 1); }
                        }, delay);
                    } else {
                        HookLog.failView(r.id, r.action,
                                "四级点击均失败（已重试 3 次）：该 App 可能用自绘按钮或手势回调；"
                                        + "延迟巡检会继续尝试", v);
                    }
                } catch (Throwable t) { HookLog.crash(r.id, r.action, t); }
            }
        };
        if (Looper.myLooper() == Looper.getMainLooper()) task.run();
        else mainHandler.post(task);
    }

    /** 父链点击带尺寸上限：绝不点占满屏的大容器（之前点到第 5 层父 View 误触） */
    private static String tryClick(View v) {
        if (v.isClickable() && v.performClick()) return "自身 performClick";
        String how = invokeListeners(v);
        if (how != null) return how;
        View cur = v;
        for (int i = 0; i < 3; i++) {
            Object parent = getParentQuiet(cur);
            if (!(parent instanceof View)) break;
            cur = (View) parent;
            if (isTooBig(cur)) break;
            if (cur.isClickable() && cur.performClick()) return "第" + (i + 1) + "层父 View performClick";
            String h = invokeListeners(cur);
            if (h != null) return h + "(第" + (i + 1) + "层父 View)";
        }
        if (dispatchTap(v)) return "dispatchTouchEvent 模拟点击";
        return null;
    }

    private static boolean isTooBig(View v) {
        try {
            DisplayMetrics dm = v.getResources().getDisplayMetrics();
            int w = v.getWidth() > 0 ? v.getWidth() : v.getMeasuredWidth();
            int h = v.getHeight() > 0 ? v.getHeight() : v.getMeasuredHeight();
            return w > 0 && h > 0 && (w > dm.widthPixels * 0.6f || h > dm.heightPixels * 0.5f);
        } catch (Throwable e) { return false; }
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
                    tl.onTouch(v, down); tl.onTouch(v, up);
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

    // ---------------- ★ 开屏延迟巡检 ----------------

    private void splashWatch(final Rule r) {
        if (!prefs.splashWatch()) {
            HookLog.skip(r.id, r.action, "延迟巡检开关未开启");
            return;
        }
        XC_MethodHook cb = new XC_MethodHook() {
            @Override protected void afterHookedMethod(MethodHookParam p) {
                try {
                    if (!(p.thisObject instanceof Activity)) return;
                    Activity a = (Activity) p.thisObject;
                    View root = a.getWindow() == null ? null : a.getWindow().getDecorView();
                    if (root == null) return;
                    scheduleWatch(r, root);
                } catch (Throwable t) { HookLog.crash(r.id, r.action, t); }
            }
        };
        hook(r, "android.app.Activity", "onResume", new String[0], cb);
        hook(r, "android.app.Activity", "onPostResume", new String[0], cb);
        hook(r, "android.app.Activity", "onWindowFocusChanged", new String[]{"boolean"}, cb);
    }

    private void scheduleWatch(final Rule r, final View root) {
        if (root == null) return;
        int key = System.identityHashCode(root);
        if (!watched.add(key)) return;
        long[] delays = {300L, 1000L, 2200L, 4000L};
        for (int i = 0; i < delays.length; i++) {
            final int pass = i + 1;
            mainHandler.postDelayed(new Runnable() {
                @Override public void run() {
                    try { scanOnce(r, root, pass); }
                    catch (Throwable t) { HookLog.crash(r.id, r.action, t); }
                }
            }, delays[i]);
        }
    }

    /** 遍历 View 树（限深 14 / 限节点 400），点跳过 + 隐藏广告容器 + 隐藏推广卡片 */
    private void scanOnce(Rule r, View root, int pass) {
        if (root == null) return;
        ArrayDeque<View> q = new ArrayDeque<>();
        q.add(root);
        int nodes = 0, found = 0, hid = 0;
        while (!q.isEmpty() && nodes < 400) {
            View v = q.poll();
            if (v == null) continue;
            nodes++;
            try {
                // 1) 跳过按钮
                if (v instanceof TextView) {
                    CharSequence cs = ((TextView) v).getText();
                    String txt = cs == null ? "" : cs.toString().trim();
                    if (isSkipText(txt)) {
                        int k = System.identityHashCode(v);
                        synchronized (clicked) {
                            if (!clicked.contains(k)) {
                                String how = tryClick(v);
                                if (how != null) {
                                    clicked.add(k);
                                    found++;
                                    HookLog.logView(r.id, r.action, HookLog.SUCCESS,
                                            "延迟巡检自动跳过（" + how + "）",
                                            "第" + pass + "次 / text=" + txt, v);
                                }
                            }
                        }
                    } else if (hit(txt, w("late")) && v.getVisibility() == View.VISIBLE) {
                        if (hideParentCardCounted(r, v, txt)) hid++;
                    }
                }
                // 2) 广告容器 / 广告位
                String id = v.getId() == View.NO_ID ? "" : idName(v);
                String cn = v.getClass().getName();
                if (v.getVisibility() == View.VISIBLE
                        && (hit(id, w("container")) || hit(id, w("skipId"))
                        || hit(id, w("id")) || hit(cn, w("sdk")))) {
                    if (hide(r, v, "延迟巡检隐藏广告容器", "第" + pass + "次 / id=" + id)) hid++;
                }
                // 3) 无文字跳过按钮按 id
                if (isSkipById(v)) {
                    int k = System.identityHashCode(v);
                    synchronized (clicked) {
                        if (!clicked.contains(k)) {
                            String how = tryClick(v);
                            if (how != null) {
                                clicked.add(k); found++;
                                HookLog.logView(r.id, r.action, HookLog.SUCCESS,
                                        "延迟巡检点无字跳过按钮（" + how + "）", "第" + pass + "次 / id=" + id, v);
                            }
                        }
                    }
                }
                if (v instanceof ViewGroup) {
                    ViewGroup g = (ViewGroup) v;
                    for (int i = 0; i < g.getChildCount(); i++) q.add(g.getChildAt(i));
                }
            } catch (Throwable ignored) { }
        }
        if (pass == 1 || found > 0 || hid > 0) {
            HookLog.diag(r.id, r.action, "延迟巡检第 " + pass + " 次完成",
                    "扫描 " + nodes + " 个 View / 跳过 " + found + " / 隐藏 " + hid
                            + " / 宿主=" + hostPkg);
        }
    }

    private boolean hideParentCardCounted(Rule r, View leaf, String text) {
        View cur = leaf;
        for (int i = 0; i < 3 && cur != null; i++) {
            Object parent = getParentQuiet(cur);
            if (!(parent instanceof View)) break;
            cur = (View) parent;
            if (!safeToHide(cur)) continue;
            DisplayMetrics dm = cur.getResources().getDisplayMetrics();
            int w = cur.getWidth() > 0 ? cur.getWidth() : cur.getMeasuredWidth();
            int h = cur.getHeight() > 0 ? cur.getHeight() : cur.getMeasuredHeight();
            if (w > 0 && h > 0 && w < dm.widthPixels * 0.95f && h < dm.heightPixels * 0.5f) {
                return hide(r, cur, "延迟巡检隐藏推广卡片", "text=" + text);
            }
        }
        return false;
    }

    // ---------------- 开屏容器 / URL / WebView ----------------

    private void hideSplash(final Rule r) {
        hook(r, "android.view.View", "setVisibility", new String[]{"int"}, new XC_MethodHook() {
            @Override protected void beforeHookedMethod(MethodHookParam p) {
                try {
                    View v = viewOf(p);
                    if (v == null) return;
                    String id = idName(v);
                    if (!hit(id, w("container")) && !hit(id, w("skipId"))) return;
                    hideInBefore(r, v, "隐藏开屏广告容器", "id=" + id, p);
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
                    // 主文档放行（防白屏）：WebView 当前页面地址与它相同就放过
                    try {
                        if (p.thisObject instanceof android.webkit.WebView) {
                            String cur = ((android.webkit.WebView) p.thisObject).getUrl();
                            if (cur != null && cur.equals(url)) return;
                        }
                    } catch (Throwable ignored) { }
                    if (hit(url, w("domain"))) {
                        // loadUrl/postUrl 是单纯的页面请求，不涉 App 生命周期，直接拦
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
                    boolean mainFrame = false;
                    for (Object a : p.args) {
                        if (a instanceof String) { url = (String) a; continue; }
                        if (a != null && a.getClass().getName().contains("WebResourceRequest")) {
                            try {
                                Object u = a.getClass().getMethod("getUrl").invoke(a);
                                url = String.valueOf(u);
                                mainFrame = Boolean.TRUE.equals(
                                        a.getClass().getMethod("isForMainFrame").invoke(a));
                            } catch (Throwable ignored) { }
                        }
                    }
                    if (url == null || mainFrame) return; // ★ 主文档一律放行
                    if (hit(url, w("domain"))) {
                        p.setResult(emptyResponse());
                        HookLog.success(r.id, r.action, "返回空资源拦截广告（子资源）",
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
                    if (v == null) return;
                    String cls = v.getClass().getName();
                    if (hit(cls, w("sdk"))) {
                        hideInBefore(r, v, "隐藏 SDK 悬浮广告", cls, p);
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
                    if (v == null) return;
                    if (hit(idName(v), w("feed")) || hit(v.getClass().getName(), w("feed"))) {
                        hideInBefore(r, v, "隐藏信息流广告条目", idName(v), p);
                    }
                } catch (Throwable t) { HookLog.crash(r.id, r.action, t); }
            }
        });
    }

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
                                    try { HookLog.crashNow(r.id, "uncaughtException", e, t.getName(), hostPkg); }
                                    catch (Throwable ignored) { }
                                    if (origin != null) origin.uncaughtException(t, e);
                                }
                            };
                        } catch (Throwable t) { HookLog.crash(r.id, r.action, t); }
                    }
                });
    }

    /** 只记主进程的 System.exit / halt；子进程 killProcess 是正常结束，不再误报 */
    private void exitGuard(final Rule r) {
        boolean isMain = procName == null || !procName.contains(":");
        if (!isMain) {
            HookLog.skip(r.id, r.action, "子进程不记录退出诊断");
            return;
        }
        XC_MethodHook cb = new XC_MethodHook() {
            @Override protected void beforeHookedMethod(MethodHookParam p) {
                try {
                    String arg = p.args != null && p.args.length > 0 ? String.valueOf(p.args[0]) : "-";
                    HookLog.exitNow(r.id, "主进程主动结束（区分于闪退）",
                            "调用=" + p.method + " / 参数=" + arg
                                    + " / pid=" + android.os.Process.myPid(), hostPkg);
                } catch (Throwable ignored) { }
            }
        };
        hook(r, "java.lang.System", "exit", new String[]{"int"}, cb);
        hook(r, "java.lang.Runtime", "halt", new String[]{"int"}, cb);
    }

    // ---------------- 强拦截（全部走安全护栏） ----------------

    private void strongDialog(final Rule r) {
        hook(r, "android.app.Dialog", "show", new String[0], new XC_MethodHook() {
            @Override protected void beforeHookedMethod(MethodHookParam p) {
                try {
                    if (hit(p.thisObject.getClass().getName(), w("window"))) {
                        swallow(r, p, "广告弹窗 " + p.thisObject.getClass().getName());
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
                            if (!hit(cls, w("window")) && !hit(cls, w("splash"))) return;
                            swallow(r, p, "广告 Activity 跳转 " + cls);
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
                            swallow(r, p, "广告 deeplink " + s.substring(0, Math.min(100, s.length())));
                        } catch (Throwable t) { HookLog.crash(r.id, r.action, t); }
                    }
                });
    }

    private void strongCount(final Rule r) {
        hook(r, "androidx.recyclerview.widget.RecyclerView$Adapter", "getItemCount", new String[0],
                new XC_MethodHook() {
                    @Override protected void afterHookedMethod(MethodHookParam p) {
                        try {
                            if (hit(p.thisObject.getClass().getName(), w("feed"))) {
                                if (safeStrong) return; // 只记录，不让列表空白
                                p.setResult(0);
                            }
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
                    if (v == null) return;
                    StringBuilder sb = new StringBuilder();
                    collect(v, sb);
                    if (hit(sb.toString(), w("textStrong"))) swallow(r, p, "广告 Toast " + sb.toString());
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

    /** SDK 初始化：安全护栏下绝不拦截（吞 init 会黑屏），只做一次识别统计 */
    private void applyGlobalSdk() {
        Rule r = findRule("block_sdk_init");
        if (!prefs.ruleEnabled(r) || !strong) return;
        int present = 0;
        for (String s : words.sdkHooks) {
            String[] parts = s.split("#", 2);
            if (parts.length < 2) continue;
            try {
                XposedHelpers.findClass(parts[0], cl);
                present++;
            } catch (Throwable ignored) { }
        }
        if (present > 0) {
            HookLog.diag(r.id, r.action,
                    safeStrong ? "检测到 " + present + " 个广告 SDK，安全护栏生效：只记录，不拦截初始化"
                            : "检测到 " + present + " 个广告 SDK（高风险模式）",
                    "拦截 SDK 初始化会让 App 等回调超时 → 黑屏 / 久久进不去；"
                            + "已改为隐藏广告 View + 自动点跳过");
        }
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
                    // 安全护栏：自定义拦截同样不吞调用
                }
            });
        }
    }

    private static Rule findRule(String id) {
        for (Rule r : AdRules.all()) if (r.id.equals(id)) return r;
        return AdRules.all().get(0);
    }
}
