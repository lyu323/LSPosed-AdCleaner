package com.yuanbao.adcleaner.core;

/**
 * 内置识别库 v3.0.0（基线快照）。
 *
 * 重要：这只是「保底基线」。运行时会与在线规则库 rules.json 合并，
 * 在线库由 GitHub raw 下发，不发版也能更新，避免「一直是老版本」。
 *
 * 安全原则：所有词都尽量用完整片段，避免 "ad" / "ad." 这类超短词误杀正常页面。
 */
public final class GlobalRules {

    public static final String BASELINE_VERSION = "builtin-3.0.0";

    /** 绝不能隐藏 / 拦截的资源 id 与类名片段（防止黑屏、误杀主界面） */
    public static final String[] PROTECT_WORDS = {
            "android:id/content", "decor", "statusbar", "navigationbar", "toolbar",
            "actionbar", "coordinator", "drawer", "viewpager", "recyclerview",
            "container_main", "main_content", "root_content", "content_frame",
            "fragment_container", "swiperefresh", "bottomnavigation", "tablayout",
            "appbar", "collapsing", "nestedscroll", "webview_container",
            "splash_root", "launch_root", "welcome_root", "main_root", "splash_container"
    };

    /** 开屏「跳过」按钮文案：命中后自动点击，这是最安全有效的开屏拦截 */
    public static final String[] SKIP_TEXTS = {
            "跳过", "跳过广告", "跳过 广告", "点击跳过", "关闭广告", "跳过此广告",
            "跳过开屏", "skip", "skip ad", "skip ads", "skip广告", "略过",
            "关闭", "close ad", "跳过推荐", "跳过>", "跳过 >", "跳过 |"
    };

    /** 广告 SDK 类名特征 */
    public static final String[] SDK_CLASS_WORDS = {
            "com.bytedance.sdk.openadsdk", "com.bytedance.pangle", "com.pangle",
            "com.ss.android.ad", "com.bytedance.sdk.openad", "com.bytedance.sdk",
            "com.qq.e.ads", "com.qq.e.comm", "com.tencent.gdt", "com.tencent.ads",
            "com.google.android.gms.ads", "com.google.ads", "admob",
            "com.baidu.mobads", "com.kwad.sdk", "com.mbridge.msdk",
            "com.ironsource", "com.applovin", "com.unity3d.ads",
            "com.vungle", "com.inmobi", "com.sigmob", "com.adcolony",
            "com.tapjoy", "com.chartboost", "com.facebook.ads",
            "com.sigmob.windad", "com.beizi", "com.miui.zeus", "com.miui.ads",
            "com.opos.ads", "com.heytap.msp.mobad", "com.vivo.mobilead",
            "com.huawei.openalliance.ad", "com.huawei.hms.ads",
            "cn.admob", "com.appsflyer.ad", "com.umeng.ad",
            "interstitialad", "rewardedvideo", "splashad", "bannerad", "nativead",
            "adsdk", "adcontainer", "admanager", "adloader"
    };

    /** 广告域名 / 接口：全部为长片段，短词已移除 */
    public static final String[] AD_DOMAINS = {
            "doubleclick.net", "googlesyndication.com", "googleadservices.com",
            "adservice.google.com", "admob.com", "pagead2.googlesyndication",
            "gdt.qq.com", "ad.qq.com", "e.qq.com", "union.qq.com", "tencentads",
            "pangle.io", "pangolin", "openadsdk", "ad.toutiao.com", "i.snssdk.com",
            "ads.snssdk.com", "mobads.baidu.com", "baidu.mobads", "ad.baidu.com",
            "mbridge", "mintegral", "ironsource", "applovin", "unityads",
            "vungle.com", "inmobi.com", "sigmob", "adcolony", "tapjoy",
            "chartboost", "facebook.com/audience", "an.facebook.com",
            "adhub", "adsmogo", "adwo", "youmi", "waps", "guomob", "domob",
            "adview.cn", "mobwin", "adsmarter", "mopub.com",
            "/api/ads", "/api/adconfig", "/sdk/ads", "/getad", "/adrequest",
            "splash_ad", "reward_video", "interstitial_ad", "feed_ads",
            "adx.", "ssp.", "/adserve", "/adm", "posid=", "adpos="
    };

