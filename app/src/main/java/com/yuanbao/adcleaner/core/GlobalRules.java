package com.yuanbao.adcleaner.core;

/**
 * 内置识别库 v3.2.0（基线快照）。
 *
 * v3.2.0 新增：
 *  - CONTAINER_WORDS：开屏广告整块容器（按 id / 类名识别，命中后整块 GONE）
 *  - LATE_AD_TEXTS：异步加载广告的文案（延迟巡检用，不误伤按钮）
 *  - BIG_VIEW 保护词再扩充，杜绝把整个页面根布局隐藏导致黑屏
 */
public final class GlobalRules {

    public static final String BASELINE_VERSION = "builtin-3.2.0";

    /** 绝不能隐藏 / 拦截的资源 id 与类名片段（防止黑屏、误杀主界面） */
    public static final String[] PROTECT_WORDS = {
            "android:id/content", "decor", "statusbar", "navigationbar", "toolbar",
            "actionbar", "coordinator", "drawer", "viewpager", "recyclerview",
            "container_main", "main_content", "root_content", "content_frame",
            "fragment_container", "swiperefresh", "bottomnavigation", "tablayout",
            "appbar", "collapsing", "nestedscroll", "webview_container",
            "splash_root", "launch_root", "welcome_root", "main_root", "splash_container",
            "activity_root", "page_root", "fragment_root", "home_container",
            "main_container", "base_container", "content_root", "window_root",
            "player_root", "video_root", "feed_root", "list_root"
    };

    /** 开屏「跳过」按钮文案 */
    public static final String[] SKIP_TEXTS = {
            "跳过", "跳过广告", "跳过 广告", "点击跳过", "关闭广告", "跳过此广告",
            "跳过开屏", "skip", "skip ad", "skip ads", "skip广告", "略过",
            "关闭", "close ad", "跳过推荐", "跳过>", "跳过 >", "跳过 |",
            "秒后跳过", "s后跳过", "s 后跳过", "点击关闭", "跳过广告 "
    };

    /** 无文字跳过按钮的资源 id 特征 */
    public static final String[] SKIP_ID_WORDS = {
            "skip", "ad_skip", "skip_ad", "tt_splash_skip", "splash_skip",
            "countdown_skip", "ad_close", "close_ad", "btn_skip", "iv_skip",
            "skip_btn", "skip_view", "skip_tv", "tv_skip", "splash_close"
    };

    /** 开屏广告「整块容器」：命中后整块 GONE（带大布局保护） */
    public static final String[] CONTAINER_WORDS = {
            "splash_ad_container", "ad_splash_container", "tt_splash_ad",
            "tt_splash_container", "gdt_splash_container", "ks_splash_container",
            "ad_container_root", "splash_ad_root", "ad_root_view",
            "floating_ad_container", "ad_float_container", "splash_ad_frame",
            "ad_frame_layout", "splash_ad_view", "ad_splash_view",
            "tt_ad_splash", "pangle_splash", "gdt_splash_view"
    };

    /** 异步/延迟加载的广告文案（只在延迟巡检里用于「隐藏父卡片」，不用于开屏秒点） */
    public static final String[] LATE_AD_TEXTS = {
            "看1个广告", "看一个广告", "看广告", "即可畅享", "免费领", "领取福利",
            "立即下载", "下载应用", "安装应用", "打开应用", "马上抢", "限时优惠",
            "摇一摇", "扭一扭", "去查看详情", "立即领取", "打开看看",
            "sponsored", "advertisement", "install now", "download now",
            "promoted", "推广内容", "精品推荐", "为你推荐下载", "广告推广",
            "看视频免费", "解锁vip", "开通会员立减", "广告"
    };

    public static final String[] TEXT_PROTECT_WORDS = {
            "去广告", "跳过", "关闭", "取消", "确定", "确认", "返回", "下一步",
            "我知道了", "同意", "拒绝", "设置", "登录", "注册", "播放", "暂停",
            "立即观看", "继续观看", "查看详情", "了解更多", "查看更多", "会员",
            "VIP", "vip", "开通", "续费", "购买", "我的", "首页", "刷新", "重试",
            "download", "install"
    };

    public static final String[] TEXT_STRONG_WORDS = {
            "看1个广告", "看一个广告", "看广告", "即可畅享", "免费领", "领取福利",
            "立即下载", "下载应用", "安装应用", "打开应用", "马上抢", "限时优惠",
            "摇一摇", "扭一扭", "去查看详情", "立即领取", "打开看看",
            "sponsored", "advertisement", "install now", "download now",
            "promoted", "推广内容", "精品推荐", "为你推荐下载", "广告推广",
            "看完视频", "解锁vip", "开通会员立减"
    };

