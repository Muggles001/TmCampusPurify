package local.tmcampus.purify;

import android.app.Activity;
import android.app.Application;
import android.content.Context;
import android.content.ContextWrapper;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.ColorMatrix;
import android.graphics.ColorMatrixColorFilter;
import android.graphics.Matrix;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.os.Bundle;
import android.util.TypedValue;
import android.view.View;
import android.view.ViewGroup;
import android.webkit.ValueCallback;
import android.widget.ImageView;
import android.widget.TextView;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;

import de.robv.android.xposed.IXposedHookLoadPackage;
import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.callbacks.XC_LoadPackage;

/** Hook targets are written against 天猫校园 5.9.0. */
public final class Hook implements IXposedHookLoadPackage {
    private static final String TARGET = "com.tmall.campus.and";
    private static final String ROOT = "com.tmall.campus.";
    private static final String TAG = "TmCampusPurify: ";
    private static final long[] EARLY_MILLIS = {0, 50, 120, 240, 450, 750, 1200, 1800};
    /** 首页数据里没有扫一扫时，点面板上的扫一扫等于点顶栏那个。 */
    private static final String TOP_SCAN = "tm-purify:top-scan";
    private static final String WATER_LIST = "https://share.confong.cn/app/tmall-xiaoyuan/tmxy-m-share/laundry/"
            + "deviceList?hideNavigator=true&deviceType=DRINKING_MACHINE";
    private static final Map<String, Integer> IDS = new ConcurrentHashMap<>();
    private static final Map<Class<?>, Method[]> WEB_METHODS = new ConcurrentHashMap<>();

    private final Set<Option> enabled = new HashSet<>();
    /** 每个首页列表当前显示的入口。 */
    private final Map<Object, String> shownEntries = new WeakHashMap<>();
    private ClassLoader loader;
    private SharedPreferences prefs;
    private int installed;
    private int failed;
    /** 按开关拼好的注入脚本，一次调用执行完。 */
    private String pageScript;

    @Override
    public void handleLoadPackage(final XC_LoadPackage.LoadPackageParam param) throws Throwable {
        if (!TARGET.equals(param.packageName)) {
            return;
        }
        loader = param.classLoader;
        // 设置存在天猫校园自己的目录里，要等 Application 拿到 Context 才能读
        Method attach = Application.class.getDeclaredMethod("attach", Context.class);
        XposedBridge.hookMethod(attach, new XC_MethodHook() {
            private boolean done;

            @Override
            protected void afterHookedMethod(MethodHookParam p) {
                if (!done) {
                    done = true;
                    install((Context) p.args[0]);
                    XposedBridge.log(TAG + param.processName + " hooks=" + installed + " failed=" + failed);
                }
            }
        });
    }

    private void install(Context context) {
        prefs = context.getSharedPreferences(Option.PREFS, Context.MODE_PRIVATE);
        for (Option option : Option.values()) {
            if (prefs.getBoolean(option.name(), option.defaultOn)) {
                enabled.add(option);
            }
        }

        Diagnostics.init(context, on(Option.DEBUG));
        hookSettingsEntry();
        hookWebPages();
        hookScreens();
        if (on(Option.SHEET)) hookSheets();
        if (on(Option.IOS_STYLE)) hookIosStyle();
        if (on(Option.PAY_ADS)) hookAdRequests();
        hookProfileHeader();
        if (on(Option.SPLASH_AD)) hookSplash();
        if (on(Option.SLOT_AD)) hookAdSlots();
        if (on(Option.AD_SDK)) hookAdSdk();
        hookPopups();
        hookTabs();
        if (on(Option.HOME_MINIMAL)) {
            hookHomeMinimal();
        } else {
            hookHomeModules();
        }
        if (on(Option.PROFILE_BENEFIT) || on(Option.PROFILE_INVITE)) hookProfile();
        if (on(Option.PROFILE_SOCIAL)) hookProfileSocial();
        if (on(Option.AI_FLOAT)) {
            hook("assistant.guide.AIGuideViewInjector", "tryInject", skip(null), String.class, Object.class);
        }
    }

    private void hookSettingsEntry() {
        hook("profile.ui.SettingsActivity", "initView", new XC_MethodHook() {
            @Override
            protected void afterHookedMethod(MethodHookParam p) {
                SettingsEntry.add((Activity) p.thisObject);
            }
        });
    }