    /** 广告位资源 id 名（去掉过宽的 "ad_"，改用更明确的组合） */
    public static final String[] AD_ID_WORDS = {
            "ad_banner", "banner_ad", "ad_container", "adcontainer", "ad_view",
            "adview", "ad_frame", "adframe", "ad_root", "ad_wrapper", "ad_holder",
            "splash_ad", "splashad", "interstitial_ad", "reward_ad", "feed_ad",
            "native_ad", "ad_layout", "ad_promote", "promotion_banner",
            "sponsor_card", "sponsored_item", "guanggao", "advertise_view",
            "ad_image", "ad_icon", "ad_close", "ad_skip", "ad_countdown",
            "tt_splash", "tt_ad_", "gdt_ad", "ks_ad", "mbridge_ad"
    };

    /** 广告文案（中英文），用于清文本、通知过滤、开屏识别 */
    public static final String[] AD_TEXT_WORDS = {
            "广告", "推广", "赞助", "立即下载", "点击查看", "了解详情", "跳过广告",
            "打开应用", "下载应用", "安装应用", "领取福利", "限时优惠", "马上抢",
            "摇一摇", "扭一扭", "去查看详情", "立即领取", "打开看看",
            "sponsored", "advertisement", "install now", "learn more", "download now",
            "skip ad", "skip ads", "promoted", "推广内容", "精品推荐", "为你推荐下载"
    };

    /** 开屏 / 插屏 / 弹窗 类名特征 */
    public static final String[] AD_WINDOW_WORDS = {
            "adactivity", "adsplash", "ad_splash", "splashad", "interstitialad",
            "rewardvideo", "rewardedvideo", "addialog", "ad_dialog", "adpopup",
            "adwebview", "promotionactivity", "advertactivity", "splashadactivity",
            "landsplash", "adlandingpage", "adcontaineractivity"
    };

    /** 常见 App 开屏广告 Activity 名（腾讯视频 / 爱奇艺 / 优酷 / 淘宝 / 抖音 等，含混淆常见命名） */
    public static final String[] SPLASH_ACTIVITY_WORDS = {
            "splashad", "adsplash", "ad_splash", "splash_ad", "splashadvert",
            "advertisementactivity", "adlanding", "adsactivity", "splashscreenad",
            "launchad", "welcomead", "bootad", "startad", "loadingad"
    };

    /** 推荐位 / 信息流 */
    public static final String[] FEED_WORDS = {
            "recommend_ad", "tuijian_ad", "feed_ad", "adfeed", "sponsored_item",
            "nativead", "promotion_card", "ad_card", "advertise_item"
    };

    /** 已知 SDK 初始化入口（仅激进模式启用，且非 void 方法自动跳过） */
    public static final String[] SDK_HOOKS = {
            "com.bytedance.sdk.openadsdk.TTAdSdk#init",
            "com.bytedance.sdk.openadsdk.TTAdManager#loadSplashAd",
            "com.qq.e.comm.managers.GDTADManager#init",
            "com.google.android.gms.ads.MobileAds#initialize",
            "com.google.android.gms.ads.AdLoader#loadAd",
            "com.baidu.mobads.sdk.api.MobadsSdk#init",
            "com.kwad.sdk.KsAdSDK#init",
            "com.mbridge.msdk.MBridgeSDK#init",
            "com.ironsource.mediationsdk.IronSource#init",
            "com.applovin.sdk.AppLovinSdk#initializeSdk",
            "com.unity3d.ads.UnityAds#initialize",
            "com.vungle.warren.Vungle#init",
            "com.inmobi.sdk.InMobiSdk#init",
            "com.facebook.ads.AudienceNetworkAds#initialize"
    };

    /** 需要保护的包名：系统关键进程与管理器自身，永不 Hook */
    public static final String[] PROTECT_PACKAGES = {
            "android", "com.android.systemui", "com.android.phone",
            "com.android.settings", "com.android.server", "com.android.inputmethod",
            "com.google.android.webview", "org.lsposed.manager",
            "org.matrix.vector.manager", "com.lyu323.lightclean.manager",
            "com.yuanbao.adcleaner.pro", "com.yuanbao.adcleaner"
    };

    public static int featureCount() {
        return SDK_CLASS_WORDS.length + AD_DOMAINS.length + AD_ID_WORDS.length
                + AD_TEXT_WORDS.length + AD_WINDOW_WORDS.length + FEED_WORDS.length
                + SDK_HOOKS.length + SKIP_TEXTS.length + SPLASH_ACTIVITY_WORDS.length
                + PROTECT_WORDS.length;
    }

    private GlobalRules() { }
}
