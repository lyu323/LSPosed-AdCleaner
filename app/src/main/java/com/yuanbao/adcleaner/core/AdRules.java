package com.yuanbao.adcleaner.core;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/**
 * 规则表：模块的全部「功能」都集中在这里。
 * 想加规则就复制一行改数据；想改命中范围就改下面的关键字数组，
 * 或直接在设置页「命中词扩展」里追加词，不用改代码。
 */
public final class AdRules {

    /** manifest 里 xposedscope 的占位包名，设置页可覆盖 */
    public static final String DEFAULT_SCOPE = "com.example.targetapp";

    /** 资源 id 名命中 → 判定为广告位 */
    public static final String[] AD_ID_WORDS = {
            "ad_", "_ad", "banner", "sponsor", "promotion", "advert", "guanggao", "ads_"
    };

    /** 文案命中 → 置空 */
    public static final String[] AD_TEXT_WORDS = {
            "广告", "推广", "赞助", "立即下载", "点击查看", "了解详情"
    };

    /** URL 命中 → 拦截加载 */
    public static final String[] AD_URL_WORDS = {
            "doubleclick.net", "googlesyndication", "adservice",
            "/ad/", "ads.", "union.", "admob"
    };

    /**
     * 类名命中 → 判定为广告弹窗 / 插屏。
     * v1.0.1：移除过宽的 "splash"，避免误拦目标 App 自己的启动页导致打不开。
     */
    public static final String[] AD_CLASS_WORDS = {
            "adactivity", "adsplash", "ad_splash", "interstitial",
            "promotion", "ad_dialog", "advert"
    };

    /** adapter 类名命中 → 列表归零（默认关闭，可能误伤推荐流） */
    public static final String[] FEED_CLASS_WORDS = {
            "recommend", "suggest", "tuijian", "feed_ad", "promotion"
    };

    private static final List<Rule> RULES = Collections.unmodifiableList(Arrays.asList(
            new Rule(
                    "hide_ad_views", "隐藏广告位", "按 View 的资源 id 名识别 Banner / 推广位，强制设为 GONE",
                    "HIDE_VIEW", "android.view.View", "setVisibility",
                    new String[]{"int"}, AD_ID_WORDS, true),

            new Rule(
                    "skip_ad_attach", "阻止广告位挂载", "v1.0.1 新增：广告 View 在 addView 阶段直接拦下，补上只改 visibility 的盲区",
                    "SKIP_ATTACH", "android.view.ViewGroup", "addView",
                    new String[]{"android.view.View"}, AD_ID_WORDS, true),

            new Rule(
                    "filter_ad_text", "清理广告文案", "TextView 文本命中广告词时置空，界面更干净",
                    "FILTER_TEXT", "android.widget.TextView", "setText",
                    new String[]{"java.lang.CharSequence"}, AD_TEXT_WORDS, true),

            new Rule(
                    "block_ad_url", "拦截广告请求", "WebView 加载广告域名时直接跳过",
                    "BLOCK_URL", "android.webkit.WebView", "loadUrl",
                    new String[]{"java.lang.String"}, AD_URL_WORDS, true),

            new Rule(
                    "block_ad_dialog", "屏蔽广告弹窗", "类名含广告特征的 Dialog 不弹出（默认关，按需开）",
                    "BLOCK_DIALOG", "android.app.Dialog", "show",
                    new String[0], AD_CLASS_WORDS, false),

            new Rule(
                    "block_ad_intent", "跳过开屏 / 插屏", "拦截跳转到广告 Activity 的 Intent",
                    "BLOCK_INTENT", "android.app.Activity", "startActivity",
                    new String[]{"android.content.Intent"}, AD_CLASS_WORDS, true),

            new Rule(
                    "trim_recommend", "精简推荐位", "把推荐 / 信息流广告 Adapter 的条目数归零（默认关）",
                    "ZERO_COUNT", "androidx.recyclerview.widget.RecyclerView$Adapter", "getItemCount",
                    new String[0], FEED_CLASS_WORDS, false)
    ));

    private AdRules() {
    }

    public static List<Rule> all() {
        return RULES;
    }
}
