package com.yuanbao.adcleaner.core;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/**
 * 规则表（v1.0.2）。
 * 关键词全部取自 GlobalRules 内置库，开箱即用；
 * 用户可在设置页「命中词扩展」里追加，不用改代码。
 */
public final class AdRules {

    /** 兼容旧配置：占位包名，新版本默认走「应用到全部」 */
    public static final String DEFAULT_SCOPE = "";

    private static final List<Rule> RULES = Collections.unmodifiableList(Arrays.asList(
            new Rule(
                    "hide_ad_views", "隐藏广告位", "按 View 资源 id 名识别 Banner / 推广位，强制设为 GONE",
                    "HIDE_VIEW", "android.view.View", "setVisibility",
                    new String[]{"int"}, GlobalRules.AD_ID_WORDS, true),

            new Rule(
                    "skip_ad_attach", "阻止广告位挂载", "广告 View 在 addView 阶段直接拦下，补上只改 visibility 的盲区",
                    "SKIP_ATTACH", "android.view.ViewGroup", "addView",
                    new String[]{"android.view.View"}, GlobalRules.AD_ID_WORDS, true),

            new Rule(
                    "filter_ad_text", "清理广告文案", "TextView 文本命中广告词时置空，界面更干净",
                    "FILTER_TEXT", "android.widget.TextView", "setText",
                    new String[]{"java.lang.CharSequence"}, GlobalRules.AD_TEXT_WORDS, true),

            new Rule(
                    "block_ad_url", "拦截广告请求", "WebView 加载广告域名 / 接口时直接跳过",
                    "BLOCK_URL", "android.webkit.WebView", "loadUrl",
                    new String[]{"java.lang.String"}, GlobalRules.AD_DOMAINS, true),

            new Rule(
                    "block_ad_post", "拦截 POST 广告请求", "v2.0.0 新增：WebView.postUrl 命中的广告接口一并跳过",
                    "BLOCK_URL", "android.webkit.WebView", "postUrl",
                    new String[]{"java.lang.String", "byte[]"}, GlobalRules.AD_DOMAINS, true),

            new Rule(
                    "block_ad_dialog", "屏蔽广告弹窗", "类名含广告特征的 Dialog 不弹出（默认关，按需开）",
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
                    "trim_recommend", "精简推荐位", "推荐 / 信息流广告 Adapter 的条目数归零（默认关）",
                    "ZERO_COUNT", "androidx.recyclerview.widget.RecyclerView$Adapter", "getItemCount",
                    new String[0], GlobalRules.FEED_WORDS, false),

            new Rule(
                    "hide_float_ad", "隐藏悬浮广告", "类名含广告特征的 View 显示时强制隐藏",
                    "HIDE_FLOAT", "android.view.View", "setVisibility",
                    new String[]{"int"}, GlobalRules.SDK_CLASS_WORDS, true),

            new Rule(
                    "block_sdk_init", "跳过广告 SDK 加载", "自动拦截内置 SDK 初始化 / 加载方法（全局功能核心）",
                    "BLOCK_SDK", "", "",
                    new String[0], GlobalRules.SDK_HOOKS, true)
    ));

    private AdRules() {
    }

    public static List<Rule> all() {
        return RULES;
    }
}
