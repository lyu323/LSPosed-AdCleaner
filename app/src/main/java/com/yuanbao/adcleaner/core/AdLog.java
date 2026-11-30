package com.yuanbao.adcleaner.core;

import android.content.ContentValues;
import android.content.Context;
import android.net.Uri;

import com.yuanbao.adcleaner.BuildConfig;

/** Hook 侧日志：运行在目标 App 进程，通过模块 App 的 ContentProvider 落盘 */
public final class AdLog {

    public static final String OK = "成功";
    public static final String FAIL = "失败";
    public static final String SKIP = "跳过";
    public static final String CRASH = "闪退";

    public static final String AUTHORITY = BuildConfig.MODULE_PACKAGE + ".logs";
    public static final String URI = "content://" + AUTHORITY + "/insert";
    /** 简单校验串，防止别的 App 往日志里灌数据 */
    public static final String TOKEN = "adcleaner-log-v22";

    private AdLog() { }

    public static void i(String pkg, String rule, String result, String reason) {
        try {
            Context ctx = RuleEngine.appContext();
            if (ctx == null) return;
            ContentValues v = new ContentValues();
            v.put("sig", TOKEN);
            v.put("time", System.currentTimeMillis());
            v.put("pkg", pkg == null ? "-" : pkg);
            v.put("app", appName(ctx, pkg));
            v.put("rule", rule == null ? "-" : rule);
            v.put("result", result == null ? "-" : result);
            v.put("reason", reason == null ? "-" : reason);
            ctx.getContentResolver().insert(Uri.parse(URI), v);
        } catch (Throwable ignored) {
            // 日志永远不能影响目标 App
        }
    }

    private static String appName(Context ctx, String pkg) {
        try {
            if (pkg == null || ctx.getPackageName().equals(pkg)) {
                return String.valueOf(ctx.getApplicationInfo().loadLabel(ctx.getPackageManager()));
            }
            return String.valueOf(ctx.getPackageManager()
                    .getApplicationLabel(ctx.getPackageManager()
                            .getApplicationInfo(pkg, 0)));
        } catch (Throwable t) { return pkg == null ? "-" : pkg; }
    }

    /** 包装而非替换默认 UEH：记录后原样交给系统，绝不吞掉崩溃 */
    public static void installCrashHandler(final String pkg) {
        try {
            final Thread.UncaughtExceptionHandler old = Thread.getDefaultUncaughtExceptionHandler();
            if (old != null && old.getClass().getName().contains("AdCleaner")) return;
            Thread.setDefaultUncaughtExceptionHandler(new Thread.UncaughtExceptionHandler() {
                @Override public void uncaughtException(Thread t, Throwable e) {
                    try {
                        StringBuilder sb = new StringBuilder();
                        sb.append(e.getClass().getName()).append(": ")
                                .append(String.valueOf(e.getMessage())).append('\n');
                        StackTraceElement[] st = e.getStackTrace();
                        for (int i = 0; i < Math.min(st.length, 8); i++) sb.append("  ").append(st[i]).append('\n');
                        if (e.getCause() != null) sb.append("cause: ").append(e.getCause());
                        i(pkg, "未捕获异常", CRASH, sb.toString());
                    } catch (Throwable ignored) { }
                    if (old != null) old.uncaughtException(t, e);
                }
            });
        } catch (Throwable ignored) { }
    }
}
