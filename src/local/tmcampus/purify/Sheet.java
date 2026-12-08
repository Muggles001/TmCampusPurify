package local.tmcampus.purify;

import android.animation.ValueAnimator;
import android.app.Activity;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.ColorMatrixColorFilter;
import android.graphics.Outline;
import android.graphics.PixelFormat;
import android.graphics.drawable.ColorDrawable;
import android.net.Uri;
import android.os.Build;
import android.util.DisplayMetrics;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewOutlineProvider;
import android.view.ViewTreeObserver;
import android.view.Window;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.OvershootInterpolator;
import android.widget.FrameLayout;
import android.widget.ImageView;

import java.lang.ref.WeakReference;
import java.lang.reflect.Method;
import java.util.Collections;
import java.util.Set;
import java.util.WeakHashMap;

import de.robv.android.xposed.XposedBridge;

/**
 * 把扫码页和支付结果页显示成浮在上一页之上的弹窗。页面仍是原来的界面和逻辑，
 * 只缩小它占的区域；点弹窗外面等于按返回。扫码弹窗背后整个是上一页的模糊画面；支付弹窗去掉页面
 * 自带的浅色底和装饰换成一整块磨砂面板，只模糊面板后面那一块，上方露出的页面保持清晰。
 */
final class Sheet {
    private static final String TAG = "tm-campus-purify-sheet";
    private static final int DIM = 0x40000000;
    /** 磨砂面板罩的白色；拿不到模糊画面时用接近不透明的底，保证看得清。 */
    private static final int FROST_TINT = 0xCCFFFFFF;
    private static final int SOLID_PANE = 0xF5F7F7FA;
    private static final String WEB_SCAN = "pages/scanCode";

    private enum Kind { SCAN, WEB_SCAN, PAYMENT }

    private static WeakReference<Activity> previous = new WeakReference<>(null);
    private static final Set<Activity> SHOWN = Collections.newSetFromMap(new WeakHashMap<>());

    /** 记下最近停留过的普通页面，弹窗出现时用它的画面做背景。 */
    static void remember(Activity activity) {
        if (kindOf(activity) == null) {
            previous = new WeakReference<>(activity);
        }
    }

    /**
     * 支付页默认画在独立图层上，圆角裁剪和半透明对它无效；这个地址参数让它改画在普通控件里。
     */
    static void useTextureRendering(Activity activity) {
        if (Build.VERSION.SDK_INT < 30 || kindOf(activity) != Kind.PAYMENT) {
            return;
        }
        Intent intent = activity.getIntent();
        Uri url = Uri.parse(intent.getStringExtra("url"));
        if (url.isHierarchical() && url.getQueryParameter("renderMode") == null) {
            intent.putExtra("url", url.buildUpon().appendQueryParameter("renderMode", "texture").toString());
        }
    }

    private static Kind kindOf(Activity activity) {
        String name = activity.getClass().getName();
        if (name.endsWith(".ToolsCaptureActivity")) {
            return Kind.SCAN;
        }
        boolean web = name.endsWith(".CampusWebActivity");
        // 每个页面停留时都会走到这里，别的页面的启动参数不去解析
        if (!web && !name.endsWith(".WeexActivity") || activity.getIntent() == null) {
            return null;
        }
        String url = activity.getIntent().getStringExtra("url");
        if (url == null) {
            return null;
        }
        if (web) {
            return url.contains(WEB_SCAN) ? Kind.WEB_SCAN : null;
        }
        return url.contains("payment-success") ? Kind.PAYMENT : null;
    }

