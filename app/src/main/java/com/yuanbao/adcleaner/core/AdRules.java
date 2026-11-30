package com.yuanbao.adcleaner.core;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/**
 * 规则表 v3.0.0（17 条）
 *
 * 设计变更：
 *  - 默认只装载「改参数 / 隐藏小 View / 返回空资源」的安全规则，绝不吞调用。
 *  - 会 setResult(null) 的规则统一归到 STRONG_* 分组，只有用户显式开启
 *    「强拦截」才装载，且全部加返回类型保护。
 *  - 新增开屏自动跳过、WebView 请求拦截、通知广告、信息流隐藏、闪退日志。
 */
public final class AdRules {

    private static final List<Rule> RULES = Collections.unmodifiableList(Arrays.asList(
            new Rule("hide_ad_views", "隐藏广告位", "按资源 id / 类名识别广告位并隐藏；带主容器白名单，绝不隐藏大布局（修复黑屏）",
                    "HIDE_VIEW", "android.view.View", "setVisibility", new String[]{"int"}, null, true),

            new Rule("skip_ad_attach", "隐藏挂载中的广告位", "addView 阶段把命中的子 View 设为 GONE，照常挂载不破坏 View 树",
                    "SKIP_ATTACH", "android.view.ViewGroup", "addView", new String[]{"android.view.View"}, null, true),

            new Rule("filter_ad_text", "清理广告文案", "TextView 文本命中广告词时置空",
                    "FILTER_TEXT", "android.widget.TextView", "setText", new String[]{"java.lang.CharSequence"}, null, true),

            new Rule("auto_skip_splash", "★ 自动跳过开屏广告", "识别「跳过 / Skip / 跳过 5s」按钮并自动点击，对图片/视频开屏最有效（修复图二）",
                    "AUTO_SKIP", "android.widget.TextView", "setText", new String[]{"java.lang.CharSequence"}, null, true),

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

            new Rule("crash_guard", "★ 闪退日志", "包装目标 App 的崩溃处理器，记录闪退堆栈到日志（不吞崩溃、不改原处理）",
                    "CRASH_GUARD", "java.lang.Thread", "setDefaultUncaughtExceptionHandler", new String[]{"java.lang.Thread$UncaughtExceptionHandler"}, null, true),

            new Rule("block_ad_dialog", "屏蔽广告弹窗", "类名含广告特征的 Dialog 不弹出（强拦截，默认关）",
                    "STRONG_DIALOG", "android.app.Dialog", "show", new String[0], null, false),

            new Rule("block_ad_intent", "跳过开屏 / 插屏 Activity", "拦截跳转到广告 Activity 的 Intent（强拦截，默认关，带启动 Intent 白名单）",
                    "STRONG_INTENT", "android.app.Activity", "startActivity", new String[]{"android.content.Intent"}, null, false),

            new Rule("block_ad_activity", "拦截广告 SDK 页面", "命中已知广告 SDK 类名的跳转一并拦下（强拦截）",
                    "STRONG_INTENT", "android.app.Activity", "startActivity", new String[]{"android.content.Intent"}, null, false),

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
