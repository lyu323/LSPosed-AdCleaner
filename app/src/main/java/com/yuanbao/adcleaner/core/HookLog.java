package com.yuanbao.adcleaner.core;

import android.app.ActivityManager;
import android.content.ContentValues;
import android.content.Context;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.os.Process;
import android.view.View;

import org.json.JSONObject;

import java.io.File;
import java.io.FileOutputStream;
import java.io.OutputStreamWriter;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import de.robv.android.xposed.XposedBridge;

/**
 * 拦截日志 v3.1.0 —— 修复「日志全是 Android System WebView / 闪退没日志」。
 *
 * 之前的致命问题：用静态变量 pkg/appName 记录归属，LSPosed 在 WebView
 * 沙箱进程里回调 handleLoadPackage 后把它覆盖成 com.google.android.webview，
 * 于是腾讯视频界面里命中的 View 全被记到 WebView 名下（用户看到的「去广告 /
 * 看1个广告即可畅享VIP」明明是 qqlive 的文案）。
 *
 * 现在每条日志动态解析四个身份：
 *   inject = LSPosed 注入的包（lp.packageName）
 *   host   = 命中 View 的 Context 包名（真实宿主，UI 优先显示这个）
 *   fg     = 当前前台应用
 *   proc/pid = 进程名与 pid
 * 并按 host 解析应用名；UI 里显示的「应用名 / 包名」就是用户真正关心的那个。
 *
 * 另外：
 *  - 崩溃写独立小文件 + FileDescriptor.sync()，不再因 JSONL 轮转/未 flush 丢失
 *  - 进程 alive 心跳：上次未正常结束会补一条「疑似异常退出」日志
 *  - 失败 / 闪退不限流，跳过类限流 10s，避免刷屏也避免漏关键日志
 */
public final class HookLog {

    public static final String SUCCESS = "success";
    public static final String FAIL = "fail";
    public static final String SKIP = "skip";
    public static final String CRASH = "crash";
    public static final String DIAG = "diag";

    private static final String GLOBAL_LOG = ConfigBridge.GLOBAL_DIR + "/logs.jsonl";
    private static final String CRASH_DIR = ConfigBridge.GLOBAL_DIR + "/crash";
    private static final String ALIVE_DIR = ConfigBridge.GLOBAL_DIR + "/alive";
    private static final long MAX_BYTES = 4L * 1024 * 1024;
    private static final Map<String, Long> throttle = new ConcurrentHashMap<>();
    private static final SimpleDateFormat FMT =
            new SimpleDateFormat("MM-dd HH:mm:ss.SSS", Locale.getDefault());

    private static volatile String injectPkg = "";
    private static volatile String injectApp = "";
    private static volatile String procName = "";
    private static volatile boolean debug = false;
    private static volatile int myPid = -1;

    private HookLog() { }

    public static void init(String packageName, String label, String process, boolean debugLog) {
        injectPkg = packageName == null ? "" : packageName;
        injectApp = label == null ? injectPkg : label;
        procName = process == null ? injectPkg : process;
        debug = debugLog;
        myPid = Process.myPid();
        L.setDebug(debugLog);
        ConfigBridge.createGlobalDir();
    }

    public static String injectPkg() { return injectPkg; }

    // ---------------- 身份解析 ----------------

    private static final class Identity {
        String showPkg, app, host, fg;
    }

    private static Identity resolve(View v) {
        Identity id = new Identity();
        Context ctx = null;
        try { if (v != null) ctx = v.getContext(); } catch (Throwable ignored) { }
        if (ctx == null) ctx = currentApplication();
        if (ctx != null) {
            try { id.host = ctx.getPackageName(); } catch (Throwable ignored) { }
            id.fg = foregroundPackage(ctx);
        }
        if (empty(id.host)) id.host = injectPkg;
        id.showPkg = id.host;
        if (empty(id.showPkg)) id.showPkg = injectPkg;
        id.app = appLabel(ctx, id.showPkg);
        if (empty(id.app) || id.app.equals(id.showPkg)) id.app = injectApp;
        if (empty(id.fg)) id.fg = injectPkg;
        return id;
    }