    static void apply(Activity activity) {
        // 运行时改成半透明窗口的接口从 Android 11 才有
        Kind kind = Build.VERSION.SDK_INT < 30 ? null : kindOf(activity);
        ViewGroup frame = kind == null ? null : activity.findViewById(android.R.id.content);
        if (frame == null || frame.getChildCount() == 0) {
            return;
        }
        View page = frame.getChildAt(0);
        if (!(page.getLayoutParams() instanceof FrameLayout.LayoutParams)) {
            return;
        }
        page.setTag(TAG);
        SHOWN.add(activity);
        activity.setTranslucent(true);
        activity.overridePendingTransition(0, 0);
        Window window = activity.getWindow();
        ColorDrawable dim = new ColorDrawable(DIM);
        window.setFormat(PixelFormat.TRANSLUCENT);
        window.setBackgroundDrawable(dim);
        window.setStatusBarColor(Color.TRANSPARENT);
        Activity behind = previous.get();
        if (kind != Kind.PAYMENT && behind != null && behind != activity && !behind.isDestroyed()) {
            Frost.behind(behind, window, DIM);
        }

        boolean bottom = kind == Kind.PAYMENT;
        DisplayMetrics screen = activity.getResources().getDisplayMetrics();
        int radius = Ui.dp(activity, 24);
        int side = bottom ? 0 : Ui.dp(activity, 14);
        FrameLayout.LayoutParams params = (FrameLayout.LayoutParams) page.getLayoutParams();
        params.width = ViewGroup.LayoutParams.MATCH_PARENT;
        // 支付页按屏宽排版，左右不能缩；扫码窗口的高度跟着相机画面的 4:3 比例走
        params.height = bottom ? Math.round(screen.heightPixels * 0.78f)
                : Math.min((screen.widthPixels - side * 2) * 4 / 3 + Ui.dp(activity, 144),
                        screen.heightPixels - Ui.dp(activity, 96));
        params.gravity = bottom ? Gravity.BOTTOM : Gravity.CENTER;
        params.setMargins(side, 0, side, 0);
        page.setLayoutParams(params);
        page.setOutlineProvider(new ViewOutlineProvider() {
            @Override
            public void getOutline(View view, Outline outline) {
                // 底部弹窗只圆上面两个角，多出来的下沿被裁掉
                outline.setRoundRect(0, 0, view.getWidth(), view.getHeight() + (bottom ? radius : 0), radius);
            }
        });
        page.setClipToOutline(true);
        if (kind == Kind.PAYMENT) {
            glassify(page);
        } else if (page.getBackground() == null) {
            page.setBackgroundColor(Color.BLACK);
        }
        // 弹窗自己吃掉点击，只有点到外面才关闭
        page.setClickable(true);
        frame.setOnClickListener(view -> activity.onBackPressed());

        if (kind == Kind.SCAN) {
            tightenScanControls(page);
            centerScanFrame(page);
        } else if (kind == Kind.WEB_SCAN) {
            View title = Hook.byName(page, "title_bar");
            if (title != null) {
                title.setVisibility(View.GONE);
            }
            leaveWhenNavigated(activity, frame, page);
        }
        if (kind == Kind.PAYMENT && behind != null && behind != activity && !behind.isDestroyed()) {
            Frost.capture(behind, (picture, area) -> {
                if (page.getParent() != null) {
                    page.setBackground(new Frost.Pane(picture, area, page, FROST_TINT));
                }
            });
        }
        enter(page, dim, bottom);
    }