    public static final String[] SDK_CLASS_WORDS = {
            "com.bytedance.sdk.openadsdk", "com.bytedance.pangle", "com.pangle",
            "com.ss.android.ad", "com.qq.e.ads", "com.qq.e.comm",
            "com.tencent.gdt", "com.tencent.ads", "com.google.android.gms.ads",
            "com.google.ads", "admob", "com.baidu.mobads", "com.kwad.sdk",
            "com.mbridge.msdk", "com.ironsource", "com.applovin", "com.unity3d.ads",
            "com.vungle", "com.inmobi", "com.sigmob", "com.adcolony",
            "com.tapjoy", "com.chartboost", "com.facebook.ads",
            "com.beizi", "com.miui.zeus", "com.opos.ads", "com.heytap.msp.mobad",
            "com.vivo.mobilead", "com.huawei.openalliance.ad", "com.huawei.hms.ads",
            "cn.admob", "com.bytedance.sdk", "com.appsflyer.ad", "com.umeng.ad",
            "splashad", "rewardedvideo", "interstitialad", "bannerad", "nativead",
            "adsdk", "admanager", "adloader"
    };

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

    public static final String[] AD_ID_WORDS = {
            "ad_banner", "banner_ad", "ad_container", "adcontainer", "ad_view",
            "adview", "ad_frame", "adframe", "ad_root", "ad_wrapper", "ad_holder",
            "splash_ad", "splashad", "interstitial_ad", "reward_ad", "feed_ad",
            "native_ad", "ad_layout", "ad_promote", "promotion_banner",
            "sponsor_card", "sponsored_item", "guanggao", "advertise_view",
            "ad_image", "ad_icon", "ad_close", "ad_skip", "ad_countdown",
            "tt_splash", "tt_ad_", "gdt_ad", "ks_ad", "mbridge_ad",
            "floating_ad_container", "splash_ad_container", "ad_float"
    };

    public static final String[] AD_TEXT_WORDS = {
            "广告", "推广", "赞助", "立即下载", "点击查看", "了解详情", "跳过广告",
            "打开应用", "下载应用", "安装应用", "领取福利", "限时优惠", "马上抢",
            "摇一摇", "扭一扭", "去查看详情", "立即领取", "打开看看",
            "sponsored", "advertisement", "install now", "learn more", "download now",
            "skip ad", "skip ads", "promoted", "推广内容", "精品推荐", "为你推荐下载"
    };

    public static final String[] AD_WINDOW_WORDS = {
            "adactivity", "adsplash", "ad_splash", "splashad", "interstitialad",
            "rewardvideo", "rewardedvideo", "addialog", "ad_dialog", "adpopup",
            "adwebview", "promotionactivity", "advertactivity", "splashadactivity",
            "landsplash", "adlandingpage", "adcontaineractivity"
    };

    public static final String[] SPLASH_ACTIVITY_WORDS = {
            "splashad", "adsplash", "ad_splash", "splash_ad", "splashadvert",
            "advertisementactivity", "adlanding", "adsactivity", "splashscreenad",
            "launchad", "welcomead", "bootad", "startad", "loadingad"
    };

    public static final String[] FEED_WORDS = {
            "recommend_ad", "tuijian_ad", "feed_ad", "adfeed", "sponsored_item",
            "nativead", "promotion_card", "ad_card", "advertise_item"
    };

    /** 类名#方法，大小写敏感，绝不能小写 */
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

    /** 系统关键进程、管理器自身、系统 WebView：默认不注入 */
    public static final String[] PROTECT_PACKAGES = {
            "android", "com.android.systemui", "com.android.phone",
            "com.android.settings", "com.android.server", "com.android.inputmethod",
            "com.google.android.webview", "com.android.webview",
            "org.chromium.webview", "com.google.android.gms",
            "org.lsposed.manager", "org.matrix.vector.manager",
            "com.lyu323.lightclean.manager",
            "com.yuanbao.adcleaner.pro", "com.yuanbao.adcleaner"
    };

    public static int featureCount() {
        return SDK_CLASS_WORDS.length + AD_DOMAINS.length + AD_ID_WORDS.length
                + AD_TEXT_WORDS.length + AD_WINDOW_WORDS.length + FEED_WORDS.length
                + SDK_HOOKS.length + SKIP_TEXTS.length + SPLASH_ACTIVITY_WORDS.length
                + PROTECT_WORDS.length + SKIP_ID_WORDS.length
                + TEXT_PROTECT_WORDS.length + TEXT_STRONG_WORDS.length
                + CONTAINER_WORDS.length + LATE_AD_TEXTS.length;
    }

    private GlobalRules() { }
}