    private static boolean empty(String s) { return s == null || s.trim().isEmpty(); }

    private static String foregroundPackage(Context ctx) {
        try {
            ActivityManager am = (ActivityManager) ctx.getSystemService(Context.ACTIVITY_SERVICE);
            if (am != null) {
                List<ActivityManager.RunningAppProcessInfo> list = am.getRunningAppProcesses();
                if (list != null) {
                    for (ActivityManager.RunningAppProcessInfo p : list) {
                        if (p.importance == ActivityManager.RunningAppProcessInfo.IMPORTANCE_FOREGROUND
                                && p.pkgList != null && p.pkgList.length > 0) {
                            return p.pkgList[0];
                        }
                    }
                    // 退而求其次：找自己进程
                    for (ActivityManager.RunningAppProcessInfo p : list) {
                        if (p.pid == myPid && p.pkgList != null && p.pkgList.length > 0) return p.pkgList[0];
                    }
                }
            }
        } catch (Throwable ignored) { }
        try {
            ActivityManager am = (ActivityManager) ctx.getSystemService(Context.ACTIVITY_SERVICE);
            List<ActivityManager.RunningTaskInfo> tasks = am.getRunningTasks(1);
            if (tasks != null && !tasks.isEmpty() && tasks.get(0).topActivity != null) {
                return tasks.get(0).topActivity.getPackageName();
            }
        } catch (Throwable ignored) { }
        return injectPkg;
    }

    private static String appLabel(Context ctx, String pkg) {
        try {
            PackageManager pm = ctx != null ? ctx.getPackageManager() : null;
            if (pm == null) {
                Context app = currentApplication();
                if (app != null) pm = app.getPackageManager();
            }
            if (pm != null) {
                ApplicationInfo ai = pm.getApplicationInfo(pkg, 0);
                CharSequence s = pm.getApplicationLabel(ai);
                if (s != null && s.length() > 0) return s.toString();
            }
        } catch (Throwable ignored) { }
        return "";
    }

    private static Context currentApplication() {
        try {
            Class<?> at = Class.forName("android.app.ActivityThread");
            Method m = at.getDeclaredMethod("currentApplication");
            m.setAccessible(true);
            return (Context) m.invoke(null);
        } catch (Throwable e) { return null; }
    }

    // ---------------- 限流 ----------------

    private static boolean throttled(String key, String result) {
        if (CRASH.equals(result) || FAIL.equals(result)) return false;
        long now = System.currentTimeMillis();
        long window = SKIP.equals(result) ? 10000L : 2500L;
        Long last = throttle.get(key);
        if (last != null && now - last < window) return true;
        throttle.put(key, now);
        return false;
    }

    // ---------------- 日志入口 ----------------

    public static void log(String rule, String action, String result, String reason, String detail) {
        logView(rule, action, result, reason, detail, null);
    }

    /** 带 View 的日志：能拿到真实宿主包名，UI 显示的就是用户应用而不是 WebView */
    public static void logView(String rule, String action, String result,
                               String reason, String detail, View v) {
        Identity id;
        try { id = resolve(v); } catch (Throwable t) { return; }
        String key = id.showPkg + "|" + rule + "|" + result;
        if (throttled(key, result)) return;
        write(rule, action, result, reason, detail, id);
    }

    public static void success(String rule, String action, String reason, String detail) {
        log(rule, action, SUCCESS, reason, detail);
    }

    public static void successView(String rule, String action, String reason, String detail, View v) {
        logView(rule, action, SUCCESS, reason, detail, v);
    }

    public static void fail(String rule, String action, String reason) {
        log(rule, action, FAIL, reason, "");
    }

    public static void failView(String rule, String action, String reason, View v) {
        logView(rule, action, FAIL, reason, "", v);
    }

    public static void skip(String rule, String action, String reason) {
        log(rule, action, SKIP, reason, "");
    }

    /** Hook 自身异常：绝不影响目标 App */
    public static void crash(String rule, String action, Throwable t) {
        log(rule, action, CRASH, "Hook 执行异常（已兜底，不影响目标 App）", stack(t));
    }

