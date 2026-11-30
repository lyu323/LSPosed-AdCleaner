package com.yuanbao.adcleaner.core;

/**
 * 全局广告特征库（v1.0.2 新增）。
 *
 * 设计目标：小白打开即用，不需要手填任何类名、域名、包名。
 * 这里内置常见广告 SDK、域名、资源 id、文案与弹窗特征，
 * 默认全部启用并自动识别；设置页里可以一键关掉或追加自己的词。
 *
 * 注意：这些都是「关键词特征」，不是对某个 App 的定向破解，
 * 命中后只做界面隐藏 / 请求跳过，不修改任何 APK 文件。
 */
public final class GlobalRules {

    /** 常见广告 SDK 类名特征（小写） */
    public static final String[] SDK_CLASS_WORDS = {
            // 穿山甲 / Pangle / 字节
            "com.bytedance.sdk.openadsdk", "com.bytedance.pangle", "com.pangle",
            "com.ss.android.ad", "com.bytedance.sdk.openad",
            // 优量汇 / GDT / 腾讯
            "com.qq.e.ads", "com.qq.e.comm", "com.tencent.gdt", "gdt.qq.com",
            "com.tencent.ads", "com.tencent.midas", "com.qq.e.union",
            // Google AdMob / AdManager
            "com.google.android.gms.ads", "com.google.ads", "admob",
            "com.google.android.gms.ads.interstitial", "com.google.android.gms.ads.rewarded",
            // 百度 / 快手 / Mintegral / IronSource / AppLovin
            "com.baidu.mobads", "com.baidu.ad", "com.kwad.sdk", "com.kwad.components",
            "com.mbridge.msdk", "com.ironsource", "com.applovin", "com.unity3d.ads",
            // Vungle / InMobi / Sigmob / AdColony / Tapjoy / Chartboost / Facebook
            "com.vungle", "com.inmobi", "com.sigmob", "com.adcolony",
            "com.tapjoy", "com.chartboost", "com.facebook.ads",
            // 通用
            "interstitialad", "rewardedvideo", "admanager", "adloader", "adsdk",
            "splashad", "bannerad", "nativead", "adview", "adcontainer"
    };

    /** 常见广告域名 / 接口特征（小写） */
    public static final String[] AD_DOMAINS = {
            "doubleclick.net", "googlesyndication.com", "googleadservices.com",
            "adservice.google", "admob.com", "ads.google", "pagead2.",
            "gdt.qq.com", "ad.qq.com", "e.qq.com", "union.qq.com", "tencentads",
            "pangle.io", "pangolin", "openadsdk", "bytedance", "snssdk", "toutiao",
            "ad.toutiao", "i.snssdk", "ads.snssdk",
            "mobads.baidu.com", "baidu.mobads", "ad.baidu",
            "mbridge", "mintegral", "ironsource", "applovin", "unityads",
            "vungle.com", "inmobi.com", "sigmob", "adcolony", "tapjoy",
            "chartboost", "facebook.com/audience", "an.facebook",
            "adhub", "adsmogo", "adwo", "youmi", "waps", "guomob", "domob",
            "unity.cn", "adview.cn", "mobwin", "adsmarter", "mopub",
            "/ad/", "/ads/", "ads.", "ad.", "/api/ad", "getad", "adrequest",
            "splash_ad", "reward_video", "interstitial", "/sdk/ad", "adconfig",
            "adx.", "ssp.", "/bid", "getads", "feedads"
    };

    /** 广告位资源 id 名特征（扩展版） */
    public static final String[] AD_ID_WORDS = {
            "ad_", "_ad", "ads_", "_ads", "banner", "sponsor", "promotion", "advert",
            "guanggao", "adcontainer", "ad_container", "adview", "ad_view", "adframe",
            "splash_ad", "interstitial", "reward_ad", "feed_ad", "native_ad",
            "ad_banner", "ad_layout", "ad_root", "ad_wrapper", "ad_holder"
    };

    /** 广告文案特征（中英文） */
    public static final String[] AD_TEXT_WORDS = {
            "广告", "推广", "赞助", "立即下载", "点击查看", "了解详情", "跳过广告",
            "打开应用", "下载应用", "安装应用", "领取福利", "限时优惠", "马上抢",
            "sponsored", "advertisement", "install now", "learn more", "download now",
            "skip ad", "skip ads", "ad ·", "promoted", "推广内容", "精品推荐"
    };

    /** 广告弹窗 / 开屏 / 插屏 类名特征 */
    public static final String[] AD_WINDOW_WORDS = {
            "adactivity", "adsplash", "ad_splash", "splashad", "interstitial",
            "rewardvideo", "rewardedvideo", "addialog", "ad_dialog", "promotion",
            "advert", "adwebview", "adpopup", "ad_interstitial"
    };

    /** 推荐位 / 信息流特征 */
    public static final String[] FEED_WORDS = {
            "recommend", "suggest", "tuijian", "feed_ad", "promotion",
            "adfeed", "nativead", "sponsored"
    };

    /**
     * 已知广告 SDK 的「初始化 / 加载」方法，命中后直接跳过。
     * 格式：完整类名#方法名[#参数类型逗号分隔]
     * 这些是公开 SDK 的通用入口，不存在的类会被引擎自动跳过，安全。
     */
    public static final String[] SDK_HOOKS = {
            "com.bytedance.sdk.openadsdk.TTAdSdk#init",
            "com.bytedance.sdk.openadsdk.TTAdManager#loadSplashAd",
            "com.qq.e.comm.managers.GDTADManager#init",
            "com.google.android.gms.ads.MobileAds#initialize",
            "com.google.android.gms.ads.AdLoader#loadAd",
            "com.google.android.gms.ads.InterstitialAd#loadAd",
            "com.baidu.mobads.sdk.api.MobadsSdk#init",
            "com.kwad.sdk.KsAdSDK#init",
            "com.mbridge.msdk.MBridgeSDK#init",
            "com.ironsource.mediationsdk.IronSource#init",
            "com.applovin.sdk.AppLovinSdk#initializeSdk",
            "com.unity3d.ads.UnityAds#initialize",
            "com.unity3d.ads.UnityAds#load",
            "com.vungle.warren.Vungle#init",
            "com.inmobi.sdk.InMobiSdk#init",
            "com.facebook.ads.AudienceNetworkAds#initialize",
            "com.android.ad.AdManager#loadAd",
            "com.foo.AdManager#loadAd"
    };

    /** 统计用：内置特征总数 */
    public static int featureCount() {
        return SDK_CLASS_WORDS.length + AD_DOMAINS.length + AD_ID_WORDS.length
                + AD_TEXT_WORDS.length + AD_WINDOW_WORDS.length + FEED_WORDS.length
                + SDK_HOOKS.length;
    }

    private GlobalRules() {
    }
}
