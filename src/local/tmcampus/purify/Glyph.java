package local.tmcampus.purify;

import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.drawable.Drawable;

/** 24×24 网格上的线性图标；模块资源在目标应用进程里取不到，所以直接画。 */
final class Glyph extends Drawable {
    private final Path shape;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);

    private Glyph(Path shape, int color) {
        this.shape = shape;
        paint.setColor(color);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(2f);
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setStrokeJoin(Paint.Join.ROUND);
    }

    static Glyph scan(int color) {
        Path p = new Path();
        p.moveTo(3, 8);
        p.lineTo(3, 5.5f);
        p.quadTo(3, 3, 5.5f, 3);
        p.lineTo(8, 3);
        p.moveTo(16, 3);
        p.lineTo(18.5f, 3);
        p.quadTo(21, 3, 21, 5.5f);
        p.lineTo(21, 8);
        p.moveTo(21, 16);
        p.lineTo(21, 18.5f);
        p.quadTo(21, 21, 18.5f, 21);
        p.lineTo(16, 21);
        p.moveTo(8, 21);
        p.lineTo(5.5f, 21);
        p.quadTo(3, 21, 3, 18.5f);
        p.lineTo(3, 16);
        p.moveTo(7, 12);
        p.lineTo(17, 12);
        return new Glyph(p, color);
    }

    static Glyph drop(int color) {
        Path p = new Path();
        p.moveTo(12, 3);
        p.cubicTo(12, 3, 5.5f, 10, 5.5f, 14.5f);
        p.cubicTo(5.5f, 18.1f, 8.4f, 21, 12, 21);
        p.cubicTo(15.6f, 21, 18.5f, 18.1f, 18.5f, 14.5f);
        p.cubicTo(18.5f, 10, 12, 3, 12, 3);
        p.close();
        p.moveTo(9, 15);
        p.quadTo(9.3f, 17.4f, 11.8f, 18);
        return new Glyph(p, color);
    }

    static Glyph wallet(int color) {
        Path p = new Path();
        p.addRoundRect(3, 6, 21, 19, 3, 3, Path.Direction.CW);
        p.moveTo(6, 6);
        p.lineTo(17, 3.5f);
        p.lineTo(17.5f, 6);
        p.moveTo(15.5f, 12.5f);
        p.lineTo(18, 12.5f);
        return new Glyph(p, color);
    }

    static Glyph ticket(int color) {
        Path p = new Path();
        p.addRoundRect(3, 6, 21, 18, 2.5f, 2.5f, Path.Direction.CW);
        p.moveTo(15, 7);
        p.lineTo(15, 9);
        p.moveTo(15, 11);
        p.lineTo(15, 13);
        p.moveTo(15, 15);
        p.lineTo(15, 17);
        return new Glyph(p, color);
    }

    static Glyph pin(int color) {
        Path p = new Path();
        p.moveTo(12, 21);
        p.cubicTo(7, 16.5f, 5.5f, 13.5f, 5.5f, 10);
        p.cubicTo(5.5f, 6, 8.5f, 3.5f, 12, 3.5f);
        p.cubicTo(15.5f, 3.5f, 18.5f, 6, 18.5f, 10);
        p.cubicTo(18.5f, 13.5f, 17, 16.5f, 12, 21);
        p.addCircle(12, 10, 2.3f, Path.Direction.CW);
        return new Glyph(p, color);
    }

    static Glyph receipt(int color) {
        Path p = new Path();
        p.addRoundRect(5, 3, 19, 21, 2.5f, 2.5f, Path.Direction.CW);
        p.moveTo(9, 8);
        p.lineTo(15, 8);
        p.moveTo(9, 12);
        p.lineTo(15, 12);
        p.moveTo(9, 16);
        p.lineTo(12, 16);
        return new Glyph(p, color);
    }

    static Glyph calendar(int color) {
        Path p = new Path();
        p.addRoundRect(4, 5, 20, 20, 3, 3, Path.Direction.CW);
        p.moveTo(8, 3);
        p.lineTo(8, 7);
        p.moveTo(16, 3);
        p.lineTo(16, 7);
        p.moveTo(4, 10);
        p.lineTo(20, 10);
        return new Glyph(p, color);
    }

    static Glyph headset(int color) {
        Path p = new Path();
        p.moveTo(5, 15);
        p.lineTo(5, 11);
        p.cubicTo(5, 1.8f, 19, 1.8f, 19, 11);
        p.lineTo(19, 15);
        p.addRoundRect(3, 12, 7.5f, 17, 2, 2, Path.Direction.CW);
        p.addRoundRect(16.5f, 12, 21, 17, 2, 2, Path.Direction.CW);
        p.moveTo(19, 17);
        p.quadTo(18.5f, 20.5f, 13, 20.5f);
        return new Glyph(p, color);
    }

    static Glyph gear(int color) {
        Path p = new Path();
        p.addCircle(12, 12, 3, Path.Direction.CW);
        p.addCircle(12, 12, 7, Path.Direction.CW);
        for (int i = 0; i < 8; i++) {
            double a = Math.PI * i / 4;
            p.moveTo(12 + (float) Math.cos(a) * 7, 12 + (float) Math.sin(a) * 7);
            p.lineTo(12 + (float) Math.cos(a) * 9.3f, 12 + (float) Math.sin(a) * 9.3f);
        }
        return new Glyph(p, color);
    }

    static Glyph message(int color) {
        Path p = new Path();
        p.addRoundRect(3, 4, 21, 17, 4, 4, Path.Direction.CW);
        p.moveTo(8, 17);
        p.lineTo(8, 20.5f);
        p.lineTo(12.5f, 17);
        return new Glyph(p, color);
    }

    static Glyph code(int color) {
        Path p = new Path();
        p.addRoundRect(4, 4, 10, 10, 1.5f, 1.5f, Path.Direction.CW);
        p.addRoundRect(14, 4, 20, 10, 1.5f, 1.5f, Path.Direction.CW);
        p.addRoundRect(4, 14, 10, 20, 1.5f, 1.5f, Path.Direction.CW);
        p.moveTo(14, 14);
        p.lineTo(14, 20);
        p.moveTo(17.5f, 14);
        p.lineTo(20, 14);
        p.moveTo(20, 17.5f);
        p.lineTo(20, 20);
        p.lineTo(17.5f, 20);
        return new Glyph(p, color);
    }

    static Glyph chevron(int color) {
        Path p = new Path();
        p.moveTo(9, 6);
        p.lineTo(15, 12);
        p.lineTo(9, 18);
        return new Glyph(p, color);
    }

    @Override
    public void draw(Canvas canvas) {
        int saved = canvas.save();
        canvas.translate(getBounds().left, getBounds().top);
        canvas.scale(getBounds().width() / 24f, getBounds().height() / 24f);
        canvas.drawPath(shape, paint);
        canvas.restoreToCount(saved);
    }

    @Override
    public void setAlpha(int alpha) {
        paint.setAlpha(alpha);
    }

    @Override
    public void setColorFilter(ColorFilter filter) {
        paint.setColorFilter(filter);
    }

    @Override
    @SuppressWarnings("deprecation")
    public int getOpacity() {
        return PixelFormat.TRANSLUCENT;
    }
}
