package local.tmcampus.purify;

import android.content.Context;
import android.graphics.Outline;
import android.graphics.Rect;
import android.graphics.drawable.Drawable;
import android.os.SystemClock;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewOutlineProvider;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.regex.Pattern;

/**
 * 重新排版的“我的”页，盖在原页面上。数字和名字读原页面控件，点击也转给原控件，
 * 所以登录判断、跳转和埋点都不变。刚打开时先用同样的底色盖住原页面，避免它闪现；几秒内还没
 * 加载出钱包、卡券、地址这一排入口就让开，错误页和登录引导照常可见。
 */
final class ProfilePage {
    private static final String TAG = "tm-campus-purify-profile";
    private static final Pattern DIGIT = Pattern.compile("\\d");

    private final ViewGroup root;
    private final ScrollView scroll;
    private final LinearLayout column;
    private String shown = "";
    private boolean showOriginal;
    private long lastSync;
    private boolean waiting;
    private boolean gaveUp;
    private boolean watchingFocus;
    private boolean trailing;
    /** 卡券、地址这一排出现的时间。钱包入口可能晚一点才加载出来，等一会儿还没有才提示。 */
    private long readySince;
    private static final long WALLET_WAIT_MILLIS = 3000;
    private final Rect onScreen = new Rect();
    private final Runnable trailingSync = () -> {
        trailing = false;
        sync();
    };

    static void attach(ViewGroup root) {
        if (root.findViewWithTag(TAG) == null) {
            new ProfilePage(root);
        }
    }

