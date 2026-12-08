package local.tmcampus.purify;

import android.animation.Animator;
import android.animation.ObjectAnimator;
import android.animation.PropertyValuesHolder;
import android.animation.StateListAnimator;
import android.animation.ValueAnimator;
import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.os.SystemClock;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

/** 半透明 iOS 风格的公共部件：底色色晕、卡片、分组行。应用只有浅色界面，这里也只做浅色。 */
final class Ui {
    static final int BLUE = 0xFF007AFF;
    static final int TEXT = 0xFF000000;
    static final int SECONDARY = 0xFF6C6C72;
    static final int CARD = 0x9EFFFFFF;
    static final int PAGE = 0xFFF2F2F7;

    static int dp(Context context, float value) {
        return Math.round(value * context.getResources().getDisplayMetrics().density);
    }

    static TextView text(Context context, CharSequence content, float sp, int color) {
        TextView view = new TextView(context);
        view.setText(content);
        view.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        view.setTextColor(color);
        return view;
    }

    static TextView title(Context context, CharSequence content, float sp) {
        TextView view = text(context, content, sp, TEXT);
        view.setTypeface(Typeface.DEFAULT_BOLD);
        view.setAccessibilityHeading(true);
        return view;
    }

    static GradientDrawable round(int color, float radius) {
        GradientDrawable shape = new GradientDrawable();
        shape.setColor(color);
        shape.setCornerRadius(radius);
        return shape;
    }

    static Drawable pressable(Drawable content) {
        return new RippleDrawable(ColorStateList.valueOf(0x14000000), content, round(0xFFFFFFFF, 0));
    }

    /** 半透明白卡片。 */
    static LinearLayout card(Context context) {
        LinearLayout card = new LinearLayout(context);
        card.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable surface = round(CARD, dp(context, 18));
        surface.setStroke(1, 0xE6FFFFFF);
        card.setBackground(surface);
        card.setClipToOutline(true);
        return card;
    }

    static LinearLayout.LayoutParams cardParams(Context context) {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        params.setMargins(dp(context, 16), 0, dp(context, 16), dp(context, 14));
        return params;
    }

    /** 浅色同色底上的图标方块。 */
    static View badge(Context context, Glyph glyph, int color) {
        FrameLayout badge = new FrameLayout(context);
        badge.setBackground(round((color & 0x00FFFFFF) | 0x24000000, dp(context, 9)));
        ImageView icon = new ImageView(context);
        icon.setImageDrawable(glyph);
        badge.addView(icon, new FrameLayout.LayoutParams(dp(context, 19), dp(context, 19), Gravity.CENTER));
        return badge;
    }