    /** 整块面板一个底色，不另垫卡片：卡片的边缘会在页面中间形成一道线。 */
    private static void glassify(View page) {
        page.setBackgroundColor(SOLID_PANE);
        if (page instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) page;
            for (int i = 0; i < group.getChildCount(); i++) {
                Frost.keyOutLight(group.getChildAt(i));
            }
        }
    }

    /** 页面关闭时也会问到，不能为此去读控件树：窗口内容可能还没建立。 */
    static boolean isSheet(Activity activity) {
        return SHOWN.contains(activity);
    }

    private static void enter(View page, ColorDrawable dim, boolean bottom) {
        int height = page.getLayoutParams().height;
        if (bottom) {
            page.setTranslationY(height);
            page.animate().translationY(0).setDuration(260).setInterpolator(new DecelerateInterpolator(2f));
        } else {
            page.setAlpha(0f);
            page.setScaleX(0.6f);
            page.setScaleY(0.6f);
            page.setTranslationY(height * 0.12f);
            page.animate().alpha(1f).scaleX(1f).scaleY(1f).translationY(0).setDuration(240)
                    .setInterpolator(new OvershootInterpolator(0.9f));
        }
        ValueAnimator fade = ValueAnimator.ofInt(0, Color.alpha(DIM));
        fade.addUpdateListener(animator -> dim.setAlpha((int) animator.getAnimatedValue()));
        fade.setDuration(200);
        fade.start();
    }

    /** 没有“拍照解题”切换时，手电筒上移到相机画面下方，不再给它留位置。 */
    private static void tightenScanControls(View page) {
        View controls = Hook.byName(page, "ll_tab");
        View selector = Hook.byName(page, "rl_tab_selector");
        if (controls == null || selector == null
                || !(controls.getLayoutParams() instanceof ViewGroup.MarginLayoutParams)) {
            return;
        }
        int original = ((ViewGroup.MarginLayoutParams) controls.getLayoutParams()).bottomMargin;
        page.getViewTreeObserver().addOnGlobalLayoutListener(() -> {
            ViewGroup.MarginLayoutParams params = (ViewGroup.MarginLayoutParams) controls.getLayoutParams();
            int wanted = selector.getVisibility() == View.GONE ? Ui.dp(page.getContext(), 24) : original;
            if (params.bottomMargin != wanted) {
                params.bottomMargin = wanted;
                controls.setLayoutParams(params);
            }
        });
    }

    /**
     * 应用画取景框时把屏幕坐标当成控件内坐标用，只在整页显示时看着正常。这里断开它的
     * 自动更新，改成画面正中的方框；识别范围是另外按相对位置算的，不受影响。
     */
    private static void centerScanFrame(View page) {
        View finder = Hook.byName(page, "scale_finder_view");
        View ray = Hook.byName(page, "scan_ray_view");
        if (finder == null || ray == null) {
            return;
        }
        try {
            ray.getClass().getMethod("setFinderView", finder.getClass()).invoke(ray, new Object[]{null});
            Method target = finder.getClass()
                    .getMethod("setTargetLocation", int.class, int.class, int.class, int.class);
            Runnable place = () -> {
                int side = Math.round(Math.min(finder.getWidth(), finder.getHeight()) * 0.72f);
                int left = (finder.getWidth() - side) / 2;
                int top = (finder.getHeight() - side) / 2;
                try {
                    target.invoke(finder, left, top, left + side, top + side);
                } catch (ReflectiveOperationException e) {
                    XposedBridge.log("TmCampusPurify: scan frame: " + e);
                }
            };
            finder.addOnLayoutChangeListener((view, l, t, r, b, oldL, oldT, oldR, oldB) -> view.post(place));
            finder.post(place);
        } catch (ReflectiveOperationException e) {
            XposedBridge.log("TmCampusPurify: scan frame: " + e);
        }
        View line = Hook.byName(page, "iv_scan");
        if (line instanceof ImageView) {
            // 扫描线原是粉红色，和取景框统一成蓝色
            ((ImageView) line).setColorFilter(new ColorMatrixColorFilter(Hook.rotateHue(-125)));
        }
    }

    /** 网页扫码识别后可能在同一个窗口里跳到下一页，那时恢复成整页。 */
    private static void leaveWhenNavigated(Activity activity, ViewGroup frame, View page) {
        page.getViewTreeObserver().addOnPreDrawListener(new ViewTreeObserver.OnPreDrawListener() {
            private View web;
            private Method getUrl;

            @Override
            public boolean onPreDraw() {
                // 网页控件找到一次就记住，不必每帧遍历
                if (web == null || !web.isAttachedToWindow()) {
                    web = findWebView(page);
                    getUrl = web == null ? null : urlGetter(web);
                }
                Object url;
                try {
                    url = web == null ? null : getUrl.invoke(web);
                } catch (ReflectiveOperationException e) {
                    url = null;
                }
                if (url == null || url.toString().contains(WEB_SCAN)) {
                    return true;
                }
                page.getViewTreeObserver().removeOnPreDrawListener(this);
                restore(activity, frame, page);
                return true;
            }
        });
    }

    private static void restore(Activity activity, ViewGroup frame, View page) {
        page.setTag(null);
        SHOWN.remove(activity);
        FrameLayout.LayoutParams params = (FrameLayout.LayoutParams) page.getLayoutParams();
        params.height = ViewGroup.LayoutParams.MATCH_PARENT;
        params.setMargins(0, 0, 0, 0);
        page.setLayoutParams(params);
        page.setClipToOutline(false);
        frame.setOnClickListener(null);
        activity.getWindow().setBackgroundDrawable(new ColorDrawable(Ui.PAGE));
        View title = Hook.byName(page, "title_bar");
        if (title != null) {
            title.setVisibility(View.VISIBLE);
        }
    }

    /** 系统内核和 UC 内核的网页控件没有共同父类，按类名和 getUrl 方法识别。 */
    private static View findWebView(View view) {
        if (view.getClass().getName().contains("WebView") && urlGetter(view) != null) {
            return view;
        }
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) {
                View found = findWebView(group.getChildAt(i));
                if (found != null) {
                    return found;
                }
            }
        }
        return null;
    }

    private static Method urlGetter(View view) {
        try {
            return view.getClass().getMethod("getUrl");
        } catch (NoSuchMethodException e) {
            // 名字里带 WebView 的外层容器没有这个方法
            return null;
        }
    }
}