    private ProfilePage(ViewGroup root) {
        this.root = root;
        Context context = root.getContext();
        scroll = new ScrollView(context);
        scroll.setTag(TAG);
        scroll.setBackground(new Ui.Backdrop());
        scroll.setClickable(true);
        scroll.setFillViewport(true);
        column = new LinearLayout(context);
        column.setOrientation(LinearLayout.VERTICAL);
        int statusBar = context.getResources().getIdentifier("status_bar_height", "dimen", "android");
        column.setPadding(0, statusBar == 0 ? 0 : context.getResources().getDimensionPixelSize(statusBar),
                0, Ui.dp(context, 24));
        scroll.addView(column);
        column.addView(title(context));
        // 原页面是约束布局，宽高用实际值铺满
        root.addView(scroll, new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        scroll.setElevation(Ui.dp(context, 8));
        scroll.setOutlineProvider(null);
        // 同样宽度的新余额不会触发重新布局，只有重绘能保证看到，所以挂在绘制前核对。
        // 这个回调跟着整个窗口的每一帧走：看得见时最多 250 毫秒核对一次，在别的标签页时 1 秒一次；
        // 跳过的那次补做一次，避免漏掉最后的变化
        root.getViewTreeObserver().addOnPreDrawListener(() -> {
            boolean visible = root.getGlobalVisibleRect(onScreen);
            if (!visible && showOriginal) {
                // 看原版页面时切到别的标签，回来恢复成新版
                showOriginal = false;
                shown = "";
            }
            if (SystemClock.uptimeMillis() - lastSync >= (visible ? 250 : 1000)) {
                sync();
            } else if (!trailing) {
                trailing = true;
                root.postDelayed(trailingSync, 250);
            }
            return true;
        });
        sync();
    }

    private void sync() {
        lastSync = SystemClock.uptimeMillis();
        View list = byId("rv_profile");
        TextView wallet = labelled(list, "钱包");
        // 新用户还没开通钱包，这一排只有卡券和地址
        boolean ready = (wallet != null || labelled(list, "卡券") != null || labelled(list, "地址") != null)
                && !showOriginal;
        // 页面可能在屏幕外提前创建，从真正看得见时才开始计时
        if (!ready && !waiting && root.getGlobalVisibleRect(onScreen)) {
            waiting = true;
            root.postDelayed(() -> {
                gaveUp = true;
                sync();
            }, 3000);
        }
        int visibility = ready || !gaveUp && !showOriginal ? View.VISIBLE : View.GONE;
        if (scroll.getVisibility() != visibility) {
            scroll.setVisibility(visibility);
        }
        View original = byId("smart_refresh");
        if (original != null) {
            original.setImportantForAccessibility(ready ? View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
                    : View.IMPORTANT_FOR_ACCESSIBILITY_AUTO);
        }
        if (!ready) {
            return;
        }
        long now = SystemClock.uptimeMillis();
        if (readySince == 0) {
            readySince = now;
            root.postDelayed(this::sync, WALLET_WAIT_MILLIS + 50);
        }
        boolean walletMissing = wallet == null && now - readySince >= WALLET_WAIT_MILLIS;
        View unpaid = byId("ll_unpaid_order");
        boolean hasUnpaid = unpaid != null && unpaid.getVisibility() == View.VISIBLE && unpaid.getHeight() > 0;
        // 页面每次布局都会回调，内容没变时不重建
        String state = textOf("tv_user_name") + '|' + textOf("tv_campus_name") + '|' + valueOf(wallet)
                + '|' + valueOf(labelled(list, "卡券")) + '|' + (labelled(list, "地址") != null)
                + '|' + (labelled(list, "课程表") != null) + '|' + (labelled(list, "投诉反馈") != null)
                + '|' + unread() + '|' + hasUnpaid + '|' + System.identityHashCode(avatarSource())
                + '|' + (certify() != null) + '|' + (wallet != null) + '|' + walletMissing;
        if (!state.equals(shown)) {
            shown = state;
            // 头像只在重建时复制一份
            Drawable avatar = avatar();
            column.post(() -> build(avatar, hasUnpaid, walletMissing));
        }
    }

    private void build(Drawable avatar, boolean hasUnpaid, boolean walletMissing) {
        Context context = root.getContext();
        View list = byId("rv_profile");
        column.removeAllViews();
        column.addView(title(context));

        LinearLayout person = Ui.card(context);
        person.setOrientation(LinearLayout.HORIZONTAL);
        person.setGravity(Gravity.CENTER_VERTICAL);
        person.setPadding(Ui.dp(context, 16), Ui.dp(context, 14), Ui.dp(context, 14), Ui.dp(context, 14));
        ImageView photo = new ImageView(context);
        photo.setBackground(Ui.round(0x24007AFF, Ui.dp(context, 30)));
        photo.setScaleType(ImageView.ScaleType.CENTER_CROP);
        photo.setImageDrawable(avatar);
        photo.setOutlineProvider(new ViewOutlineProvider() {
            @Override
            public void getOutline(View view, Outline outline) {
                outline.setOval(0, 0, view.getWidth(), view.getHeight());
            }
        });
        photo.setClipToOutline(true);
        person.addView(photo, new LinearLayout.LayoutParams(Ui.dp(context, 56), Ui.dp(context, 56)));
        LinearLayout names = new LinearLayout(context);
        names.setOrientation(LinearLayout.VERTICAL);
        names.addView(Ui.title(context, textOf("tv_user_name"), 20));
        names.addView(Ui.text(context, textOf("tv_campus_name"), 13, Ui.SECONDARY));
        LinearLayout.LayoutParams grow = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1);
        grow.setMarginStart(Ui.dp(context, 14));
        person.addView(names, grow);
        ImageView arrow = new ImageView(context);
        arrow.setImageDrawable(Glyph.chevron(0xFFB4B4BA));
        person.addView(arrow, new LinearLayout.LayoutParams(Ui.dp(context, 16), Ui.dp(context, 16)));
        person.setStateListAnimator(Ui.pressScale());
        person.setOnClickListener(v -> press(byId("tv_user_name")));
        column.addView(person, Ui.cardParams(context));

        LinearLayout money = Ui.card(context);
        if (labelled(list, "钱包") != null) {
            entry(money, list, "钱包", Glyph.wallet(0xFF1F9D49), 0xFF1F9D49);
        } else if (walletMissing) {
            // 钱包、首页的饮水入口都要在列表里选过所在大学才会出现，用定位带出的学校不算
            Ui.row(money, Glyph.wallet(0xFF1F9D49), 0xFF1F9D49, "钱包", "先选所在大学",
                    v -> Hook.chooseCampus(v.getContext()));
        }
        entry(money, list, "卡券", Glyph.ticket(0xFFD97A00), 0xFFD97A00);
        entry(money, list, "地址", Glyph.pin(0xFFE0352B), 0xFFE0352B);
        add(money);

        LinearLayout daily = Ui.card(context);
        // 还没通过学生认证时原页面顶部有“立即认证”，新版里只留这个入口，不搬权益宣传
        if (certify() != null) {
            Ui.row(daily, Glyph.code(Ui.BLUE), Ui.BLUE, "学生认证", "去认证", v -> press(certify()));
        }
        if (hasUnpaid) {
            Ui.row(daily, Glyph.receipt(0xFFE0352B), 0xFFE0352B, "待支付订单", "去支付",
                    v -> press(byId("ll_unpaid_order")));
        }
        View allOrders = byId("tv_view_all");
        if (allOrders != null) {
            Ui.row(daily, Glyph.receipt(Ui.BLUE), Ui.BLUE, "我的订单", null, v -> press(byId("tv_view_all")));
        }
        entry(daily, list, "课程表", Glyph.calendar(0xFF9440C2), 0xFF9440C2);
        add(daily);

        LinearLayout other = Ui.card(context);
        if (byId("iv_member_code") != null) {
            Ui.row(other, Glyph.code(0xFF0A84C6), 0xFF0A84C6, "会员码", null, v -> press(byId("iv_member_code")));
        }
        String unread = unread();
        Ui.row(other, Glyph.message(Ui.BLUE), Ui.BLUE, "消息", unread.isEmpty() ? null : unread,
                v -> press(byId("iv_message")));
        Ui.row(other, Glyph.gear(Ui.SECONDARY), Ui.SECONDARY, "设置", null, v -> press(byId("iv_setting")));
        entry(other, list, "投诉反馈", Glyph.headset(0xFF5856D6), 0xFF5856D6);
        add(other);

        // 兜底：没有搬过来的内容仍可从原版页面进入，切走再回来恢复
        TextView original = Ui.text(context, "查看原版页面", 15, Ui.BLUE);
        original.setGravity(Gravity.CENTER);
        original.setMinHeight(Ui.dp(context, 48));
        original.setOnClickListener(v -> {
            showOriginal = true;
            shown = "";
            scroll.setVisibility(View.GONE);
            if (!watchingFocus) {
                watchingFocus = true;
                root.getViewTreeObserver().addOnWindowFocusChangeListener(focus -> {
                    if (focus) {
                        showOriginal = false;
                    }
                });
            }
        });
        column.addView(original);
    }

