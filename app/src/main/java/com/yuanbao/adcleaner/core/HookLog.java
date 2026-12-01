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
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.LinkedBlockingQueue;

import de.robv.android.xposed.XposedBridge;

/**
 * 拦截日志 v3.2.0
 *
 * v3.2.0 关键性能修复：之前每条日志都在 Hook 回调（主线程）里
 *   new FileOutputStream → write → close → getFD().sync()
 * 一次 fsync 在主线程就是几十毫秒；启动期几十条「规则已装载 / 方法不存在」
 * 叠加起来就是用户说的「久久进不去 App」。现在改为单后台线程批量合并写入，
 * 只有 CRASH 才 force sync，主线程只做一次队列 offer（微秒级）。
 *
 * 另外修正限流键：之前 key=pkg|rule|result，导致同一进程的
 * 「模块已注入」与「规则装载完成」互相吞掉（作用域诊断因此显示错）。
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
    private static final String CRASH_PREFIX = "!CR!";
    private static final LinkedBlockingQueue<String> QUEUE = new LinkedBlockingQueue<>(2048);
    private static final Map<String, Long> throttle = new ConcurrentHashMap<>();
    private static final SimpleDateFormat FMT =
            new SimpleDateFormat("MM-dd HH:mm:ss.SSS", Locale.getDefault());

    private static volatile String injectPkg = "";
    private static volatile String injectApp = "";
    private static volatile String procName = "";
    private static volatile boolean debug = false;
    private static volatile boolean inited = false;
    private static volatile boolean writerStarted = false;
    private static int myPid = -1;

    private HookLog() { }

    public static synchronized void init(String packageName, String label, String process, boolean debugLog) {
        if (inited) return; // 一个进程只认第一次，杜绝被 WebView 寄生回调覆盖
        injectPkg = packageName == null ? "" : packageName;
        injectApp = label == null ? injectPkg : label;
        procName = process == null ? injectPkg : process;
        debug = debugLog;
        myPid = Process.myPid();
        inited = true;
        L.setDebug(debugLog);
        ConfigBridge.createGlobalDir();
        startWriter();
    }

    public static String injectPkg() { return injectPkg; }
    public static String procName() { return procName; }

    // ---------------- 异步批量写入 ----------------

    private static synchronized void startWriter() {
        if (writerStarted) return;
        writerStarted = true;
        Thread t = new Thread(() -> {
            while (true) {
                try {
                    String first = QUEUE.take();
                    List<String> batch = new ArrayList<>(64);
                    batch.add(first);
                    QUEUE.drainTo(batch, 63);
                    boolean forceSync = false;
                    for (String s : batch) if (s.startsWith(CRASH_PREFIX)) { forceSync = true; break; }
                    appendBatch(batch, forceSync);
                    Thread.sleep(100); // 合并相邻日志，避免频繁开关文件
                } catch (Throwable ignored) { }
            }
        }, "AdCleaner-LogWriter");
        t.setDaemon(true);
        t.start();
    }

    private static void appendBatch(List<String> batch, boolean forceSync) {
        FileOutputStream fos = null;
        try {
            File f = new File(GLOBAL_LOG);
            File dir = f.getParentFile();
            if (dir != null && !dir.exists() && !dir.mkdirs()) return;
            if (f.exists() && f.length() > MAX_BYTES) rotate(f);
            fos = new FileOutputStream(f, true);
            OutputStreamWriter w = new OutputStreamWriter(fos, StandardCharsets.UTF_8);
            for (String raw : batch) {
                String s = raw.startsWith(CRASH_PREFIX) ? raw.substring(CRASH_PREFIX.length()) : raw;
                w.write(s);
            }
            w.flush();
            if (forceSync) { try { fos.getFD().sync(); } catch (Throwable ignored) { } }
            w.close();
            f.setReadable(true, false);
        } catch (Throwable ignored) {
            // 全局目录不可写时退 ContentProvider，只兜底崩溃，避免刷屏
            for (String raw : batch) {
                if (!raw.startsWith(CRASH_PREFIX)) continue;
                try {
                    ContentValues cv = new ContentValues();
                    cv.put("line", raw.substring(CRASH_PREFIX.length()));
                    ConfigBridge.insertLog(currentApplication(), cv);
                } catch (Throwable ignored2) { }
            }
        } finally {
            if (fos != null) try { fos.close(); } catch (Throwable ignored) { }
        }
    }

    private static void directWrite(String line) {
        try {
            File f = new File(GLOBAL_LOG);
            FileOutputStream fos = new FileOutputStream(f, true);
            OutputStreamWriter w = new OutputStreamWriter(fos, StandardCharsets.UTF_8);
            w.write(line); w.flush();
            try { fos.getFD().sync(); } catch (Throwable ignored) { }
            w.close();
            f.setReadable(true, false);
        } catch (Throwable ignored) { }
    }

    private static void rotate(File f) {
        try {
            File old = new File(GLOBAL_LOG + ".old");
            if (old.exists()) old.delete();
            f.renameTo(old);
            if (old.exists()) old.setReadable(true, false);
        } catch (Throwable ignored) { }
    }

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
        if (empty(id.host)) id.host = hostFromProcess();
        id.showPkg = id.host;
        if (empty(id.showPkg)) id.showPkg = injectPkg;
        id.app = appLabel(ctx, id.showPkg);
        if (empty(id.app) || id.app.equals(id.showPkg)) id.app = injectApp;
        if (empty(id.fg)) id.fg = id.showPkg;
        return id;
    }

    /** 从进程名反推真实宿主包（WebView 寄生回调里 lp.packageName 是假的） */
    public static String hostFromProcess() {
        String p = procName;
        if (!empty(p)) {
            int i = p.indexOf(':');
            return i > 0 ? p.substring(0, i) : p;
        }
        return injectPkg;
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
                                && p.pkgList != null && p.pkgList.length > 0) return p.pkgList[0];
                    }
                    for (ActivityManager.RunningAppProcessInfo p : list) {
                        if (p.pid == myPid && p.pkgList != null && p.pkgList.length > 0) return p.pkgList[0];
                    }
                }
            }
        } catch (Throwable ignored) { }
        return hostFromProcess();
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

    private static boolean throttled(String key, String result, String rule) {
        if (CRASH.equals(result) || FAIL.equals(result) || DIAG.equals(result)) return false;
        if ("engine".equals(rule)) return false; // 引擎状态永不被吞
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

    public static void logView(String rule, String action, String result,
                               String reason, String detail, View v) {
        Identity id;
        try { id = resolve(v); } catch (Throwable t) { return; }
        String key = id.showPkg + "|" + rule + "|" + action + "|" + result;
        if (throttled(key, result, rule)) return;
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

    public static void diag(String rule, String action, String reason, String detail) {
        log(rule, action, DIAG, reason, detail);
    }

    public static void crash(String rule, String action, Throwable t) {
        log(rule, action, CRASH, "Hook 执行异常（已兜底，不影响目标 App）", stack(t));
    }

    public static void crashNow(String rule, String action, Throwable t, String threadName, String pkg) {
        String detail = "thread=" + threadName + " / " + stack(t);
        Identity id = new Identity();
        id.showPkg = empty(pkg) ? hostFromProcess() : pkg;
        id.host = id.showPkg; id.fg = id.showPkg;
        id.app = appLabel(currentApplication(), id.showPkg);
        if (empty(id.app)) id.app = injectApp;
        write(rule, action, CRASH, "目标 App 发生未捕获异常（真实闪退）", detail, id);
        writeCrashFile(rule, action, "未捕获异常", detail, id);
        try { XposedBridge.log("[AdCleaner][CRASH] " + id.showPkg + " " + detail); }
        catch (Throwable ignored) { }
    }

    public static void exitNow(String rule, String how, String detail, String pkg) {
        Identity id = new Identity();
        id.showPkg = empty(pkg) ? hostFromProcess() : pkg;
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

            if (CRASH.equals(result)) {
                if (!QUEUE.offer(CRASH_PREFIX + line)) directWrite(line);
            } else {
                QUEUE.offer(line);
            }
            if (debug || CRASH.equals(result)) {
                try { XposedBridge.log("[AdCleaner][" + result + "] " + id.showPkg
                        + " " + rule + " -> " + reason); } catch (Throwable ignored) { }
            }
        } catch (Throwable ignored) { }
    }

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
            File[] fs = dir.listFiles();
            if (fs != null && fs.length > 30) {
                Arrays.sort(fs, (a, b) -> Long.compare(a.lastModified(), b.lastModified()));
                for (int i = 0; i < fs.length - 30; i++) fs[i].delete();
            }
        } catch (Throwable ignored) { }
    }

    // ---------------- 进程存活心跳 ----------------

    public static void checkLastExit() {
        try {
            File dir = new File(ALIVE_DIR);
            if (!dir.exists() && !dir.mkdirs()) return;
            File mark = new File(dir, hostFromProcess().replaceAll("[^A-Za-z0-9._-]", "_") + ".mark");
            if (mark.exists() && mark.canRead()) {
                byte[] b = new byte[(int) mark.length()];
                java.io.FileInputStream in = new java.io.FileInputStream(mark);
                int off = 0, n;
                while (off < b.length && (n = in.read(b, off, b.length - off)) > 0) off += n;
                in.close();
                String[] p = new String(b, StandardCharsets.UTF_8).trim().split("\\|");
                int lastPid = p.length > 0 ? parseInt(p[0], -1) : -1;
                long lastTs = p.length > 1 ? parseLong(p[1], 0L) : 0L;
                long ago = System.currentTimeMillis() - lastTs;
                if (lastPid != myPid && lastTs > 0 && ago < 10L * 60 * 1000) {
                    Identity id = new Identity();
                    id.showPkg = hostFromProcess(); id.host = id.showPkg;
                    id.fg = id.showPkg; id.app = injectApp;
                    write("crash_guard", "process_exit", DIAG,
                            "上次进程未正常结束（可能是闪退 / native 崩溃 / 系统回收，也可能是手动强停）",
                            "上次 pid=" + lastPid + " / 距今 " + (ago / 1000) + "s / 当前 pid=" + myPid, id);
                }
            }
            FileOutputStream fos = new FileOutputStream(mark, false);
            fos.write((myPid + "|" + System.currentTimeMillis() + "|" + procName)
                    .getBytes(StandardCharsets.UTF_8));
            fos.flush(); fos.close();
            try { fos.getFD().sync(); } catch (Throwable ignored) { }
            mark.setReadable(true, false);
        } catch (Throwable ignored) { }
    }

    private static int parseInt(String s, int d) { try { return Integer.parseInt(s); } catch (Throwable e) { return d; } }
    private static long parseLong(String s, long d) { try { return Long.parseLong(s); } catch (Throwable e) { return d; } }

    public static File globalLogFile() { return new File(GLOBAL_LOG); }
    public static File rotatedLogFile() { return new File(GLOBAL_LOG + ".old"); }
    public static File crashDir() { return new File(CRASH_DIR); }
}