    /** 目标 App 真实崩溃：主动 UEH 调用，走最高可靠通道 */
    public static void crashNow(String rule, String action, Throwable t, String threadName, String pkg) {
        String detail = "thread=" + threadName + " / " + stack(t);
        Identity id = new Identity();
        id.showPkg = empty(pkg) ? injectPkg : pkg;
        id.host = id.showPkg;
        id.fg = id.showPkg;
        id.app = appLabel(currentApplication(), id.showPkg);
        if (empty(id.app)) id.app = injectApp;
        write(rule, action, CRASH, "目标 App 发生未捕获异常（真实闪退）", detail, id);
        writeCrashFile(rule, action, "未捕获异常", detail, id);
        try { XposedBridge.log("[AdCleaner][CRASH] " + id.showPkg + " " + detail); }
        catch (Throwable ignored) { }
    }

    /** 进程被主动结束（killProcess / System.exit）也记一条，不吞调用 */
    public static void exitNow(String rule, String how, String detail, String pkg) {
        Identity id = new Identity();
        id.showPkg = empty(pkg) ? injectPkg : pkg;
        id.host = id.showPkg; id.fg = id.showPkg;
        id.app = injectApp;
        write(rule, "exit_guard", DIAG, how, detail, id);
    }

    private static String stack(Throwable t) {
        StringBuilder sb = new StringBuilder();
        sb.append(t == null ? "unknown" : t.getClass().getName()).append(": ")
                .append(t == null ? "" : String.valueOf(t.getMessage()));
        if (t != null) {
            StackTraceElement[] st = t.getStackTrace();
            for (int i = 0; i < Math.min(10, st.length); i++) sb.append(" | ").append(st[i].toString());
            if (t.getCause() != null && t.getCause() != t) {
                sb.append(" | cause=").append(t.getCause().getClass().getName())
                        .append(":").append(String.valueOf(t.getCause().getMessage()));
            }
        }
        return sb.toString();
    }

    // ---------------- 落盘 ----------------

    private static void write(String rule, String action, String result,
                              String reason, String detail, Identity id) {
        try {
            JSONObject j = new JSONObject();
            j.put("time", FMT.format(new Date()));
            j.put("ts", System.currentTimeMillis());
            j.put("pkg", id.showPkg);
            j.put("app", id.app);
            j.put("inject", injectPkg);
            j.put("host", id.host);
            j.put("fg", id.fg);
            j.put("proc", procName);
            j.put("pid", myPid);
            j.put("rule", rule);
            j.put("action", action);
            j.put("result", result);
            j.put("reason", reason == null ? "" : reason);
            j.put("detail", detail == null ? "" : detail);
            String line = j.toString() + "\n";

            boolean ok = appendGlobal(line);
            if (!ok) {
                ContentValues cv = new ContentValues();
                cv.put("line", line);
                ConfigBridge.insertLog(currentApplication(), cv);
            }
            if (debug || CRASH.equals(result) || FAIL.equals(result)) {
                try { XposedBridge.log("[AdCleaner][" + result + "] " + id.showPkg
                        + " " + rule + " -> " + reason); } catch (Throwable ignored) { }
            }
        } catch (Throwable ignored) { }
    }

    private static boolean appendGlobal(String line) {
        try {
            File f = new File(GLOBAL_LOG);
            File dir = f.getParentFile();
            if (dir != null && !dir.exists() && !dir.mkdirs()) return false;
            if (f.exists() && f.length() > MAX_BYTES) rotate(f);
            FileOutputStream fos = new FileOutputStream(f, true);
            OutputStreamWriter w = new OutputStreamWriter(fos, StandardCharsets.UTF_8);
            w.write(line);
            w.flush();
            w.close();
            try { fos.getFD().sync(); } catch (Throwable ignored) { }
            f.setReadable(true, false);
            return true;
        } catch (Throwable e) { return false; }
    }

    private static void rotate(File f) {
        try {
            File old = new File(GLOBAL_LOG + ".old");
            if (old.exists()) old.delete();
            f.renameTo(old);
            if (old.exists()) old.setReadable(true, false);
        } catch (Throwable ignored) { }
    }

