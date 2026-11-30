package com.yuanbao.adcleaner.core;

import android.content.ContentValues;
import android.content.Context;

import org.json.JSONObject;

import java.io.File;
import java.io.FileOutputStream;
import java.io.OutputStreamWriter;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/**
 * 拦截日志 v3.0.0。
 * 每条记录：时间 / 包名 / 应用名 / 规则 / 动作 / 结果 / 原因 / 详情。
 * 结果四类：success 拦截成功、fail 尝试拦截但失败、skip 主动跳过、crash 异常（含堆栈摘要）。
 * 双通道：root 全局 JSONL（首选）/ ContentProvider insert（无 root 兜底）。
 */
public final class HookLog {

    public static final String SUCCESS = "success";
    public static final String FAIL = "fail";
    public static final String SKIP = "skip";
    public static final String CRASH = "crash";

    private static final String GLOBAL_LOG = ConfigBridge.GLOBAL_DIR + "/logs.jsonl";
    private static final long MAX_BYTES = 2L * 1024 * 1024;
    private static final Map<String, Long> throttle = new HashMap<>();
    private static final SimpleDateFormat FMT =
            new SimpleDateFormat("MM-dd HH:mm:ss.SSS", Locale.getDefault());

    private static String pkg = "";
    private static String appName = "";
    private static boolean debug = false;

    private HookLog() { }

    public static void init(String packageName, String label, boolean debugLog) {
        pkg = packageName == null ? "" : packageName;
        appName = label == null ? pkg : label;
        debug = debugLog;
        L.setDebug(debugLog);
    }

    /** 同一规则 3 秒内只记一条，避免刷屏 */
    private static boolean throttled(String rule, String result) {
        String key = rule + "|" + result;
        long now = System.currentTimeMillis();
        Long last = throttle.get(key);
        if (last != null && now - last < 3000 && !CRASH.equals(result)) return true;
        throttle.put(key, now);
        return false;
    }

    public static void log(String rule, String action, String result, String reason, String detail) {
        if (throttled(rule, result)) return;
        try {
            JSONObject j = new JSONObject();
            j.put("time", FMT.format(new Date()));
            j.put("ts", System.currentTimeMillis());
            j.put("pkg", pkg);
            j.put("app", appName);
            j.put("rule", rule);
            j.put("action", action);
            j.put("result", result);
            j.put("reason", reason == null ? "" : reason);
            j.put("detail", detail == null ? "" : detail);
            String line = j.toString() + "\n";

            if (!appendGlobal(line)) {
                ContentValues cv = new ContentValues();
                cv.put("line", line);
                ConfigBridge.insertLog(currentContext(), cv);
            }
            if (debug || CRASH.equals(result)) {
                L.d("[LOG][" + result + "] " + pkg + " " + rule + " -> " + reason);
            }
        } catch (Throwable ignored) { }
    }

    public static void success(String rule, String action, String reason, String detail) {
        log(rule, action, SUCCESS, reason, detail);
    }

    public static void fail(String rule, String action, String reason) {
        log(rule, action, FAIL, reason, "");
    }

    public static void skip(String rule, String action, String reason) {
        log(rule, action, SKIP, reason, "");
    }

    public static void crash(String rule, String action, Throwable t) {
        StringBuilder sb = new StringBuilder();
        sb.append(t == null ? "unknown" : t.getClass().getName()).append(": ")
                .append(t == null ? "" : String.valueOf(t.getMessage()));
        if (t != null) {
            StackTraceElement[] st = t.getStackTrace();
            for (int i = 0; i < Math.min(4, st.length); i++) sb.append(" | ").append(st[i].toString());
        }
        log(rule, action, CRASH, "Hook 执行异常（已兜底，不影响目标 App）", sb.toString());
    }

    private static boolean appendGlobal(String line) {
        try {
            File f = new File(GLOBAL_LOG);
            File dir = f.getParentFile();
            if (dir != null && !dir.exists() && !dir.mkdirs()) return false;
            if (f.exists() && f.length() > MAX_BYTES) {
                File bak = new File(GLOBAL_LOG + ".old");
                if (bak.exists()) bak.delete();
                f.renameTo(bak);
                f = new File(GLOBAL_LOG);
            }
            FileOutputStream fos = new FileOutputStream(f, true);
            OutputStreamWriter w = new OutputStreamWriter(fos, StandardCharsets.UTF_8);
            w.write(line);
            w.flush();
            w.close();
            f.setReadable(true, false);
            return true;
        } catch (Throwable e) { return false; }
    }

    /** 不依赖 Xposed 类，反射拿当前进程 Application */
    private static Context currentContext() {
        try {
            Class<?> at = Class.forName("android.app.ActivityThread");
            Method m = at.getDeclaredMethod("currentApplication");
            m.setAccessible(true);
            return (Context) m.invoke(null);
        } catch (Throwable e) { return null; }
    }

    /** 供 UI 侧读取的日志文件路径（优先全局） */
    public static File globalLogFile() { return new File(GLOBAL_LOG); }
}
