package local.tmcampus.purify;

import android.animation.ValueAnimator;
import android.app.Activity;
import android.content.res.Resources;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.ColorMatrix;
import android.graphics.ColorMatrixColorFilter;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.LayerDrawable;
import android.os.Handler;
import android.os.Looper;
import android.view.PixelCopy;
import android.view.View;
import android.view.Window;
import android.view.WindowInsets;

import java.util.function.BiConsumer;

/**
 * 毛玻璃效果。系统的跨窗口模糊各家手机支持不一，这里改为截取上一页的画面缩小后模糊；
 * 画面只留在内存里。
 */
final class Frost {
    private static final int SHRINK = 12;

    /** 把上一页的模糊画面铺满弹窗背后；截不到时保持纯色压暗。 */
    static void behind(Activity previous, Window window, int dim) {
        capture(previous, (picture, area) -> show(window, previous.getResources(), picture, dim));
    }

    /**
     * @param ready 在主线程拿到模糊后的小图，area 是它在屏幕上对应的范围；截不到时不会调用
     */
    static void capture(Activity previous, BiConsumer<Bitmap, Rect> ready) {
        View decor = previous.getWindow().getDecorView();
        WindowInsets insets = decor.getRootWindowInsets();
        // 导航栏那一条不在上一页的画面里，截进去会变成黑边
        int height = decor.getHeight()
                - (insets == null ? 0 : insets.getInsets(WindowInsets.Type.navigationBars()).bottom);
        if (decor.getWidth() < SHRINK || height < SHRINK) {
            return;
        }
        Rect area = new Rect(0, 0, decor.getWidth(), height);
        Bitmap small = Bitmap.createBitmap(area.width() / SHRINK, area.height() / SHRINK, Bitmap.Config.ARGB_8888);
        try {
            Handler main = new Handler(Looper.getMainLooper());
            PixelCopy.request(previous.getWindow(), area, small, result -> {
                if (result != PixelCopy.SUCCESS) {
                    return;
                }
                // 模糊计算放到后台，弹窗的入场动画正在主线程上跑
                new Thread(() -> {
                    blur(small);
                    main.post(() -> ready.accept(small, area));
                }).start();
            }, main);
        } catch (IllegalArgumentException e) {
            // 上一页的窗口已经没有画面可截
        }
    }

    private static void show(Window window, Resources resources, Bitmap picture, int dim) {
        BitmapDrawable blurred = new BitmapDrawable(resources, picture);
        blurred.setFilterBitmap(true);
        LayerDrawable background = new LayerDrawable(new Drawable[]{blurred, new ColorDrawable(dim)});
        window.setBackgroundDrawable(background);
        ValueAnimator fade = ValueAnimator.ofInt(0, 255);
        fade.addUpdateListener(animator -> background.setAlpha((int) animator.getAnimatedValue()));
        fade.setDuration(180);
        fade.start();
    }

    /**
     * 面板的磨砂底：按面板在屏幕上的位置画出它正后方那块模糊画面，再罩一层白。
     * 面板上方露出的页面不受影响。
     */
    static final class Pane extends Drawable {
        private final Paint paint = new Paint(Paint.FILTER_BITMAP_FLAG);
        private final Bitmap picture;
        private final Rect area;
        private final View panel;
        private final int tint;

        Pane(Bitmap picture, Rect area, View panel, int tint) {
            this.picture = picture;
            this.area = area;
            this.panel = panel;
            this.tint = tint;
        }

        @Override
        public void draw(Canvas canvas) {
            int[] frame = new int[2];
            ((View) panel.getParent()).getLocationInWindow(frame);
            // 用布局位置而不是当前位置，滑入动画期间底图跟着面板走
            Rect target = new Rect(area);
            target.offset(-frame[0] - panel.getLeft(), -frame[1] - panel.getTop());
            canvas.drawBitmap(picture, null, target, paint);
            canvas.drawColor(tint);
        }

        @Override
        public void setAlpha(int alpha) {
        }

        @Override
        public void setColorFilter(ColorFilter filter) {
        }

        @Override
        @SuppressWarnings("deprecation")
        public int getOpacity() {
            return PixelFormat.TRANSLUCENT;
        }
    }

    /**
     * 去掉页面自带的浅色底和浅色装饰，让弹窗自己的背景透出来；深色文字、图标和按钮保持不透明。
     * 亮度 214 以上全透明，204 以下不透明。支付页金额后面的条纹和细线在 215 以上，
     * “完成”按钮的灰边是 203，门槛卡在两者之间。
     */
    static void keyOutLight(View view) {
        Paint paint = new Paint();
        paint.setColorFilter(new ColorMatrixColorFilter(new ColorMatrix(new float[]{
                1, 0, 0, 0, 0,
                0, 1, 0, 0, 0,
                0, 0, 1, 0, 0,
                -5.43f, -18.23f, -1.84f, 21.4f, 0})));
        view.setLayerType(View.LAYER_TYPE_HARDWARE, paint);
    }

    /** 三遍均值模糊，效果接近高斯模糊。 */
    private static void blur(Bitmap bitmap) {
        int w = bitmap.getWidth();
        int h = bitmap.getHeight();
        int[] from = new int[w * h];
        int[] to = new int[w * h];
        bitmap.getPixels(from, 0, w, 0, 0, w, h);
        for (int pass = 0; pass < 3; pass++) {
            average(from, to, w, h, 1, w);
            average(to, from, h, w, w, 1);
        }
        bitmap.setPixels(from, 0, w, 0, 0, w, h);
    }

    private static void average(int[] from, int[] to, int length, int lines, int step, int lineStep) {
        int radius = 3;
        for (int line = 0; line < lines; line++) {
            int start = line * lineStep;
            for (int i = 0; i < length; i++) {
                int red = 0;
                int green = 0;
                int blue = 0;
                for (int offset = -radius; offset <= radius; offset++) {
                    int pixel = from[start + Math.max(0, Math.min(length - 1, i + offset)) * step];
                    red += pixel >> 16 & 0xFF;
                    green += pixel >> 8 & 0xFF;
                    blue += pixel & 0xFF;
                }
                int count = radius * 2 + 1;
                to[start + i * step] = 0xFF000000 | red / count << 16 | green / count << 8 | blue / count;
            }
        }
    }
}