    /**
     * 网页样式和清理脚本。只在加载完成时注入的话，原页面会先露出来一下，所以开始加载后就
     * 分几次提前注入；脚本对同一页面只生效一次。
     */
    private void hookWebPages() {
        XC_MethodHook finished = new XC_MethodHook() {
            @Override
            protected void afterHookedMethod(MethodHookParam p) {
                inject(p.args[0], (String) p.args[1]);
            }
        };
        XC_MethodHook started = new XC_MethodHook() {
            @Override
            protected void afterHookedMethod(MethodHookParam p) {
                final Object webView = p.args[0];
                final String url = (String) p.args[1];
                if (url != null && !isWaterSite(url)) {
                    return;
                }
                for (long delay : EARLY_MILLIS) {
                    ((View) webView).postDelayed(() -> inject(webView, url), delay);
                }
            }
        };
        StringBuilder script = new StringBuilder();
        if (on(Option.WATER_PAGE)) script.append(isolated(WaterPage.SCRIPT));
        if (on(Option.IOS_STYLE)) script.append(isolated(WebStyle.SCRIPT));
        // 固定的设备显示在精简首页上，没开精简首页就不放固定按钮
        if (on(Option.HOME_MINIMAL)) script.append(isolated(DevicePage.SCRIPT));
        pageScript = script.toString();
        hookWebClient("getWVWebViewClient", android.webkit.WebView.class, started, finished);
        try {
            hookWebClient("getWVUCWebViewClient", Class.forName("com.uc.webview.export.WebView", false, loader),
                    started, finished);
        } catch (ClassNotFoundException e) {
            failed++;
            XposedBridge.log(TAG + "uc webview: " + e);
        }
    }

    private void hookWebClient(String factory, Class<?> webView, XC_MethodHook started, XC_MethodHook finished) {
        String client = "webview.holder.WebViewClientHolder$" + factory + "$1";
        hook(client, "onPageStarted", started, webView, String.class, Bitmap.class);
        hook(client, "onPageFinished", finished, webView, String.class);
    }

    /** 几段脚本合在一次调用里执行，其中一段出错不影响后面的。 */
    private static String isolated(String script) {
        return "try{" + script + "}catch(e){console.log('tm-purify: '+e)}\n";
    }

    /** 几段脚本都只处理饮水、扫码这些页面，其他网页（商城、活动页）不注入。 */
    static boolean isWaterSite(String url) {
        if (url == null) {
            return false;
        }
        String host = android.net.Uri.parse(url).getHost();
        return host != null && (host.equals("confong.cn") || host.endsWith(".confong.cn"));
    }

    private void inject(Object webView, String url) {
        if (pageScript.isEmpty()) {
            return;
        }
        try {
            if (!isWaterSite(url != null ? url : urlOf(webView))) {
                return;
            }
            evaluate(webView, pageScript, null);
            if (on(Option.HOME_MINIMAL)) {
                DevicePage.watch((View) webView);
            }
        } catch (Exception e) {
            // 页面已经关闭时控件不能再执行脚本
            XposedBridge.log(TAG + "inject: " + e);
        }
    }

