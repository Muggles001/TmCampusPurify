package local.tmcampus.purify;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.RadialGradient;
import android.graphics.Rect;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.os.SystemClock;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewParent;
import android.view.ViewTreeObserver;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.List;
import java.util.function.Consumer;

/**
 * 精简后的首页内容：居中的扫一扫圆钮，下面是校园饮水卡片和固定的饮水机。至少铺满列表可视区，
 * 设备多到放不下时跟着首页列表滚动。
 */
final class HomePanel extends LinearLayout {
    private static final String TAG = "tm-campus-purify-home";
    private static final int SCAN_SIZE = 184;
    private static final int CARD_HEIGHT = 104;
    private static final int COMPACT_CARD_HEIGHT = 76;
    private static final int WATER = 0xFF0A84C6;

    private final String entries;
    private final DeviceList devices;
    private View waterCard;
    private boolean shownDevices;
    private long lastClick;

    /**
     * 把 host 原有内容换成面板。url 为 null 表示该入口不存在。首页数据先给缓存再给联网结果，
     * 入口没变时保留原面板，重建会闪一下。
     */
    /** 面板上“选择所在大学”一行点开的地址，由调用方识别。 */
    static final String CHOOSE_CAMPUS = "tm-purify:choose-campus";

    /** @param needsCampus 首页数据里没有饮水入口，多半是还没选所在大学，加一行提示 */
    static void install(ViewGroup host, String scanUrl, String waterUrl, boolean needsCampus,
            Consumer<String> open, DeviceList.Actions actions) {
        String entries = scanUrl + "|" + waterUrl + "|" + needsCampus;
        HomePanel panel = host.findViewWithTag(TAG);
        if (panel != null && !panel.entries.equals(entries)) {
            host.removeView(panel);
            panel = null;
        }
        if (scanUrl == null && waterUrl == null) {
            return;
        }
        for (int i = 0; i < host.getChildCount(); i++) {
            if (host.getChildAt(i) != panel) {
                host.getChildAt(i).setVisibility(GONE);
            }
        }
        // 入口列表为空时应用会把整个入口区收起来，面板跟着看不见
        host.setVisibility(VISIBLE);
        if (panel == null) {
            panel = new HomePanel(host.getContext(), scanUrl, waterUrl, needsCampus, open, actions);
            host.addView(panel, new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT));
            panel.sizeBeforeFirstDraw();
        }
    }

    private HomePanel(Context context, String scanUrl, String waterUrl, boolean needsCampus,
            Consumer<String> open, DeviceList.Actions actions) {
        super(context);
        entries = scanUrl + "|" + waterUrl + "|" + needsCampus;
        setTag(TAG);
        setOrientation(VERTICAL);
        // 列表项自带 12dp 左右边距，这里补到 16dp
        setPadding(dp(4), 0, dp(4), dp(16));
        setClipChildren(false);
        setClipToPadding(false);

        FrameLayout center = new FrameLayout(context);
        center.setClipChildren(false);
        center.setMinimumHeight(dp(SCAN_SIZE + 48));
        if (scanUrl != null) {
            center.setBackground(new Rings(dp(SCAN_SIZE / 2), dp(SCAN_SIZE / 2 + 60)));
            center.addView(scanButton(scanUrl, open),
                    new FrameLayout.LayoutParams(dp(SCAN_SIZE), dp(SCAN_SIZE), Gravity.CENTER));
        }
        addView(center, new LayoutParams(LayoutParams.MATCH_PARENT, 0, 1));
        if (needsCampus) {
            LayoutParams params = new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT);
            params.bottomMargin = dp(8);
            addView(campusCard(open), params);
        }
        if (waterUrl != null) {
            // 字体放大时卡片随文字长高
            waterCard = waterCard(waterUrl, open);
            addView(waterCard, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT));
        }
        devices = new DeviceList(context, actions, this::showDevices);
        addView(devices, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT));
        showDevices();
    }

    /** 有固定设备时饮水卡片收窄、上移，给设备让出位置。 */
    private void showDevices() {
        List<Devices.Device> pinned = Devices.load(getContext());
        // 拖动排序和查到的名称都是列表自己改的，只有增删设备才需要重建
        if (shownDevices && devices.shows(pinned)) {
            return;
        }
        shownDevices = true;
        devices.show(pinned);
        if (waterCard != null) {
            boolean compact = !pinned.isEmpty();
            waterCard.setMinimumHeight(dp(compact ? COMPACT_CARD_HEIGHT : CARD_HEIGHT));
            waterCard.setPadding(dp(20), dp(compact ? 8 : 16), dp(16), dp(compact ? 8 : 16));
        }
    }

    /** 固定和取消固定发生在别的页面上，设备状态也随时会变，回到首页时对一次。 */
    @Override
    public void onWindowFocusChanged(boolean hasWindowFocus) {
        super.onWindowFocusChanged(hasWindowFocus);
        if (hasWindowFocus && !devices.isDragging()) {
            showDevices();
            devices.refresh();
        }
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        devices.refresh();
    }

    /** 面板和它往上几层容器的可见性、高度，诊断用。 */
    static String describe(View root) {
        View panel = root.findViewWithTag(TAG);
        if (panel == null) {
            return "";
        }
        StringBuilder text = new StringBuilder();
        View node = panel;
        for (int depth = 0; node != null && depth < 6; depth++) {
            text.append(node.getClass().getSimpleName()).append(':')
                    .append(node.getVisibility() == VISIBLE ? "v" : node.getVisibility() == GONE ? "g" : "i")
                    .append(node.getHeight()).append(' ');
            node = node.getParent() instanceof View ? (View) node.getParent() : null;
        }
        return text.toString();
    }

    static boolean isInstalled(View root) {
        return root.findViewWithTag(TAG) != null;
    }

    /** 先画矮的再撑高会跳一下，所以在第一帧之前按列表高度调整好。 */
    private void sizeBeforeFirstDraw() {
        getViewTreeObserver().addOnPreDrawListener(new ViewTreeObserver.OnPreDrawListener() {
            @Override
            public boolean onPreDraw() {
                View list = list();
                // 列表还没量出高度时留着监听，下一帧再试
                if (list != null && list.getHeight() == 0) {
                    return true;
                }
                getViewTreeObserver().removeOnPreDrawListener(this);
                if (list == null) {
                    return true;
                }
                int target = list.getHeight() - list.getPaddingTop() - list.getPaddingBottom();
                if (getMinimumHeight() == target) {
                    return true;
                }
                setMinimumHeight(target);
                return false;
            }
        });
    }

    private View list() {
        for (ViewParent parent = getParent(); parent instanceof View; parent = parent.getParent()) {
            if (isList((View) parent)) {
                return (View) parent;
            }
        }
        return null;
    }

    static boolean isList(View view) {
        for (Class<?> type = view.getClass(); type != null; type = type.getSuperclass()) {
            if ("androidx.recyclerview.widget.RecyclerView".equals(type.getName())) {
                return true;
            }
        }
        return false;
    }

    private View scanButton(String url, Consumer<String> open) {
        Context context = getContext();
        LinearLayout button = new LinearLayout(context);
        button.setOrientation(VERTICAL);
        button.setGravity(Gravity.CENTER);

        GradientDrawable circle = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                new int[]{0xD93D9BFF, 0xD9007AFF});
        circle.setShape(GradientDrawable.OVAL);
        button.setBackground(Ui.pressable(circle));
        button.setClipToOutline(true);

        button.addView(icon(Glyph.scan(0xFFFFFFFF)), new LayoutParams(dp(60), dp(60)));
        LayoutParams params = new LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT);
        params.topMargin = dp(12);
        button.addView(label("扫一扫", 0xFFFFFFFF), params);

        makeAction(button, "扫一扫", url, open);
        return button;
    }

    private View waterCard(String url, Consumer<String> open) {
        Context context = getContext();
        LinearLayout card = new LinearLayout(context);
        card.setGravity(Gravity.CENTER_VERTICAL);
        card.setMinimumHeight(dp(CARD_HEIGHT));
        card.setPadding(dp(20), dp(16), dp(16), dp(16));

        GradientDrawable surface = Ui.round(Ui.CARD, dp(18));
        surface.setStroke(1, 0xE6FFFFFF);
        card.setBackground(Ui.pressable(surface));
        card.setClipToOutline(true);

        FrameLayout medallion = new FrameLayout(context);
        GradientDrawable badge = Ui.round(0x1F0A84C6, dp(30));
        medallion.setBackground(badge);
        medallion.addView(icon(Glyph.drop(WATER)), new FrameLayout.LayoutParams(dp(32), dp(32), Gravity.CENTER));
        card.addView(medallion, new LayoutParams(dp(60), dp(60)));

        LayoutParams text = new LayoutParams(0, LayoutParams.WRAP_CONTENT, 1);
        text.setMarginStart(dp(16));
        card.addView(label("校园饮水", Ui.TEXT), text);
        card.addView(icon(Glyph.chevron(0xFFB4B4BA)), new LayoutParams(dp(24), dp(24)));

        makeAction(card, "校园饮水", url, open);
        return card;
    }

    /** 应用按所选大学下发饮水、钱包等服务，用定位自动带出的学校不算选过。 */
    private View campusCard(Consumer<String> open) {
        Context context = getContext();
        LinearLayout card = new LinearLayout(context);
        card.setGravity(Gravity.CENTER_VERTICAL);
        card.setPadding(dp(16), dp(12), dp(14), dp(12));
        GradientDrawable surface = Ui.round(Ui.CARD, dp(18));
        surface.setStroke(1, 0xE6FFFFFF);
        card.setBackground(Ui.pressable(surface));
        card.setClipToOutline(true);

        card.addView(Ui.badge(context, Glyph.pin(0xFFD97A00), 0xFFD97A00), new LayoutParams(dp(36), dp(36)));
        LinearLayout texts = new LinearLayout(context);
        texts.setOrientation(VERTICAL);
        TextView title = Ui.text(context, "选择所在大学", 17, Ui.TEXT);
        title.getPaint().setFakeBoldText(true);
        texts.addView(title);
        texts.addView(Ui.text(context, "选好才有饮水和钱包，请在列表里选，不要用定位", 13, Ui.SECONDARY));
        LayoutParams grow = new LayoutParams(0, LayoutParams.WRAP_CONTENT, 1);
        grow.setMarginStart(dp(12));
        card.addView(texts, grow);
        card.addView(icon(Glyph.chevron(0xFFB4B4BA)), new LayoutParams(dp(20), dp(20)));

        makeAction(card, "选择所在大学，选好才有饮水和钱包", CHOOSE_CAMPUS, open);
        return card;
    }

    private void makeAction(View view, String description, String url, Consumer<String> open) {
        view.setStateListAnimator(Ui.pressScale());
        view.setContentDescription(description);
        view.setScreenReaderFocusable(true);
        view.setOnClickListener(v -> {
            long now = SystemClock.elapsedRealtime();
            if (now - lastClick > 800) {
                lastClick = now;
                open.accept(url);
            }
        });
    }

    private ImageView icon(Drawable drawable) {
        ImageView view = new ImageView(getContext());
        view.setImageDrawable(drawable);
        view.setScaleType(ImageView.ScaleType.FIT_XY);
        view.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        return view;
    }

    private TextView label(String text, int color) {
        TextView view = Ui.title(getContext(), text, 20);
        view.setTextColor(color);
        view.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        return view;
    }

    private int dp(int value) {
        return Ui.dp(getContext(), value);
    }

    /**
     * 扫一扫外圈：几道光圈从圆钮边缘向外扩散、渐隐，贴着圆钮的柔光跟着明暗起伏。
     * 系统关闭动画时画两圈静止的。
     * 柔光画在这里而不用控件投影，投影会从半透明的圆钮内部透出来。
     */
    private static final class Rings extends Ui.Animated {
        private static final long PERIOD_MILLIS = 3600;
        private static final int WAVES = 3;

        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint glow = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final int button;
        private final int outer;

        Rings(int button, int outer) {
            this.button = button;
            this.outer = outer;
        }

        @Override
        protected void onBoundsChange(Rect bounds) {
            // 圆钮范围内保持透明，只在边缘外侧由浓到淡
            float reach = (outer - button) * 0.4f;
            float edge = button / (button + reach);
            glow.setShader(new RadialGradient(bounds.exactCenterX(), bounds.exactCenterY(), button + reach,
                    new int[]{0, 0, 0xFF007AFF, 0}, new float[]{0, edge * 0.98f, edge, 1}, Shader.TileMode.CLAMP));
        }

        @Override
        public void draw(Canvas canvas) {
            float limit = Math.min(getBounds().width(), getBounds().height()) / 2f;
            float reach = Math.min(outer, limit);
            float x = getBounds().exactCenterX();
            float y = getBounds().exactCenterY();
            boolean moving = ValueAnimator.areAnimatorsEnabled();
            long now = moving ? SystemClock.uptimeMillis() : 0;
            if (moving) {
                for (int i = 0; i < WAVES; i++) {
                    float t = (now + i * PERIOD_MILLIS / WAVES) % PERIOD_MILLIS / (float) PERIOD_MILLIS;
                    // 先快后慢地扩开；刚冒出时淡入，避免突然跳出一圈
                    float spread = 1 - (1 - t) * (1 - t);
                    float strength = Math.min(1, t * 6) * (1 - t);
                    paint.setColor(Math.round(0x48 * strength) << 24 | 0x007AFF);
                    canvas.drawCircle(x, y, button + (reach - button) * spread, paint);
                }
            } else {
                paint.setColor(0x12007AFF);
                canvas.drawCircle(x, y, reach, paint);
                paint.setColor(0x1A007AFF);
                canvas.drawCircle(x, y, (button + reach) / 2, paint);
            }
            double breath = Math.sin(now * 2 * Math.PI / PERIOD_MILLIS);
            glow.setAlpha((int) (0x40 + 0x18 * breath));
            canvas.drawCircle(x, y, button + (outer - button) * 0.4f, glow);
            if (moving) {
                scheduleNextFrame();
            }
        }

        @Override
        @SuppressWarnings("deprecation")
        public int getOpacity() {
            return PixelFormat.TRANSLUCENT;
        }
    }
}