    /** 崩溃独立文件：即使 JSONL 轮转/损坏也不会丢，且强制 sync */
    private static void writeCrashFile(String rule, String action, String reason, String detail, Identity id) {
        try {
            File dir = new File(CRASH_DIR);
            if (!dir.exists() && !dir.mkdirs()) return;
            String name = System.currentTimeMillis() + "_" + myPid + "_"
                    + id.showPkg.replaceAll("[^A-Za-z0-9._-]", "_") + ".log";
            File f = new File(dir, name);
            FileOutputStream fos = new FileOutputStream(f, false);
            OutputStreamWriter w = new OutputStreamWriter(fos, StandardCharsets.UTF_8);
            w.write("轻净 · 广告精简 闪退记录\n");
            w.write("时间: " + FMT.format(new Date()) + "\n");
            w.write("应用: " + id.app + " (" + id.showPkg + ")\n");
            w.write("注入包: " + injectPkg + "\n");
            w.write("进程: " + procName + " / pid=" + myPid + "\n");
            w.write("规则: " + rule + " / " + action + "\n");
            w.write("原因: " + reason + "\n\n");
            w.write(detail + "\n");
            w.flush();
            w.close();
            try { fos.getFD().sync(); } catch (Throwable ignored) { }
            f.setReadable(true, false);
            // 只保留最近 30 个崩溃文件
            File[] fs = dir.listFiles();
            if (fs != null && fs.length > 30) {
                java.util.Arrays.sort(fs, (a, b) -> Long.compare(a.lastModified(), b.lastModified()));
                for (int i = 0; i < fs.length - 30; i++) fs[i].delete();
            }
        } catch (Throwable ignored) { }
    }

    // ---------------- 进程存活心跳 ----------------

    /** 每次注入写 alive 标记；下次启动若发现上次没正常结束，补一条疑似异常退出日志 */
    public static void checkLastExit() {
        try {
            File dir = new File(ALIVE_DIR);
            if (!dir.exists() && !dir.mkdirs()) return;
            File mark = new File(dir, injectPkg.replaceAll("[^A-Za-z0-9._-]", "_") + ".mark");
            if (mark.exists() && mark.canRead()) {
                byte[] b = new byte[(int) mark.length()];
                java.io.FileInputStream in = new java.io.FileInputStream(mark);
                int off = 0, n;
                while (off < b.length && (n = in.read(b, off, b.length - off)) > 0) off += n;
                in.close();
                String s = new String(b, StandardCharsets.UTF_8).trim();
                String[] p = s.split("\\|");
                int lastPid = p.length > 0 ? parseInt(p[0], -1) : -1;
                long lastTs = p.length > 1 ? parseLong(p[1], 0L) : 0L;
                long ago = System.currentTimeMillis() - lastTs;
                if (lastPid != myPid && lastTs > 0 && ago < 10L * 60 * 1000) {
                    Identity id = new Identity();
                    id.showPkg = injectPkg; id.host = injectPkg; id.fg = injectPkg; id.app = injectApp;
                    write("crash_guard", "process_exit", DIAG,
                            "上次进程未正常结束（可能是闪退 / native 崩溃 / 系统回收，也可能是手动强停）",
                            "上次 pid=" + lastPid + " / 距今 " + (ago / 1000) + "s / 当前 pid=" + myPid,
                            id);
                }
            }
            FileOutputStream fos = new FileOutputStream(mark, false);
            fos.write((myPid + "|" + System.currentTimeMillis() + "|" + procName)
                    .getBytes(StandardCharsets.UTF_8));
            fos.flush();
            fos.close();
            try { fos.getFD().sync(); } catch (Throwable ignored) { }
            mark.setReadable(true, false);
        } catch (Throwable ignored) { }
    }

    private static int parseInt(String s, int d) { try { return Integer.parseInt(s); } catch (Throwable e) { return d; } }
    private static long parseLong(String s, long d) { try { return Long.parseLong(s); } catch (Throwable e) { return d; } }

    // ---------------- UI 侧读取 ----------------

    public static File globalLogFile() { return new File(GLOBAL_LOG); }
    public static File rotatedLogFile() { return new File(GLOBAL_LOG + ".old"); }
    public static File crashDir() { return new File(CRASH_DIR); }
}
