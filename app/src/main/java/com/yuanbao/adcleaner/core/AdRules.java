package com.yuanbao.adcleaner.core;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/**
 * 规则表 v3.2.0（22 条）
 *
 * 关键变更：之前「强拦截」里有 7 条用 p.setResult(null) 直接吞掉方法调用，
 * 包括 SDK 初始化 / startActivity / Dialog.show / getItemCount。
 * 日志里 强拦截=true 时：广告 SDK init 被吞 → App 等回调超时 → 黑屏；
 * 启动 Activity 跳转被吞 → 久久进不去；超时兜底后广告 SDK 重试 → 又弹开屏广告。
 * 这就是用户说的「一进去又黑屏，久一点又出现开屏广告，久久进不去」。
 *
 * v3.2.0：
 *  - 所有「吞调用」类强拦截规则默认关闭（defaultOn=false）
 *  - 即使手动开启，safe_strong 安全护栏也只让它们「记录」不「拦截」
 *  - 改用「隐藏 View / 自动点跳过 / 返回空资源」这类不会卡死 App 的方式
 *  - 新增 splash_watch（延迟 4 次巡检，处理异步弹出的开屏广告）
 *  - 新增 deep_text_hide（命中推广文案时把所在小卡片整块隐藏）
 */
public final class AdRules {

