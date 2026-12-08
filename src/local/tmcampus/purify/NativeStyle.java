package local.tmcampus.purify;

import android.app.Activity;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.ColorMatrixColorFilter;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.graphics.drawable.StateListDrawable;
import android.os.SystemClock;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewTreeObserver;
import android.widget.ImageView;
import android.widget.ScrollView;
import android.widget.TextView;

/**
 * 原生页面。下面列出的页面按“浅色底”识别卡片和底板，统一换成半透明分组样式，不逐页写布局；
 * 其余页面只把白色标题栏换成页面底色。
 */
final class NativeStyle {
    private static final String TAG = "tm-campus-purify-styled";
    private static final String[] GROUPED = {".SystemMessageActivity", ".SessionActivity", ".InteractiveActivity",
            ".MemberActivity", ".ChooseCampusActivity", ".AiNoteSettingActivity"};

    /** 用子类标记换过的背景，重复扫描时不会再处理一遍。 */
    private static final class Surface extends GradientDrawable {
        Surface(int color, float radius) {
            setColor(color);
            setCornerRadius(radius);
        }
    }

    static void apply(Activity activity) {
        String name = activity.getClass().getName();
        if (!name.startsWith("com.tmall.campus.") || Sheet.isSheet(activity)) {
            return;
        }
        ViewGroup content = activity.findViewById(android.R.id.content);
        beforeNextDraw(content, () -> {
            if (content.getChildCount() == 0) {
                return;
            }
            View root = content.getChildAt(0);
            if (!isGrouped(name)) {
                softenTitleBar(activity, root);
                return;
            }
            if (TAG.equals(root.getTag())) {
                return;
            }
            root.setTag(TAG);
            Ui.Backdrop backdrop = new Ui.Backdrop(true);
            Runnable restyle;
            if (name.endsWith(".MemberActivity")) {
                restyle = () -> {
                    prepareMemberCode(root, backdrop);
                    walk(root, root, false);
                };
            } else {
                activity.getWindow().setStatusBarColor(Ui.PAGE);
                restyle = () -> {
                    if (root.getBackground() != backdrop) {
                        root.setBackground(backdrop);
                    }
                    walk(root, root, false);
                    recolorNotice(root);
                };
            }
            restyle.run();
            keepStyled(root, restyle);
        });
    }

    /**
     * 列表项和 Fragment 内容后来才加进来，应用也会改回自己的底色。布局或滚动过的那一帧立刻
     * 重扫；只改颜色不引起布局的情况隔 250 毫秒补查一次。背景动画的帧不用每次都扫。
     */
    private static void keepStyled(View root, Runnable restyle) {
        boolean[] changed = {false};
        long[] last = {0};
        root.getViewTreeObserver().addOnGlobalLayoutListener(() -> changed[0] = true);
        root.getViewTreeObserver().addOnScrollChangedListener(() -> changed[0] = true);
        root.getViewTreeObserver().addOnPreDrawListener(() -> {
            long now = SystemClock.uptimeMillis();
            if (changed[0] || now - last[0] >= 250) {
                changed[0] = false;
                last[0] = now;
                restyle.run();
            }
            return true;
        });
    }

    /** 布局完成、画出来之前执行，原样式不会先露出来。 */
    private static void beforeNextDraw(View view, Runnable action) {
        view.getViewTreeObserver().addOnPreDrawListener(new ViewTreeObserver.OnPreDrawListener() {
            @Override
            public boolean onPreDraw() {
                view.getViewTreeObserver().removeOnPreDrawListener(this);
                action.run();
                return true;
            }
        });
        view.invalidate();
    }

    private static boolean isGrouped(String name) {
        if (name.startsWith("com.tmall.campus.profile.ui.")) {
            return !name.contains("ProfilePost");
        }
        for (String suffix : GROUPED) {
            if (name.endsWith(suffix)) {
                return true;
            }
        }
        return false;
    }