    /** 进首页时预缓存网页；iOS 风格开启时处理原生页面；弹窗开启时记下当前页面做背景。 */
    private void hookScreens() {
        try {
            XposedBridge.hookMethod(Activity.class.getDeclaredMethod("onPostResume"), new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam p) {
                    Activity activity = (Activity) p.thisObject;
                    if (activity.getClass().getName().equals(ROOT + "and.main.MainActivity")) {
                        DevicePage.cancel();
                        if (on(Option.PREFETCH)) {
                            Warmup.schedule(activity, loader);
                        }
                    }
                    if (on(Option.SHEET)) {
                        Sheet.remember(activity);
                    }
                    if (on(Option.IOS_STYLE)) {
                        NativeStyle.apply(activity);
                    }
                }
            });
            installed++;
        } catch (NoSuchMethodException e) {
            failed++;
            XposedBridge.log(TAG + "screens: " + e);
        }
    }

    private void hookSheets() {
        try {
            XposedBridge.hookMethod(Activity.class.getDeclaredMethod("onPostCreate", Bundle.class),
                    new XC_MethodHook() {
                        @Override
                        protected void afterHookedMethod(MethodHookParam p) {
                            Sheet.apply((Activity) p.thisObject);
                        }
                    });
            XposedBridge.hookMethod(Activity.class.getDeclaredMethod("finish"), new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam p) {
                    Activity activity = (Activity) p.thisObject;
                    if (Sheet.isSheet(activity)) {
                        activity.overridePendingTransition(0, android.R.anim.fade_out);
                    }
                }
            });
            installed += 2;
        } catch (NoSuchMethodException e) {
            failed++;
            XposedBridge.log(TAG + "sheets: " + e);
        }
        hook("weex2.WeexActivity", "initData", new XC_MethodHook() {
            @Override
            protected void beforeHookedMethod(MethodHookParam p) {
                Sheet.useTextureRendering((Activity) p.thisObject);
            }
        });
    }

    private void hookIosStyle() {
        hook("home.main.ui.MainFragment", "initView", new XC_MethodHook() {
            @Override
            protected void afterHookedMethod(MethodHookParam p) {
                View root = (View) p.args[0];
                root.setBackground(new Ui.Backdrop());
                View headerImage = byName(root, "iv_home_top_bg");
                if (headerImage != null) {
                    // 应用换节日皮肤时会改可见性，用透明度更稳
                    headerImage.setAlpha(0f);
                }
                View header = byName(root, "cl_top");
                if (header instanceof ViewGroup) {
                    // 默认的顶部渐变图套在一层没有 id 的容器里
                    ViewGroup group = (ViewGroup) header;
                    for (int i = 0; i < group.getChildCount(); i++) {
                        View child = group.getChildAt(i);
                        if (child.getId() == View.NO_ID && child instanceof ViewGroup) {
                            child.setAlpha(0f);
                        }
                    }
                }
                View school = byName(root, "tv_school");
                if (school instanceof TextView) {
                    ((TextView) school).setTextSize(TypedValue.COMPLEX_UNIT_SP, 26);
                    ((TextView) school).setTypeface(Typeface.DEFAULT_BOLD);
                }
            }
        }, View.class);
        hook("profile.ui.ProfileFragment", "initView", new XC_MethodHook() {
            @Override
            protected void afterHookedMethod(MethodHookParam p) {
                ProfilePage.attach((ViewGroup) p.args[0]);
            }
        }, View.class);
        // 新页面是浅色底，状态栏图标固定用深色
        hook("profile.ui.ProfileFragment", "updateStatusBarByVipState", new XC_MethodHook() {
            @Override
            protected void afterHookedMethod(MethodHookParam p) throws Throwable {
                Object activity = p.thisObject.getClass().getMethod("getActivity").invoke(p.thisObject);
                if (activity instanceof Activity) {
                    View decor = ((Activity) activity).getWindow().getDecorView();
                    decor.setSystemUiVisibility(decor.getSystemUiVisibility() | View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR);
                }
            }
        });
        try {
            hook("and.main.MainTabLayout", "setUpWithViewPager2", new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam p) {
                    tintTabs((ViewGroup) p.thisObject);
                }
            }, Class.forName("androidx.viewpager2.widget.ViewPager2", false, loader));
        } catch (ClassNotFoundException e) {
            failed++;
            XposedBridge.log(TAG + "tab style: " + e);
        }
    }

    /** 标签图标是粉色图片，转色相成系统蓝；灰色的未选中图标转色相后不变。 */
    private static void tintTabs(ViewGroup tabs) {
        tabs.setBackgroundColor(0xD9FFFFFF);
        ColorMatrixColorFilter blue = new ColorMatrixColorFilter(rotateHue(-125));
        ViewGroup buttons = (ViewGroup) tabs.getChildAt(0);
        for (int i = 0; i < buttons.getChildCount(); i++) {
            View icon = byName(buttons.getChildAt(i), "iv_tab");
            if (icon instanceof ImageView) {
                ((ImageView) icon).setColorFilter(blue);
            }
        }
    }

    static ColorMatrix rotateHue(float degrees) {
        float cos = (float) Math.cos(Math.toRadians(degrees));
        float sin = (float) Math.sin(Math.toRadians(degrees));
        float r = 0.213f;
        float g = 0.715f;
        float b = 0.072f;
        return new ColorMatrix(new float[]{
                r + cos * (1 - r) - sin * r, g - cos * g - sin * g, b - cos * b + sin * (1 - b), 0, 0,
                r - cos * r + sin * 0.143f, g + cos * (1 - g) + sin * 0.140f, b - cos * b - sin * 0.283f, 0, 0,
                r - cos * r - sin * (1 - r), g - cos * g + sin * g, b + cos * (1 - b) + sin * b, 0, 0,
                0, 0, 0, 1, 0});
    }

    static View byName(View root, String name) {
        // 按名字查资源号较慢，有些页面每次重绘都要查
        int id = IDS.computeIfAbsent(name, key -> root.getResources().getIdentifier(key, "id", TARGET));
        return id == 0 ? null : root.findViewById(id);
    }

    static void evaluate(Object webView, String script, ValueCallback<String> done) throws Exception {
        webMethods(webView)[0].invoke(webView, script, done);
    }

    static String urlOf(Object webView) throws Exception {
        return (String) webMethods(webView)[1].invoke(webView);
    }

    /** 系统内核和 UC 内核的控件都有这两个方法，按类缓存起来，页面上每次轮询都要用。 */
    private static Method[] webMethods(Object webView) throws Exception {
        Method[] methods = WEB_METHODS.get(webView.getClass());
        if (methods == null) {
            methods = new Method[]{
                    webView.getClass().getMethod("evaluateJavascript", String.class, ValueCallback.class),
                    webView.getClass().getMethod("getUrl")};
            WEB_METHODS.put(webView.getClass(), methods);
        }
        return methods;
    }

    private void hookAdRequests() {
        try {
            AdRequests.hook(loader);
            installed++;
        } catch (Throwable t) {
            failed++;
            XposedBridge.log(TAG + "ad requests: " + t);
        }
    }

    private void hookSplash() {
        hook("launcher.SplashActivity", "startWork", new XC_MethodHook() {
            @Override
            protected void beforeHookedMethod(MethodHookParam p) {
                try {
                    // 原启动流程里顺带拉取广告位数据，保留广告位时不能漏掉
                    if (!on(Option.SLOT_AD)) {
                        Class<?> manager = Class.forName(ROOT + "ad.manager.AdManager", true, loader);
                        call(manager.getField("INSTANCE").get(null), "init");
                    }
                    call(p.thisObject, "openMainActivity");
                    p.setResult(null);
                } catch (Throwable t) {
                    XposedBridge.log(TAG + "splash: " + t);
                }
            }
        });
        hook("launcher.lifecycle.AdHotLaunchLifecycleCallback", "showHotStartAd", skip(null));
        hook("ad.takuad.splashad.manager.SplashAdManager", "loadHotSplashAd", skip(null), Context.class);
        hook("launcher.HotSplashActivity", "initView", new XC_MethodHook() {
            @Override
            protected void beforeHookedMethod(MethodHookParam p) {
                ((Activity) p.thisObject).finish();
                p.setResult(null);
            }
        });
    }

    private void hookAdSlots() {
        // 横幅、插屏、信息流等广告位都先在这里取广告 ID，返回 null 即走应用自带的“无广告”分支
        hook("ad.CampusAd", "getAdid", skip(null),
                String.class, String.class, String.class, Integer.class);
        hook("ad.jizhunad.icon.util.JZIconAd", "loadAd", skip(null),
                String.class, Activity.class, ViewGroup.class);
    }

    private void hookAdSdk() {
        hook("ad.takuad.splashad.utils.SplashAdUtil", "takuAdSwitch", skip(false));
        hook("ad.takuad.splashad.utils.SplashAdUtil", "jzAdSwitch", skip(false));
    }

    private void hookPopups() {
        final Set<String> blocked = new HashSet<>();
        if (on(Option.POPUP)) {
            blocked.addAll(Arrays.asList("SPLASH_DYNAMIC", "OPERATION_POPUP", "SEAVIEW_BIG", "NPS"));
        }
        if (on(Option.NOTIFY_POPUP)) {
            blocked.add("NOTIFICATION");
        }
        // 新装后的引导会先让用户选校区，这一步要保留；之后的浮层指引指向的入口
        // 在精简首页上已经不存在，直接当作看过
        if (on(Option.HOME_MINIMAL)) {
            hook("home.main.guide.HomeGuideSource", "startOverlayGuide", new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam p) throws Throwable {
                    call(p.thisObject, "finishGuide");
                    p.setResult(null);
                }
            });
        }
        if (blocked.isEmpty()) {
            return;
        }
        // 调度器要求每个来源都给出结果，因此改成“跳过”而不是拦掉调用
        hook("home.popup.schedule.HomePopupScheduler", "resolve", new XC_MethodHook() {
            @Override
            protected void beforeHookedMethod(MethodHookParam p) {
                if (blocked.contains(((Enum<?>) p.args[0]).name())) {
                    p.args[1] = null;
                }
            }
        }, "home.popup.schedule.PopupPriority", "home.popup.schedule.IPopupSource");

        if (on(Option.POPUP)) {
            hook("home.main.seaview.SeaViewBannerController", "onBannerData", new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam p) {
                    p.args[0] = null;
                }
            }, "home.main.bean.SeaViewBannerInfo");
            // 顶栏的小缩略图广告还有别的数据来源，在显示处一并拦住
            hook("home.main.seaview.SeaViewBannerController", "showSeaViewSmall", new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam p) {
                    p.args[0] = null;
                }
            }, "home.main.bean.SeaViewBannerInfo");
            hook("home.main.seaview.SeaViewBannerController", "showSplashSeaViewSmall", skip(false));
        }
    }

    private void hookTabs() {
        final Set<String> hidden = new HashSet<>();
        if (on(Option.TAB_MALL)) hidden.add("MALL");
        if (on(Option.TAB_COMMUNITY)) hidden.add("COMMUNITY");
        if (on(Option.TAB_FLOWER)) hidden.add("FLOWER");
        if (hidden.isEmpty()) {
            return;
        }
        try {
            Class<?> pager = Class.forName("androidx.viewpager2.widget.ViewPager2", false, loader);
            // 应用多处按固定位置判断页面（TabSorted、MainTab.getIndex），所以只隐藏按钮，不删标签
            hook("and.main.MainTabLayout", "setUpWithViewPager2", new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam p) throws Throwable {
                    Set<Integer> positions = new HashSet<>();
                    Class<?> tabClass = Class.forName(ROOT + "and.main.MainTab", true, loader);
                    for (Object tab : tabClass.getEnumConstants()) {
                        if (hidden.contains(((Enum<?>) tab).name())) {
                            positions.add((Integer) call(tab, "getSortedIndex"));
                        }
                    }
                    ViewGroup buttons = (ViewGroup) ((ViewGroup) p.thisObject).getChildAt(0);
                    // TabLayout 会复用按钮视图，可见性需要逐个重设
                    for (int i = 0; i < buttons.getChildCount(); i++) {
                        buttons.getChildAt(i).setVisibility(positions.contains(i) ? View.GONE : View.VISIBLE);
                    }
                }
            }, pager);
        } catch (Throwable t) {
            failed++;
            XposedBridge.log(TAG + "tabs: " + t);
        }
    }

    private void hookHomeMinimal() {
        hook("home.main.adapter.HomeItemListAdapter", "setData", new XC_MethodHook() {
            @Override
            protected void beforeHookedMethod(MethodHookParam p) throws Throwable {
                List<Object> kept = onlyScanAndWater((List<?>) p.args[0]);
                // 缓存和联网结果里这两个入口通常一样，跳过第二次赋值，首页就不会闪
                String entries = describe(kept);
                if (!entries.isEmpty() && entries.equals(shownEntries.put(p.thisObject, entries))) {
                    if (Diagnostics.on()) Diagnostics.note("setData unchanged " + modules((List<?>) p.args[0]));
                    p.setResult(null);
                    return;
                }
                if (entries.isEmpty()) {
                    shownEntries.remove(p.thisObject);
                }
                if (Diagnostics.on()) {
                    Diagnostics.note("setData " + modules((List<?>) p.args[0]) + " -> " + modules(kept));
                }
                p.args[0] = kept;
            }
        }, List.class);
        // 顶栏的会员码和扫一扫不在列表里。等列表数据到了再藏会先闪一下，所以页面建好就藏
        hook("home.main.ui.MainFragment", "initView", new XC_MethodHook() {
            @Override
            protected void afterHookedMethod(MethodHookParam p) {
                View root = (View) p.args[0];
                hideKeepingPlace(byName(root, "fl_member_container"));
                View topScan = byName(root, "scan_view");
                hideKeepingPlace(topScan);
                // 首页数据一直没来时，把顶栏扫一扫还回去，保证还能扫码
                if (topScan != null) {
                    root.postDelayed(() -> {
                        if (Diagnostics.on()) {
                            Diagnostics.note("4s: panel " + (HomePanel.isInstalled(root) ? "installed" : "missing")
                                    + " " + HomePanel.describe(root));
                        }
                        if (!HomePanel.isInstalled(root)) {
                            topScan.setVisibility(View.VISIBLE);
                        }
                    }, 4000);
                }
            }
        }, View.class);
        hookHomePanel();
        if (on(Option.DEBUG)) hookHomeDiagnostics();
    }

    /** 学校名称按顶栏扫一扫做纵向定位，GONE 会让名称掉出顶栏被裁掉。 */
    private static void hideKeepingPlace(View view) {
        if (view != null) {
            view.setVisibility(View.INVISIBLE);
        }
    }

    /** 首页数据从哪来、有没有被应用压着没显示。 */
    private void hookHomeDiagnostics() {
        hook("home.main.ui.MainFragment", "updateMainRecyclerView", new XC_MethodHook() {
            @Override
            protected void beforeHookedMethod(MethodHookParam p) {
                Diagnostics.note("render " + p.args[1] + " modules=" + ((List<?>) p.args[0]).size());
            }
        }, List.class, String.class);
        hook("home.main.ui.MainFragment", "onResume", new XC_MethodHook() {
            @Override
            protected void afterHookedMethod(MethodHookParam p) {
                try {
                    Object pending = field(p.thisObject, "pendingHomeData");
                    Object sea = field(p.thisObject, "seaViewController");
                    Diagnostics.note("resume pending=" + (pending == null ? "null" : ((List<?>) pending).size())
                            + " splashScene=" + (sea == null ? "?" : field(sea, "isSplashDynamicScene"))
                            + " loadingDeferred=" + field(p.thisObject, "loadingDeferred"));
                } catch (Throwable t) {
                    Diagnostics.note("resume ? " + t);
                }
            }
        });
    }

    private static Object field(Object target, String name) throws Exception {
        java.lang.reflect.Field field = target.getClass().getDeclaredField(name);
        field.setAccessible(true);
        return field.get(target);
    }

    /** 模块类型名，快捷入口模块后面附上入口名称。 */
    private String modules(List<?> modules) {
        StringBuilder text = new StringBuilder("[");
        try {
            Map<Integer, String> names = moduleNames();
            for (Object module : modules) {
                Object type = call(module, "getType");
                text.append(names.containsKey(type) ? names.get(type) : String.valueOf(type));
                Object data = call(module, "getData");
                if ("QUICK_LINK".equals(names.get(type))) {
                    text.append(data instanceof List ? titles((List<?>) data)
                            : "(" + (data == null ? "null" : data.getClass().getSimpleName()) + ")");
                }
                text.append(' ');
            }
        } catch (Throwable t) {
            text.append(t);
        }
        return text.append(']').toString();
    }

    private static String titles(List<?> links) {
        StringBuilder text = new StringBuilder("{");
        for (Object link : links) {
            try {
                text.append(call(link, "getTitle")).append(',');
            } catch (Throwable t) {
                text.append(link.getClass().getSimpleName()).append(',');
            }
        }
        return text.append('}').toString();
    }

    private Map<Integer, String> moduleNames;

    private Map<Integer, String> moduleNames() throws Throwable {
        if (moduleNames == null) {
            Map<Integer, String> names = new java.util.HashMap<>();
            for (Object constant : Class.forName(ROOT + "home.main.HomeModuleType", true, loader).getEnumConstants()) {
                names.put((Integer) call(constant, "getType"), ((Enum<?>) constant).name().replace("TYPE_", ""));
            }
            moduleNames = names;
        }
        return moduleNames;
    }

    private static String describe(List<Object> modules) throws Throwable {
        StringBuilder entries = new StringBuilder();
        for (Object module : modules) {
            for (Object link : (List<?>) call(module, "getData")) {
                entries.append(call(link, "getTitle")).append('=').append(call(link, "getJumpUrl")).append(';');
            }
        }
        return entries.toString();
    }

    private void hookHomePanel() {
        try {
            hook("ui.widget.QuickLinkView", "setQuickLinkList", new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam p) throws Throwable {
                    // 同一控件也用在“我的”页，只替换首页那一处
                    if (!"MAIN".equals(((Enum<?>) p.args[1]).name())) {
                        return;
                    }
                    List<?> links = (List<?>) p.args[0];
                    if (Diagnostics.on()) {
                        Diagnostics.note("quickLinks " + (links == null ? "null" : titles(links)));
                    }
                    showHomePanel((ViewGroup) p.thisObject, links);
                }
            }, List.class, "ui.QuickLinkSource", String.class, String.class);
        } catch (Throwable t) {
            failed++;
            XposedBridge.log(TAG + "home panel: " + t);
        }
    }

    private void showHomePanel(final ViewGroup host, List<?> links) throws Throwable {
        String scan = null;
        String water = null;
        if (links != null) {
            for (Object link : links) {
                String title = String.valueOf(call(link, "getTitle"));
                String url = (String) call(link, "getJumpUrl");
                if (title.contains("扫一扫")) {
                    scan = url;
                } else if (title.contains("饮水")) {
                    water = url;
                }
            }
        }
        // 没在列表里选过所在大学时，首页快捷入口里没有饮水，往往也没有扫一扫；
        // 面板上提示去选，入口先用上次见过的地址或默认入口补上
        boolean needsCampus = water == null;
        scan = remembered("scan_url", scan, TOP_SCAN);
        water = remembered("water_url", water, WATER_LIST);
        HomePanel.install(host, scan, water, needsCampus, url -> {
            if (TOP_SCAN.equals(url)) {
                clickTopScan(host);
            } else if (HomePanel.CHOOSE_CAMPUS.equals(url)) {
                chooseCampus(host);
            } else {
                openQuickLink(host, url);
            }
        }, new DeviceList.Actions() {
            @Override
            public void status(Devices.Device device, Consumer<DeviceApi.Info> done) {
                DeviceApi.refresh(DeviceApi.mtop(host.getContext(), loader), device, done);
            }

            @Override
            public void unlock(Devices.Device device, Consumer<DeviceApi.Outcome> done) {
                DeviceApi.unlockAsync(DeviceApi.mtop(host.getContext(), loader), device, done);
            }

            @Override
            public void unlockOnPage(Devices.Device device) {
                Activity activity = activityOf(host);
                if (activity != null) {
                    DevicePage.unlock(activity, loader, device);
                }
            }

            @Override
            public void view(Devices.Device device) {
                Activity activity = activityOf(host);
                if (activity != null) {
                    DevicePage.open(activity, loader, device);
                }
            }
        });
        // 面板里有扫一扫，收起顶栏的重复按钮；绑定时控件可能还没挂到页面上
        host.post(() -> showTopScan(host, false));
    }

    private String remembered(String key, String seen, String fallback) {
        if (seen == null) {
            return prefs.getString(key, fallback);
        }
        if (!seen.equals(prefs.getString(key, null))) {
            prefs.edit().putString(key, seen).apply();
        }
        return seen;
    }

    /** 和“设置 - 我的校区”一样打开选学校页面。 */
    private void chooseCampus(View from) {
        try {
            Object request = Class.forName("com.didi.drouter.api.DRouter", true, loader)
                    .getMethod("build", String.class).invoke(null, "/school/choose");
            request.getClass().getMethod("start", Context.class).invoke(request, from.getContext());
        } catch (Throwable t) {
            XposedBridge.log(TAG + "choose campus: " + t);
        }
    }

    /** 顶栏扫一扫藏起来时仍保留点击，交给它走应用自己的扫码流程。 */
    private static void clickTopScan(View from) {
        int id = from.getResources().getIdentifier("scan_view", "id", TARGET);
        for (Object node = from; node instanceof View; node = ((View) node).getParent()) {
            View scanView = ((View) node).findViewById(id);
            if (scanView != null) {
                scanView.performClick();
                return;
            }
        }
    }

    private static Activity activityOf(View view) {
        Context context = view.getContext();
        while (context instanceof ContextWrapper && !(context instanceof Activity)) {
            context = ((ContextWrapper) context).getBaseContext();
        }
        return context instanceof Activity ? (Activity) context : null;
    }

    private static void showTopScan(View from, boolean visible) {
        int id = from.getResources().getIdentifier("scan_view", "id", TARGET);
        for (Object node = from; node instanceof View; node = ((View) node).getParent()) {
            View scanView = ((View) node).findViewById(id);
            if (scanView != null) {
                scanView.setVisibility(visible ? View.VISIBLE : View.INVISIBLE);
                return;
            }
        }
    }

    /** 走应用给原图标设置的点击回调，跳转和登录判断保持原样。 */
    private void openQuickLink(View host, String url) {
        try {
            Object listener = call(host, "getOnItemClickListener");
            if (listener != null) {
                Class.forName("kotlin.jvm.functions.Function1", false, loader)
                        .getMethod("invoke", Object.class)
                        .invoke(listener, url);
            }
        } catch (Throwable t) {
            XposedBridge.log(TAG + "open: " + t);
        }
    }

    private Set<Integer> quickLinkTypes;
    private java.lang.reflect.Constructor<?> newItem;

    private List<Object> onlyScanAndWater(List<?> modules) throws Throwable {
        if (newItem == null) {
            quickLinkTypes = moduleTypes(Collections.singletonList("TYPE_QUICK_LINK"));
            newItem = type("home.main.bean.HomeListItem").getConstructor(int.class, Object.class);
        }
        Set<Integer> quickLink = quickLinkTypes;
        List<Object> kept = new ArrayList<>();
        for (Object module : modules) {
            Object moduleType = call(module, "getType");
            if (!quickLink.contains((Integer) moduleType)) {
                continue;
            }
            List<Object> links = new ArrayList<>();
            for (Object link : (List<?>) call(module, "getData")) {
                String title = String.valueOf(call(link, "getTitle"));
                if (title.contains("扫一扫") || title.contains("饮水")) {
                    links.add(link);
                }
            }
            kept.add(newItem.newInstance(moduleType, links));
        }
        // 数据里没有快捷入口模块时补一个空的，面板照样装上
        if (kept.isEmpty() && !modules.isEmpty() && !quickLink.isEmpty()) {
            kept.add(newItem.newInstance(quickLink.iterator().next(), new ArrayList<>()));
        }
        return kept;
    }

    private void hookHomeModules() {
        final List<String> names = new ArrayList<>();
        if (on(Option.SLOT_AD)) {
            names.addAll(Arrays.asList("TYPE_GIRDLE_AD", "TYPE_RECOMMEND_AD", "TYPE_INLIST_AD"));
        }
        if (on(Option.HOME_PROMO)) {
            names.addAll(Arrays.asList("TYPE_PRODUCT_BANNER", "TYPE_MEMBER_BENEFITS", "TYPE_WAIST_BANNER",
                    "TYPE_COMMODITY_OPERATION", "TYPE_MEMBER_GUIDE_CODE", "TYPE_NORMAL_BANNER",
                    "TYPE_NEW_USER_EQUALITY_ENTRANCE", "TYPE_NEW_USER_EQUALITY_ENTRANCE_SECOND",
                    "TYPE_SECKILL", "TYPE_GRAND_PROMOTION", "TYPE_INVITE_STUDENT", "TYPE_FIX_BANNER"));
        }
        if (on(Option.HOME_FEED)) {
            names.addAll(Arrays.asList("TYPE_COMMODITY_MODULE", "TYPE_FEEDS_CHANNEL"));
        }
        if (on(Option.HOME_STORE)) {
            names.addAll(Arrays.asList("TYPE_STORE_OPERATE", "TYPE_GARDEN_STORE_LIST",
                    "TYPE_ASSOCIATED_STORE_LIST"));
        }
        if (on(Option.HOME_ASSET)) {
            names.addAll(Arrays.asList("TYPE_PERSONAL_ASSETS", "TYPE_FLOWER"));
        }
        if (names.isEmpty()) {
            return;
        }
        hook("home.main.adapter.HomeItemListAdapter", "setData", new XC_MethodHook() {
            private Set<Integer> hidden;

            @Override
            protected void beforeHookedMethod(MethodHookParam p) throws Throwable {
                if (hidden == null) {
                    hidden = moduleTypes(names);
                }
                p.args[0] = without((List<?>) p.args[0], hidden);
            }
        }, List.class);
    }

    private Set<Integer> moduleTypes(List<String> names) throws Throwable {
        Class<?> moduleType = Class.forName(ROOT + "home.main.HomeModuleType", true, loader);
        Set<Integer> types = new HashSet<>();
        for (Object constant : moduleType.getEnumConstants()) {
            if (names.contains(((Enum<?>) constant).name())) {
                types.add((Integer) call(constant, "getType"));
            }
        }
        return types;
    }

    private void hookProfile() {
        // ProfileRecyclerItem 的 4、6 是两版会员权益卡
        final Set<Integer> hidden = on(Option.PROFILE_BENEFIT)
                ? new HashSet<>(Arrays.asList(4, 6)) : new HashSet<Integer>();
        hook("profile.mapper.ProfileRecyclerItemMapper", "transform", new XC_MethodHook() {
            @Override
            protected void afterHookedMethod(MethodHookParam p) throws Throwable {
                if (p.getResult() == null) {
                    return;
                }
                List<Object> rows = without((List<?>) p.getResult(), hidden);
                if (on(Option.PROFILE_INVITE)) {
                    withoutInviteTools(rows);
                }
                p.setResult(rows);
            }
        }, "profile.bean.ProfileFrameworkV2Info", int.class);
    }

    /** 图标入口行有两种数据：直接的列表，或包在 ModuleInfoV2 里。按标题去掉拉新类的几个。 */
    private void withoutInviteTools(List<Object> rows) throws Throwable {
        Class<?> rowClass = type("profile.bean.ProfileRecyclerItem");
        Class<?> moduleClass = type("profile.bean.ProfileFrameworkV2Info$ModuleInfoV2");
        for (int i = 0; i < rows.size(); i++) {
            Object data = call(rows.get(i), "getData");
            Object filtered;
            if (data instanceof List) {
                filtered = withoutInviteEntries((List<?>) data);
            } else if (moduleClass.isInstance(data) && call(data, "getFunctions") != null) {
                filtered = moduleClass.getConstructor(List.class)
                        .newInstance(withoutInviteEntries((List<?>) call(data, "getFunctions")));
            } else {
                continue;
            }
            rows.set(i, rowClass.getConstructor(int.class, Object.class)
                    .newInstance(call(rows.get(i), "getType"), filtered));
        }
    }

    private static List<Object> withoutInviteEntries(List<?> entries) throws Throwable {
        List<String> unwanted = Arrays.asList("邀请好友", "输入邀请码", "权益兑换");
        List<Object> kept = new ArrayList<>();
        for (Object entry : entries) {
            if (!unwanted.contains(String.valueOf(call(entry, "getTitle")))) {
                kept.add(entry);
            }
        }
        return kept;
    }

    /**
     * 原版下拉刷新后按图片原始尺寸绘制顶部背景，图片比屏幕窄时右侧露出一条底色。
     * 只在这种情况下改为按控件宽度铺满。
     */
    private void hookProfileHeader() {
        hook("profile.ui.ProfileFragment", "scaleImageFromTopCenter", new XC_MethodHook() {
            @Override
            protected void beforeHookedMethod(MethodHookParam p) {
                ImageView view = (ImageView) p.args[0];
                Drawable image = view.getDrawable();
                if (image == null || view.getWidth() == 0 || image.getIntrinsicWidth() <= 0
                        || image.getIntrinsicWidth() >= view.getWidth()) {
                    return;
                }
                float scale = (float) view.getWidth() / image.getIntrinsicWidth() * (Float) p.args[1];
                Matrix matrix = new Matrix();
                matrix.setScale(scale, scale);
                matrix.postTranslate((view.getWidth() - image.getIntrinsicWidth() * scale) / 2, 0);
                // 顺序不能反：先切换缩放方式，设置矩阵时才会立即按它绘制
                view.setScaleType(ImageView.ScaleType.MATRIX);
                view.setImageMatrix(matrix);
                p.setResult(null);
            }
        }, ImageView.class, float.class);
    }

    private void hookProfileSocial() {
        try {
            hook("profile.ui.ProfileTopView", "setSocialInfo", new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam p) {
                    View top = (View) p.thisObject;
                    for (String name : new String[]{"tv_follow_num", "tv_follow_label", "tv_fans_num",
                            "tv_fans_label", "tv_thumb_num", "tv_thumb_label"}) {
                        View view = top.findViewById(top.getResources().getIdentifier(name, "id", TARGET));
                        if (view != null) {
                            // 保留占位，避免牵动头像旁其他内容的位置
                            view.setVisibility(View.INVISIBLE);
                        }
                    }
                }
            }, "profile.bean.ProfileFrameworkV2Info$SocialInfo");
        } catch (Throwable t) {
            failed++;
            XposedBridge.log(TAG + "social: " + t);
        }
    }

    private static List<Object> without(List<?> items, Set<Integer> hiddenTypes) throws Throwable {
        List<Object> kept = new ArrayList<>(items.size());
        for (Object item : items) {
            if (!hiddenTypes.contains((Integer) call(item, "getType"))) {
                kept.add(item);
            }
        }
        return kept;
    }

    private boolean on(Option option) {
        return enabled.contains(option);
    }

    private static final Map<Class<?>, Map<String, Method>> METHODS = new ConcurrentHashMap<>();

    /** 首页每次刷新都要对每个入口调几次，查到的方法缓存起来。 */
    private static Object call(Object target, String name) throws Throwable {
        Map<String, Method> methods = METHODS.computeIfAbsent(target.getClass(), type -> new ConcurrentHashMap<>());
        Method method = methods.get(name);
        if (method == null) {
            method = target.getClass().getDeclaredMethod(name);
            method.setAccessible(true);
            methods.put(name, method);
        }
        return method.invoke(target);
    }

    private static XC_MethodHook skip(final Object result) {
        return new XC_MethodHook() {
            @Override
            protected void beforeHookedMethod(MethodHookParam p) {
                p.setResult(result);
            }
        };
    }

    private Class<?> type(String shortName) throws ClassNotFoundException {
        return Class.forName(ROOT + shortName, false, loader);
    }

    /** params 中的字符串是相对 com.tmall.campus. 的类名。单个目标失败不影响其他功能。 */
    private void hook(String owner, String name, XC_MethodHook callback, Object... params) {
        try {
            Class<?>[] types = new Class<?>[params.length];
            for (int i = 0; i < params.length; i++) {
                types[i] = params[i] instanceof Class ? (Class<?>) params[i] : type((String) params[i]);
            }
            Method method = type(owner).getDeclaredMethod(name, types);
            XposedBridge.hookMethod(method, callback);
            installed++;
        } catch (Throwable t) {
            failed++;
            XposedBridge.log(TAG + owner + "#" + name + ": " + t);
        }
    }
}
