package com.yuanbao.adcleaner.core;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/**
 * 规则表 v3.1.0（19 条）
 *
 * v3.1.0 变更：
 *  - filter_ad_text 收紧为「强特征命中 + 按钮文案白名单」，不再误清「去广告 / 点击查看详情」
 *  - auto_skip_splash 增强：父链点击 / 反射 listener / 触摸模拟 / 失败重试 / 无字按钮按 id 识别
 *  - 新增 hide_splash_ad（开屏广告容器整块隐藏，安全）
 *  - 新增 block_ad_deeplink（广告跳转 deeplink，强拦截默认关）
 *  - 新增 exit_guard（记录进程被主动结束，不吞调用）
 */
public final class AdRules {

    private static final List<Rule> RULES = Collections.unmodifiableList(Arrays.asList(
            new Rule("hide_ad_views", "隐藏广告位", "按资源 id / 类名识别广告位并隐藏；带主容器白名单，绝不隐藏大布局",
                    "HIDE_VIEW", "android.view.View", "setVisibility", new String[]{"int"}, null, true),

            new Rule("skip_ad_attach", "隐藏挂载中的广告位", "addView 阶段把命中的子 View 设为 GONE，照常挂载不破坏 View 树",
                    "SKIP_ATTACH", "android.view.ViewGroup", "addView", new String[]{"android.view.View"}, null, true),

            new Rule("filter_ad_text", "清理广告文案（已收紧）", "只有明确推广句才清理；「去广告 / 跳过 / 关闭 / VIP」等按钮文案一律保护，避免误清导致空白与闪退",
                    "FILTER_TEXT", "android.widget.TextView", "setText", new String[]{"java.lang.CharSequence"}, null, true),

            new Rule("auto_skip_splash", "★ 自动跳过开屏广告", "识别跳过 / 倒计时 / 无字按钮，自动点击：自身→父链→反射 listener→触摸模拟，失败自动重试 3 次",
                    "AUTO_SKIP", "android.widget.TextView", "setText", new String[]{"java.lang.CharSequence"}, null, true),

            new Rule("hide_splash_ad", "★ 隐藏开屏广告容器", "开屏页里命中广告特征的整块容器直接 GONE（只动子 View，不动根布局）",
                    "HIDE_SPLASH", "android.view.View", "setVisibility", new String[]{"int"}, null, true),

            new Rule("block_ad_url", "拦截 GET 广告请求", "仅 http/https 且命中广告域名时跳过，放过 javascript:/file:/data:",
                    "BLOCK_URL", "android.webkit.WebView", "loadUrl", new String[]{"java.lang.String"}, null, true),

            new Rule("block_ad_post", "拦截 POST 广告请求", "WebView.postUrl 命中的广告接口一并跳过",
                    "BLOCK_URL", "android.webkit.WebView", "postUrl", new String[]{"java.lang.String", "byte[]"}, null, true),

            new Rule("webview_intercept", "★ WebView 资源拦截", "hook shouldInterceptRequest 返回空资源，拦广告图片/JS 但不让 WebView 白屏黑屏",
                    "WEBVIEW_INTERCEPT", "android.webkit.WebViewClient", "shouldInterceptRequest", new String[]{"android.webkit.WebView", "java.lang.String"}, null, true),

            new Rule("block_ad_notify", "★ 拦截通知栏广告", "含推广/下载文案的通知不弹出",
                    "BLOCK_NOTIFY", "android.app.NotificationManager", "notify", new String[]{"java.lang.String", "int", "android.app.Notification"}, null, false),

            new Rule("hide_float_ad", "隐藏悬浮广告", "类名含广告 SDK 特征的 View 显示时强制隐藏",
                    "HIDE_FLOAT", "android.view.View", "setVisibility", new String[]{"int"}, null, true),

            new Rule("trim_feed_ad", "★ 隐藏信息流广告条目", "RecyclerView 条目 View 命中广告特征时隐藏该条（不动 Adapter 数据）",
                    "FEED_TRIM", "androidx.recyclerview.widget.RecyclerView$ViewHolder", "toString", new String[0], null, false),

            new Rule("crash_guard", "★ 闪退日志（主动捕获）", "主动包装默认崩溃处理器 + 进程退出心跳，Java / native / 被系统杀都能留痕，且绝不吞崩溃",
                    "CRASH_GUARD", "java.lang.Thread", "setDefaultUncaughtExceptionHandler", new String[]{"java.lang.Thread$UncaughtExceptionHandler"}, null, true),

            new Rule("exit_guard", "★ 进程退出诊断", "记录 killProcess / System.exit / Runtime.halt，区分「闪退」与「App 主动结束」",
                    "EXIT_GUARD", "android.os.Process", "killProcess", new String[]{"int"}, null, true),

            new Rule("block_ad_dialog", "屏蔽广告弹窗", "类名含广告特征的 Dialog 不弹出（强拦截，默认关）",
                    "STRONG_DIALOG", "android.app.Dialog", "show", new String[0], null, false),

            new Rule("block_ad_intent", "跳过开屏 / 插屏 Activity", "拦截跳转到广告 Activity 的 Intent（强拦截，默认关，带启动 Intent 白名单）",
                    "STRONG_INTENT", "android.app.Activity", "startActivity", new String[]{"android.content.Intent"}, null, false),

            new Rule("block_ad_activity", "拦截广告 SDK 页面", "命中已知广告 SDK 类名的跳转一并拦下（强拦截）",
                    "STRONG_INTENT", "android.app.Activity", "startActivity", new String[]{"android.content.Intent"}, null, false),

            new Rule("block_ad_deeplink", "★ 拦截广告 deeplink 跳转", "拦下 tbopen:// / taobao:// / 应用市场等广告落地页拉起（强拦截，默认关）",
                    "STRONG_DEEPLINK", "android.app.Activity", "startActivity", new String[]{"android.content.Intent"}, null, false),

            new Rule("trim_recommend", "精简推荐位", "推荐 / 信息流广告 Adapter 条目数归零（强拦截，默认关，易误伤）",
                    "STRONG_COUNT", "androidx.recyclerview.widget.RecyclerView$Adapter", "getItemCount", new String[0], null, false),

            new Rule("block_sdk_init", "跳过广告 SDK 加载", "拦截 SDK 初始化；非 void 返回一律不拦（强拦截）",
                    "STRONG_SDK", "", "", new String[0], null, false),

            new Rule("block_ad_toast", "屏蔽广告 Toast", "命中广告文案的 Toast 不弹出（强拦截，默认关）",
                    "STRONG_TOAST", "android.widget.Toast", "show", new String[0], null, false)
    ));

    private AdRules() { }

    public static List<Rule> all() { return RULES; }
}