    /**
     * 浅色底的处理：整页或列表的底板去掉；卡片换成半透明圆角；卡片里面的浅色底去掉，
     * 避免两层描边叠在一起。
     */
    private static void walk(View view, View root, boolean inCard) {
        if (isTitleBar(view)) {
            clear(view);
            return;
        }
        Drawable background = view.getBackground();
        if (background instanceof Surface) {
            inCard = true;
        } else if ((view instanceof ViewGroup || view instanceof TextView) && view.getWidth() > 0
                && isLight(background)) {
            int radius = Ui.dp(view.getContext(), 18);
            if (view == root || isList(view) || view instanceof ScrollView
                    || view.getHeight() >= root.getHeight() * 0.7f) {
                view.setBackground(null);
            } else if (view.getHeight() >= Ui.dp(view.getContext(), 8)) {
                if (inCard) {
                    view.setBackground(null);
                } else if (view.getWidth() < root.getWidth() * 0.4f) {
                    view.setBackground(new Surface(Ui.CARD, Math.min(radius, view.getHeight() / 2f)));
                } else {
                    Surface surface = new Surface(Ui.CARD, radius);
                    surface.setStroke(1, 0xE6FFFFFF);
                    view.setBackground(surface);
                    view.setClipToOutline(true);
                    if (view.getWidth() >= root.getWidth()) {
                        inset(view);
                    }
                    inCard = true;
                }
            }
        }
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) {
                walk(group.getChildAt(i), root, inCard);
            }
        }
    }

    /** 不透明且接近白色（含很浅的灰和粉）的底。 */
    private static boolean isLight(Drawable drawable) {
        if (drawable instanceof StateListDrawable) {
            return isLight(drawable.getCurrent());
        }
        if (drawable instanceof RippleDrawable) {
            RippleDrawable ripple = (RippleDrawable) drawable;
            return ripple.getNumberOfLayers() > 0 && isLight(ripple.getDrawable(0));
        }
        int color;
        if (drawable instanceof ColorDrawable) {
            color = ((ColorDrawable) drawable).getColor();
        } else if (drawable instanceof GradientDrawable) {
            ColorStateList colors = ((GradientDrawable) drawable).getColor();
            if (colors == null) {
                return false;
            }
            color = colors.getDefaultColor();
        } else {
            return false;
        }
        return Color.alpha(color) >= 0xF0
                && Math.min(Color.red(color), Math.min(Color.green(color), Color.blue(color))) >= 0xEC;
    }

    /** 原本通栏相连的行，换成卡片后要彼此分开。 */
    private static void inset(View view) {
        if (view.getLayoutParams() instanceof ViewGroup.MarginLayoutParams) {
            ViewGroup.MarginLayoutParams params = (ViewGroup.MarginLayoutParams) view.getLayoutParams();
            int side = Ui.dp(view.getContext(), 12);
            int gap = Ui.dp(view.getContext(), 4);
            params.setMargins(side, gap, side, gap);
            view.setLayoutParams(params);
        }
    }

    private static boolean isList(View view) {
        for (Class<?> type = view.getClass(); type != null; type = type.getSuperclass()) {
            if (type.getName().endsWith(".RecyclerView")) {
                return true;
            }
        }
        return false;
    }

    /** 会员码页换底色和按钮颜色；卡片本身由通用规则处理。 */
    private static void prepareMemberCode(View root, Ui.Backdrop backdrop) {
        View page = Hook.byName(root, "cl_root");
        if (page == null) {
            return;
        }
        // 应用会按会员状态改底色和背景图
        if (page.getBackground() != backdrop) {
            page.setBackground(backdrop);
        }
        View picture = Hook.byName(page, "iv_bg");
        if (picture != null) {
            picture.setAlpha(0f);
        }
        for (String id : new String[]{"status_bar_placeholder", "title_bar"}) {
            View view = Hook.byName(page, id);
            if (view != null && view.getBackground() != null) {
                view.setBackground(null);
            }
        }
        for (String id : new String[]{"quick_pay_action_btn", "union_pay_action_btn", "bind_tb_tv"}) {
            View button = Hook.byName(page, id);
            if (button instanceof TextView && !(button.getBackground() instanceof Surface)) {
                button.setBackground(new Surface(0x1F007AFF, Ui.dp(button.getContext(), 100)));
                ((TextView) button).setTextColor(Ui.BLUE);
            }
        }
    }

    private static void softenTitleBar(Activity activity, View view) {
        if (isTitleBar(view)) {
            Drawable background = view.getBackground();
            if (background instanceof ColorDrawable && ((ColorDrawable) background).getColor() == Color.WHITE) {
                view.setBackgroundColor(Ui.PAGE);
                // 透明的状态栏说明页面自己画到了顶部，这时不能给它铺色
                if (activity.getWindow().getStatusBarColor() == Color.WHITE) {
                    activity.getWindow().setStatusBarColor(Ui.PAGE);
                }
            }
        } else if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) {
                softenTitleBar(activity, group.getChildAt(i));
            }
        }
    }

    private static boolean isTitleBar(View view) {
        return view.getClass().getName().endsWith("CampusTitleBar");
    }

    private static void clear(View view) {
        if (view.getBackground() != null) {
            view.setBackground(null);
        }
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) {
                clear(group.getChildAt(i));
            }
        }
    }

    /** 消息页顶部的通知提示条是粉色配色，换成和其他页面一致的蓝色。 */
    private static void recolorNotice(View root) {
        View open = Hook.byName(root, "tv_open");
        View notice = Hook.byName(root, "rl_notice_tip");
        if (!(notice instanceof ViewGroup) || !(open instanceof TextView)) {
            return;
        }
        if (((TextView) open).getCurrentTextColor() != Ui.BLUE) {
            ((TextView) open).setTextColor(Ui.BLUE);
            View icon = Hook.byName(notice, "iv");
            if (icon instanceof ImageView) {
                ((ImageView) icon).setColorFilter(new ColorMatrixColorFilter(Hook.rotateHue(-125)));
            }
        }
    }
}
