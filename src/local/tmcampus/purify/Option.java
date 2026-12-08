package local.tmcampus.purify;

enum Option {
    SPLASH_AD("去广告", "开屏广告", true),
    SLOT_AD("去广告", "页面内广告位", true),
    POPUP("去广告", "首页弹窗与下拉广告", true),
    AD_SDK("去广告", "广告 SDK", true, "开启后“看视频领奖励”不可用"),

    TAB_MALL("隐藏底部标签", "商城", true),
    TAB_COMMUNITY("隐藏底部标签", "找搭子", true),
    TAB_FLOWER("隐藏底部标签", "小红花", true),

    HOME_MINIMAL("隐藏首页内容", "扫一扫、校园饮水以外的全部", true),
    HOME_PROMO("隐藏首页内容", "运营横幅与活动入口", true),
    HOME_FEED("隐藏首页内容", "商品推荐流", true),
    HOME_STORE("隐藏首页内容", "门店与权益模块", false),
    HOME_ASSET("隐藏首页内容", "资产与小红花卡片", false),

    AI_FLOAT("隐藏其他", "AI 助手悬浮球", true),
    PAY_ADS("隐藏其他", "支付成功页的推荐和小红花任务", true),
    WATER_PAGE("隐藏其他", "饮水页广告和多余内容", true),
    PROFILE_SOCIAL("隐藏其他", "“我的”页关注、粉丝、获赞", true),
    PROFILE_INVITE("隐藏其他", "“我的”页邀请与权益兑换入口", true),
    PROFILE_BENEFIT("隐藏其他", "“我的”页会员权益卡", false),
    NOTIFY_POPUP("隐藏其他", "“开启通知”提醒弹窗", false),

    PREFETCH("加速", "打开应用后预缓存饮水页面", true, "多用少量流量"),

    IOS_STYLE("美化", "iOS 风格界面", true),
    SHEET("美化", "扫码和支付结果用弹窗显示", true),

    DEBUG("调试", "调试模式", false, "记录首页加载过程，可复制诊断信息");

    static final String PREFS = "tm_purify";

    final String section;
    final String title;
    final boolean defaultOn;
    final String summary;

    Option(String section, String title, boolean defaultOn) {
        this(section, title, defaultOn, null);
    }

    Option(String section, String title, boolean defaultOn, String summary) {
        this.section = section;
        this.title = title;
        this.defaultOn = defaultOn;
        this.summary = summary;
    }
}