    /** 分组里的一行：图标、标题、右侧值、箭头。行与行之间自动加细分隔线。 */
    static LinearLayout row(LinearLayout card, Glyph glyph, int color, String title, CharSequence value,
            View.OnClickListener open) {
        Context context = card.getContext();
        if (card.getChildCount() > 0) {
            View line = new View(context);
            line.setBackgroundColor(0x1F3C3C43);
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, 1);
            params.setMarginStart(dp(context, 58));
            card.addView(line, params);
        }
        LinearLayout row = new LinearLayout(context);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setMinimumHeight(dp(context, 52));
        row.setPadding(dp(context, 16), dp(context, 6), dp(context, 14), dp(context, 6));
        row.addView(badge(context, glyph, color), new LinearLayout.LayoutParams(dp(context, 30), dp(context, 30)));
        LinearLayout.LayoutParams grow = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1);
        grow.setMarginStart(dp(context, 12));
        row.addView(text(context, title, 17, TEXT), grow);
        if (value != null) {
            TextView detail = text(context, value, 15, SECONDARY);
            detail.setPadding(0, 0, dp(context, 8), 0);
            row.addView(detail);
        }
        ImageView arrow = new ImageView(context);
        arrow.setImageDrawable(Glyph.chevron(0xFFB4B4BA));
        row.addView(arrow, new LinearLayout.LayoutParams(dp(context, 16), dp(context, 16)));
        row.setBackground(pressable(null));
        row.setContentDescription(value == null ? title : title + " " + value);
        row.setScreenReaderFocusable(true);
        row.setOnClickListener(open);
        card.addView(row);
        return row;
    }

    static StateListAnimator pressScale() {
        StateListAnimator animator = new StateListAnimator();
        animator.addState(new int[]{android.R.attr.state_pressed}, scaleTo(0.96f, 90));
        animator.addState(new int[0], scaleTo(1f, 180));
        return animator;
    }

    private static Animator scaleTo(float scale, long millis) {
        return ObjectAnimator.ofPropertyValuesHolder((Object) null,
                PropertyValuesHolder.ofFloat(View.SCALE_X, scale),
                PropertyValuesHolder.ofFloat(View.SCALE_Y, scale)).setDuration(millis);
    }

    /**
     * 持续动画的公共节拍。几个动画对齐到同一时刻刷新，合并成一帧；页面在屏幕外或被弹窗盖住时
     * 不重绘，隔一会儿看一眼要不要恢复。
     */
    abstract static class Animated extends Drawable implements Runnable {
        private static final long FRAME_MILLIS = 40;
        private static final long IDLE_MILLIS = 300;
        private final Rect onScreen = new Rect();

        /** 在 draw 里调用。 */
        final void scheduleNextFrame() {
            // 先撤掉排过的那次，别处引起的重绘不会让节拍越排越多
            unscheduleSelf(this);
            // 系统会把定时回调提前约 10 毫秒执行，下一拍至少隔半个周期，否则紧接着又画一帧
            long soonest = SystemClock.uptimeMillis() + FRAME_MILLIS / 2;
            scheduleSelf(this, (soonest / FRAME_MILLIS + 1) * FRAME_MILLIS);
        }

        @Override
        public final void run() {
            Callback host = getCallback();
            if (host instanceof View
                    && (!((View) host).hasWindowFocus() || !((View) host).getGlobalVisibleRect(onScreen))) {
                scheduleSelf(this, SystemClock.uptimeMillis() + IDLE_MILLIS);
                return;
            }
            invalidateSelf();
        }

        @Override
        public void setAlpha(int alpha) {
        }

        @Override
        public void setColorFilter(ColorFilter filter) {
        }
    }

    /** 浅灰底上三块很淡的色晕，缓慢来回移动；系统关闭动画时保持静止。 */
    static final class Backdrop extends Animated {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final boolean fadeTop;
        private final Paint fade = new Paint();

        Backdrop() {
            this(false);
        }

        /** @param fadeTop 页面上方是纯色状态栏时，让顶部过渡到底色，避免接缝 */
        Backdrop(boolean fadeTop) {
            this.fadeTop = fadeTop;
        }

        @Override
        protected void onBoundsChange(Rect bounds) {
            if (fadeTop) {
                fade.setShader(new LinearGradient(0, 0, 0, bounds.height() * 0.16f, PAGE, PAGE & 0x00FFFFFF,
                        Shader.TileMode.CLAMP));
            }
        }

        @Override
        public void draw(Canvas canvas) {
            float w = getBounds().width();
            float h = getBounds().height();
            boolean moving = ValueAnimator.areAnimatorsEnabled();
            double t = moving ? SystemClock.uptimeMillis() / 1000.0 : 0;
            canvas.drawColor(PAGE);
            circle(canvas, 0x21007AFF, w * 0.1f, w * 0.1f, w * 0.48f, w, t, 17, 0);
            circle(canvas, 0x17AF52DE, w * 0.95f, w * 0.4f, w * 0.38f, w, t, 13, 2);
            circle(canvas, 0x1F32ADE6, w * 0.1f, h * 0.76f, w * 0.43f, w, t, 21, 4);
            if (fadeTop) {
                canvas.drawRect(0, 0, w, h * 0.16f, fade);
            }
            if (moving) {
                scheduleNextFrame();
            }
        }

        /** 每个圆按自己的周期在原位附近画椭圆轨迹。 */
        private void circle(Canvas canvas, int color, float x, float y, float radius, float width,
                double seconds, double period, double phase) {
            double angle = seconds * 2 * Math.PI / period + phase;
            paint.setColor(color);
            canvas.drawCircle(x + (float) Math.sin(angle) * width * 0.14f,
                    y + (float) Math.cos(angle * 0.8) * width * 0.11f, radius, paint);
        }

        @Override
        @SuppressWarnings("deprecation")
        public int getOpacity() {
            return PixelFormat.OPAQUE;
        }
    }
}