    private static final List<Rule> RULES = Collections.unmodifiableList(Arrays.asList(
            new Rule("hide_ad_views", "隐藏广告位", "按资源 id 识别广告位并隐藏；带大布局保护，绝不隐藏主界面根布局",
                    "HIDE_VIEW", "android.view.View", "setVisibility", new String[]{"int"}, null, true),

            new Rule("skip_ad_attach", "隐藏挂载中的广告位", "addView 阶段把命中的子 View 设为 GONE，照常挂载不破坏 View 树",
                    "SKIP_ATTACH", "android.view.ViewGroup", "addView", new String[]{"android.view.View"}, null, true),

            new Rule("filter_ad_text", "清理广告文案", "只有明确推广句才清理；「去广告 / 跳过 / 关闭 / VIP」等按钮文案一律保护",
                    "FILTER_TEXT", "android.widget.TextView", "setText", new String[]{"java.lang.CharSequence"}, null, true),

            new Rule("deep_text_hide", "★ 隐藏推广卡片", "命中推广文案时把所在的小卡片整块 GONE（不碰全屏根布局），解决「清了文字广告还在」",
                    "DEEP_TEXT_HIDE", "android.widget.TextView", "setText", new String[]{"java.lang.CharSequence"}, null, true),

            new Rule("auto_skip_splash", "★ 自动跳过开屏广告", "识别跳过 / 倒计时 / 无字按钮，自动点击；父链点击带尺寸上限，不再点到大容器误触",
                    "AUTO_SKIP", "android.widget.TextView", "setText", new String[]{"java.lang.CharSequence"}, null, true),

            new Rule("splash_watch", "★ 开屏延迟巡检", "Activity 显示后 300/1000/2200/4000ms 各扫一次 View 树，处理异步加载、延迟弹出的开屏广告",
                    "SPLASH_WATCH", "android.app.Activity", "onResume", new String[0], null, true),

            new Rule("hide_splash_ad", "★ 隐藏开屏广告容器", "开屏页里命中广告特征的整块容器直接 GONE（只动子 View，不动根布局）",
                    "HIDE_SPLASH", "android.view.View", "setVisibility", new String[]{"int"}, null, true),

            new Rule("block_ad_url", "拦截 GET 广告请求", "仅 http/https 且命中广告域名时跳过，放过 javascript:/file:/data: 与主文档",
                    "BLOCK_URL", "android.webkit.WebView", "loadUrl", new String[]{"java.lang.String"}, null, true),

            new Rule("block_ad_post", "拦截 POST 广告请求", "WebView.postUrl 命中的广告接口一并跳过",
                    "BLOCK_URL", "android.webkit.WebView", "postUrl", new String[]{"java.lang.String", "byte[]"}, null, true),

            new Rule("webview_intercept", "★ WebView 资源拦截", "shouldInterceptRequest 返回空资源拦广告图片/JS；主文档一律放行，避免白屏黑屏",
                    "WEBVIEW_INTERCEPT", "android.webkit.WebViewClient", "shouldInterceptRequest", new String[]{"android.webkit.WebView", "java.lang.String"}, null, true),

            new Rule("block_ad_notify", "★ 拦截通知栏广告", "含推广/下载文案的通知不弹出",
                    "BLOCK_NOTIFY", "android.app.NotificationManager", "notify", new String[]{"java.lang.String", "int", "android.app.Notification"}, null, false),

            new Rule("hide_float_ad", "隐藏悬浮广告", "类名含广告 SDK 特征的 View 显示时强制隐藏（带大布局保护）",
                    "HIDE_FLOAT", "android.view.View", "setVisibility", new String[]{"int"}, null, true),

            new Rule("trim_feed_ad", "★ 隐藏信息流广告条目", "条目 View 命中广告特征时隐藏该条（不动 Adapter 数据，不会让列表空白）",
                    "FEED_TRIM", "android.view.View", "setVisibility", new String[]{"int"}, null, true),

            new Rule("crash_guard", "★ 闪退日志（主动捕获）", "主动包装默认崩溃处理器 + 进程退出心跳，Java / native / 被系统杀都能留痕，且绝不吞崩溃",
                    "CRASH_GUARD", "java.lang.Thread", "setDefaultUncaughtExceptionHandler", new String[]{"java.lang.Thread$UncaughtExceptionHandler"}, null, true),

            new Rule("exit_guard", "★ 进程退出诊断", "只记录主进程的 System.exit / halt；子进程的 killProcess 属正常结束，不再误报",
                    "EXIT_GUARD", "java.lang.System", "exit", new String[]{"int"}, null, true),

            // ---- 以下 7 条为「吞调用」类强拦截：默认关闭，开启也受 safe_strong 护栏约束 ----
            new Rule("block_ad_dialog", "屏蔽广告弹窗（高风险，默认关）", "类名含广告特征的 Dialog 不弹出；安全护栏下只记录不拦截，避免 App 等弹窗结果卡死",
                    "STRONG_DIALOG", "android.app.Dialog", "show", new String[0], null, false),

            new Rule("block_ad_intent", "跳过开屏 Activity（高风险，默认关）", "拦截跳转到广告 Activity 的 Intent；安全护栏下只记录不拦截，绝不吞启动跳转",
                    "STRONG_INTENT", "android.app.Activity", "startActivity", new String[]{"android.content.Intent"}, null, false),

            new Rule("block_ad_activity", "拦截广告 SDK 页面（高风险，默认关）", "命中已知广告 SDK 类名的跳转一并处理；安全护栏下只记录",
                    "STRONG_INTENT", "android.app.Activity", "startActivity", new String[]{"android.content.Intent"}, null, false),

            new Rule("block_ad_deeplink", "拦截广告 deeplink（高风险，默认关）", "拦下 tbopen:// / taobao:// / 应用市场等广告落地页；安全护栏下只记录",
                    "STRONG_DEEPLINK", "android.app.Activity", "startActivity", new String[]{"android.content.Intent"}, null, false),

            new Rule("trim_recommend", "精简推荐位（高风险，默认关）", "推荐 Adapter 条目数归零；安全护栏下只记录，避免列表空白",
                    "STRONG_COUNT", "androidx.recyclerview.widget.RecyclerView$Adapter", "getItemCount", new String[0], null, false),

            new Rule("block_sdk_init", "跳过广告 SDK 初始化（高风险，默认关）", "已证实吞 init 会让 App 等回调超时黑屏；安全护栏下只记录，不拦截",
                    "STRONG_SDK", "", "", new String[0], null, false),

            new Rule("block_ad_toast", "屏蔽广告 Toast（默认关）", "命中广告文案的 Toast 不弹出",
                    "STRONG_TOAST", "android.widget.Toast", "show", new String[0], null, false)
    ));

    private AdRules() { }

    public static List<Rule> all() { return RULES; }
}