    private static TextView title(Context context) {
        TextView title = Ui.title(context, "我的", 32);
        title.setPadding(Ui.dp(context, 20), Ui.dp(context, 24), 0, Ui.dp(context, 14));
        return title;
    }

    private void add(LinearLayout card) {
        if (card.getChildCount() > 0) {
            column.addView(card, Ui.cardParams(root.getContext()));
        }
    }

    /** 原页面上有同名入口才显示这一行。 */
    private void entry(LinearLayout card, View list, String name, Glyph glyph, int color) {
        TextView label = labelled(list, name);
        if (label == null) {
            return;
        }
        String value = valueOf(label);
        Ui.row(card, glyph, color, name, value.isEmpty() ? null : value,
                v -> press(labelled(byId("rv_profile"), name)));
    }

    /** 从控件往上找到第一个可点的，当作用户点了它。 */
    private static void press(View view) {
        for (Object node = view; node instanceof View; node = ((View) node).getParent()) {
            if (((View) node).hasOnClickListeners()) {
                ((View) node).performClick();
                return;
            }
        }
    }

    private TextView certifyView;
    private long certifySearched;

    /** 每次核对都会问，整页遍历较慢：找到过就核对那一个，没找到时隔一会儿才重找。 */
    private TextView certify() {
        if (certifyView != null && certifyView.isShown()
                && certifyView.getText().toString().contains("立即认证")) {
            return certifyView;
        }
        long now = SystemClock.uptimeMillis();
        if (now - certifySearched < 2000) {
            return null;
        }
        certifySearched = now;
        certifyView = containing(root, "立即认证");
        return certifyView;
    }

    /** 文字里含有 text 的可见控件，按钮文字后面可能跟着箭头之类的符号。 */
    private static TextView containing(View view, String text) {
        if (view.getVisibility() != View.VISIBLE || view.getTag() == TAG) {
            return null;
        }
        if (view instanceof TextView) {
            return ((TextView) view).getText().toString().contains(text) ? (TextView) view : null;
        }
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) {
                TextView hit = containing(group.getChildAt(i), text);
                if (hit != null) {
                    return hit;
                }
            }
        }
        return null;
    }

    private static TextView labelled(View view, String label) {
        if (view instanceof TextView && label.contentEquals(((TextView) view).getText())) {
            return view.getVisibility() == View.VISIBLE ? (TextView) view : null;
        }
        if (view instanceof ViewGroup && view.getVisibility() == View.VISIBLE) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) {
                TextView hit = labelled(group.getChildAt(i), label);
                if (hit != null) {
                    return hit;
                }
            }
        }
        return null;
    }

    /** 入口名称旁边的数值（余额、卡券张数），只认含数字的文字。 */
    private static String valueOf(TextView label) {
        if (label == null || !(label.getParent() instanceof ViewGroup)) {
            return "";
        }
        ViewGroup parent = (ViewGroup) label.getParent();
        for (int i = 0; i < parent.getChildCount(); i++) {
            View child = parent.getChildAt(i);
            if (child != label && child instanceof TextView && child.getVisibility() == View.VISIBLE) {
                String text = ((TextView) child).getText().toString();
                if (DIGIT.matcher(text).find()) {
                    return text;
                }
            }
        }
        return "";
    }

    private View byId(String name) {
        return Hook.byName(root, name);
    }

    private String textOf(String name) {
        View view = byId(name);
        return view instanceof TextView ? ((TextView) view).getText().toString() : "";
    }

    private String unread() {
        View view = byId("unread_message_count_tv");
        return view instanceof TextView && view.getVisibility() == View.VISIBLE
                ? ((TextView) view).getText().toString() : "";
    }

    private Drawable avatarSource() {
        View view = byId("iv_avatar");
        return view instanceof ImageView ? ((ImageView) view).getDrawable() : null;
    }

    /** 同一个图片对象不能给两个控件用，复制一份。 */
    private Drawable avatar() {
        Drawable image = avatarSource();
        if (image == null || image.getConstantState() == null) {
            return image;
        }
        return image.getConstantState().newDrawable(root.getResources());
    }
}
