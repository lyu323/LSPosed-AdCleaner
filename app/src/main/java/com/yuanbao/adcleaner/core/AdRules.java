package com.yuanbao.adcleaner.core;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/**
 * 规则表 v2.1.0（12 条）。
 * 安全模式下会自动跳过所有「吞调用」型规则，所以这里 defaultOn 可以照常给；
 * 真正是否生效由 MainActivity 的预设 + 安全开关共同决定。
 */
public final class AdRules {

    public static final String DEFAULT_SCOPE = "";

    private static final List<Rule> RULES = Collections.unmodifiableList(Arrays.asList(
            new Rule(
                    "hide_ad_views", "隐藏广告位", "按 View 资源 id 名识别 Banner / 推广位，强制设为 GONE（只改参数，最安全）",
                    "HIDE_VIEW", "android.view.View", "setVisibility",
                    new String[]{"int"}, GlobalRules.AD_ID_WORDS, true),

            new Rule(
                    "skip_ad_attach", "隐藏挂载中的广告位", "addView 阶段把广告 View 设为 GONE，但照常挂载，不破坏 View 树",
                    "SKIP_ATTACH", "android.view.ViewGroup", "addView",
                    new String[]{"android.view.View"}, GlobalRules.AD_ID_WORDS, true),

            new Rule(
                    "filter_ad_text", "清理广告文案", "TextView 文本命中广告词时置空",
                    "FILTER_TEXT", "android.widget.TextView", "setText",
                    new String[]{"java.lang.CharSequence"}, GlobalRules.AD_TEXT_WORDS, true),

            new Rule(
                    "block_ad_url", "拦截 GET 广告请求", "仅 http/https 且命中广告域名时跳过，放过 javascript:/file:/data:",
                    "BLOCK_URL", "android.webkit.WebView", "loadUrl",
                    new String[]{"java.lang.String"}, GlobalRules.AD_DOMAINS, true),

            new Rule(
                    "block_ad_post", "拦截 POST 广告请求", "WebView.postUrl 命中的广告接口一并跳过",
                    "BLOCK_URL", "android.webkit.WebView", "postUrl",
                    new String[]{"java.lang.String", "byte[]"}, GlobalRules.AD_DOMAINS, true),

            new Rule(
                    "block_ad_dialog", "屏蔽广告弹窗", "类名含广告特征的 Dialog 不弹出（默认关）",
                    "BLOCK_DIALOG", "android.app.Dialog", "show",
                    new String[0], GlobalRules.AD_WINDOW_WORDS, false),

            new Rule(
                    "block_ad_intent", "跳过开屏 / 插屏", "拦截跳转到广告 Activity 的 Intent",
                    "BLOCK_INTENT", "android.app.Activity", "startActivity",
                    new String[]{"android.content.Intent"}, GlobalRules.AD_WINDOW_WORDS, true),

            new Rule(
                    "block_ad_activity", "拦截广告 SDK 页面", "命中已知广告 SDK 类名的跳转一并拦下",
                    "BLOCK_INTENT", "android.app.Activity", "startActivity",
                    new String[]{"android.content.Intent"}, GlobalRules.SDK_CLASS_WORDS, true),

            new Rule(
                    "trim_recommend", "精简推荐位", "推荐 / 信息流广告 Adapter 条目数归零（默认关，易误伤）",
                    "ZERO_COUNT", "androidx.recyclerview.widget.RecyclerView$Adapter", "getItemCount",
                    new String[0], GlobalRules.FEED_WORDS, false),

            new Rule(
                    "hide_float_ad", "隐藏悬浮广告", "类名含广告特征的 View 显示时强制隐藏",
                    "HIDE_FLOAT", "android.view.View", "setVisibility",
                    new String[]{"int"}, GlobalRules.SDK_CLASS_WORDS, true),

            new Rule(
                    "block_sdk_init", "跳过广告 SDK 加载", "自动拦截内置 SDK 方法；非 void 返回一律不拦，避免调用方拿到 null 崩溃",
                    "BLOCK_SDK", "", "",
                    new String[0], GlobalRules.SDK_HOOKS, true),

            new Rule(
                    "block_ad_toast", "屏蔽广告 Toast", "v2.1.0 新增：命中广告文案的 Toast 不弹出（默认关）",
                    "BLOCK_TOAST", "android.widget.Toast", "show",
                    new String[0], GlobalRules.AD_TEXT_WORDS, false)
    ));

    private AdRules() { }

    public static List<Rule> all() { return RULES; }
}
