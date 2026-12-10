package local.tmcampus.purify;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.RadialGradient;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.os.SystemClock;
import android.view.ContextThemeWrapper;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewParent;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.PopupMenu;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;

/** 首页上固定的饮水机。长按行首的凸点拖动排序，长按整行取消固定。 */
final class DeviceList extends LinearLayout {
    interface Actions {
        void status(Devices.Device device, Consumer<DeviceApi.Info> done);

        void unlock(Devices.Device device, Consumer<DeviceApi.Outcome> done);

        void unlockOnPage(Devices.Device device);

        void view(Devices.Device device);
    }

    private static final int SURFACE = Ui.CARD;
    private static final int LIFTED = 0xF2FFFFFF;
    private static final long REFRESH_MILLIS = 8000;
    /** 解锁请求还没回来的设备。不跟着列表走，重建后也不会重复发起。 */
    private static final Set<String> UNLOCKING = new HashSet<>();

    private final Actions actions;
    /** 取消固定后让首页跟着调整。 */
    private final Runnable changed;
    private final List<Devices.Device> devices = new ArrayList<>();
    private final Map<String, Row> rows = new HashMap<>();
    private final Map<String, Long> asked = new HashMap<>();
    private boolean dragging;

    /** 一行里会随状态变化的部分。 */
    private static final class Row {
        TextView badge;
        TextView title;
        TextView detail;
        TextView button;
        View view;
    }

    DeviceList(Context context, Actions actions, Runnable changed) {
        super(context);
        this.actions = actions;
        this.changed = changed;
        setOrientation(VERTICAL);
        setClipChildren(false);
    }

    boolean isDragging() {
        return dragging;
    }

    /** 松手的动画没放完就被移出页面时，结束回调不会再来，这里把状态复位。 */
    @Override
    protected void onDetachedFromWindow() {
        super.onDetachedFromWindow();
        dragging = false;
    }

    /** 列表里是不是正好这些设备、这个顺序。 */
    boolean shows(List<Devices.Device> other) {
        if (other.size() != devices.size()) {
            return false;
        }
        for (int i = 0; i < other.size(); i++) {
            if (!other.get(i).code.equals(devices.get(i).code) || !other.get(i).query.equals(devices.get(i).query)) {
                return false;
            }
        }
        return true;
    }

    void show(List<Devices.Device> next) {
        devices.clear();
        devices.addAll(next);
        removeAllViews();
        rows.clear();
        for (Devices.Device device : devices) {
            LayoutParams params = new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT);
            params.topMargin = dp(8);
            addView(row(device), params);
        }
    }

    /** 查各台设备现在是否空闲；刚查过的跳过。 */
    void refresh() {
        long now = SystemClock.elapsedRealtime();
        for (Devices.Device device : devices) {
            Long before = asked.get(device.code);
            if (before == null || now - before >= REFRESH_MILLIS) {
                refresh(device);
            }
        }
    }

    private void refresh(Devices.Device device) {
        asked.put(device.code, SystemClock.elapsedRealtime());
        actions.status(device, info -> apply(device.code, info));
    }

    private void apply(String code, DeviceApi.Info info) {
        for (int i = 0; i < devices.size(); i++) {
            Devices.Device device = devices.get(i);
            if (device.code.equals(code)) {
                devices.set(i, Devices.describe(getContext(), device, info.address, info.type));
                Row row = rows.get(code);
                if (row != null) {
                    fill(row, devices.get(i), info);
                }
                return;
            }
        }
    }

    private void fill(Row row, Devices.Device device, DeviceApi.Info info) {
        // 和设备列表一样：上面是热水、直饮，下面是位置；还没查到名称时用位置和编号
        boolean named = !device.type.isEmpty();
        String title = named ? device.type : device.name;
        String detail = named ? device.name : device.code;
        row.title.setText(title);
        row.detail.setText(detail);

        String label = info == null ? "" : info.label();
        row.badge.setText(label);
        row.badge.setVisibility(label.isEmpty() ? GONE : VISIBLE);
        int color = info == null ? 0 : info.idle() || info.mine ? 0xFF0A7D4F
                : info.status.equals("RUNNING") || info.status.equals("PRESETING") ? 0xFFA45A00
                : info.status.equals("MALFUNCTIONING") ? 0xFFC4261D : Ui.SECONDARY;
        row.badge.setTextColor(color);
        row.badge.setBackground(Ui.round((color & 0x00FFFFFF) | 0x1F000000, dp(10)));

        // 状态可能过时，不空闲时按钮变灰但仍可点，点下去会先重新查
        boolean ready = info == null || info.idle();
        boolean busy = UNLOCKING.contains(device.code);
        row.button.setText(busy ? "解锁中" : "解锁");
        row.button.setEnabled(!busy);
        row.button.setTextColor(ready || busy ? 0xFFFFFFFF : Ui.SECONDARY);
        row.button.setBackground(Ui.pressable(Ui.round(busy ? 0x80007AFF : ready ? 0xDB007AFF : 0x29787880, dp(20))));
        row.button.setContentDescription((busy ? "正在解锁 " : "解锁 ") + title + " " + detail);
        row.view.setContentDescription(title + " " + detail + " " + label);
    }

    private View row(Devices.Device device) {
        Context context = getContext();
        Row holder = new Row();
        LinearLayout row = new LinearLayout(context);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setMinimumHeight(dp(72));
        row.setPadding(0, 0, dp(12), 0);
        row.setBackground(Ui.pressable(surface(SURFACE)));
        // 半透明卡片的投影会从内部透出来
        row.setOutlineProvider(null);
        holder.view = row;

        ImageView handle = new ImageView(context);
        handle.setImageDrawable(new Dots(context.getResources().getDisplayMetrics().density));
        handle.setScaleType(ImageView.ScaleType.CENTER);
        handle.setContentDescription("长按拖动调整顺序，" + device.name);
        handle.setOnTouchListener(new Drag(row));
        // 占满整个行首，按偏一点也是拖动而不是长按整行
        row.addView(handle, new LayoutParams(dp(48), LayoutParams.MATCH_PARENT));

        LinearLayout texts = new LinearLayout(context);
        texts.setOrientation(VERTICAL);
        texts.setPadding(0, dp(10), dp(8), dp(10));
        LinearLayout heading = new LinearLayout(context);
        heading.setGravity(Gravity.CENTER_VERTICAL);
        holder.badge = Ui.text(context, "", 12, Ui.SECONDARY);
        holder.badge.setPadding(dp(8), dp(2), dp(8), dp(2));
        LayoutParams badge = new LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT);
        badge.setMarginEnd(dp(8));
        heading.addView(holder.badge, badge);
        holder.title = Ui.text(context, "", 17, Ui.TEXT);
        holder.title.getPaint().setFakeBoldText(true);
        heading.addView(holder.title);
        texts.addView(heading);
        holder.detail = Ui.text(context, "", 13, Ui.SECONDARY);
        holder.detail.setPadding(0, dp(3), 0, 0);
        texts.addView(holder.detail);
        row.addView(texts, new LayoutParams(0, LayoutParams.WRAP_CONTENT, 1));

        holder.button = Ui.text(context, "解锁", 15, 0xFFFFFFFF);
        holder.button.getPaint().setFakeBoldText(true);
        holder.button.setGravity(Gravity.CENTER);
        holder.button.setMinWidth(dp(76));
        holder.button.setMinHeight(dp(40));
        holder.button.setClipToOutline(true);
        holder.button.setStateListAnimator(Ui.pressScale());
        holder.button.setOnClickListener(v -> unlock(current(device)));
        row.addView(holder.button, new LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT));

        row.setScreenReaderFocusable(true);
        row.setOnClickListener(v -> actions.view(current(device)));
        row.setOnLongClickListener(v -> {
            offerRemove(v, device);
            return true;
        });
        rows.put(device.code, holder);
        fill(holder, device, DeviceApi.last(device));
        return row;
    }

    private Devices.Device current(Devices.Device device) {
        for (Devices.Device other : devices) {
            if (other.code.equals(device.code)) {
                return other;
            }
        }
        return device;
    }

    private void unlock(Devices.Device device) {
        if (!UNLOCKING.add(device.code)) {
            return;
        }
        redraw(device);
        actions.unlock(device, outcome -> {
            UNLOCKING.remove(device.code);
            redraw(device);
            if (outcome.message != null) {
                Toast.makeText(getContext(), outcome.message, Toast.LENGTH_SHORT).show();
            }
            // 结果回来时用户已经离开首页，就不再替他跳页面
            if (isShown() && hasWindowFocus()) {
                if (outcome.next == DeviceApi.Next.OPEN_PAGE) {
                    actions.view(current(device));
                } else if (outcome.next == DeviceApi.Next.UNLOCK_ON_PAGE) {
                    actions.unlockOnPage(current(device));
                }
            }
            // 服务端更新状态要一点时间
            postDelayed(() -> refresh(current(device)), 1500);
        });
    }

    private void redraw(Devices.Device device) {
        Row row = rows.get(device.code);
        if (row != null) {
            fill(row, current(device), DeviceApi.last(device));
        }
    }

    private void offerRemove(View row, Devices.Device device) {
        PopupMenu menu = new PopupMenu(
                new ContextThemeWrapper(getContext(), android.R.style.Theme_DeviceDefault_Light), row, Gravity.END);
        menu.getMenu().add("从首页移除");
        menu.setOnMenuItemClickListener(item -> {
            Devices.remove(getContext(), device.code);
            changed.run();
            return true;
        });
        menu.show();
    }

    private GradientDrawable surface(int color) {
        GradientDrawable surface = Ui.round(color, dp(18));
        surface.setStroke(1, 0xE6FFFFFF);
        return surface;
    }

    private int dp(int value) {
        return Ui.dp(getContext(), value);
    }

    private View scroller() {
        for (ViewParent parent = getParent(); parent instanceof View; parent = parent.getParent()) {
            if (HomePanel.isList((View) parent)) {
                return (View) parent;
            }
        }
        return null;
    }

    /** 按住凸点到长按时间后进入拖动；在那之前手指滑开就当作滚动页面。 */
    private final class Drag implements OnTouchListener, Runnable {
        private final View row;
        private final int[] location = new int[2];
        private float downY;
        private float fingerY;
        private float grip;
        private int from;
        private int to;
        private boolean lifted;

        Drag(View row) {
            this.row = row;
        }

        @Override
        public boolean onTouch(View handle, MotionEvent event) {
            fingerY = event.getRawY();
            switch (event.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    if (dragging) {
                        return false;
                    }
                    downY = fingerY;
                    row.postDelayed(this, ViewConfiguration.getLongPressTimeout());
                    return true;
                case MotionEvent.ACTION_MOVE:
                    if (lifted) {
                        follow();
                    } else if (Math.abs(fingerY - downY) > ViewConfiguration.get(getContext()).getScaledTouchSlop()) {
                        row.removeCallbacks(this);
                    }
                    return true;
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL:
                    row.removeCallbacks(this);
                    if (lifted) {
                        drop();
                    }
                    return true;
                default:
                    return true;
            }
        }

        /** 第一次是长按到时间，之后每帧检查要不要带着页面滚动。 */
        @Override
        public void run() {
            if (!lifted) {
                lift();
            } else {
                autoScroll();
            }
            if (lifted) {
                row.postOnAnimation(this);
            }
        }

        private void lift() {
            from = indexOfChild(row);
            if (from < 0 || dragging) {
                return;
            }
            lifted = true;
            dragging = true;
            to = from;
            getParent().requestDisallowInterceptTouchEvent(true);
            getLocationOnScreen(location);
            grip = fingerY - location[1] - row.getTop();
            row.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
            row.setBackground(surface(LIFTED));
            row.setTranslationZ(dp(1));
            row.animate().scaleX(1.03f).scaleY(1.03f).setDuration(120);
        }

        private void follow() {
            getLocationOnScreen(location);
            float top = fingerY - location[1] - grip;
            top = Math.max(getChildAt(0).getTop(), Math.min(top, getChildAt(getChildCount() - 1).getTop()));
            row.setTranslationY(top - row.getTop());

            int nearest = from;
            for (int i = 0; i < getChildCount(); i++) {
                if (Math.abs(getChildAt(i).getTop() - top) < Math.abs(getChildAt(nearest).getTop() - top)) {
                    nearest = i;
                }
            }
            if (nearest == to) {
                return;
            }
            to = nearest;
            row.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
            // 让出空位：原位置和目标位置之间的行挪一格
            float step = row.getHeight() + dp(8);
            for (int i = 0; i < getChildCount(); i++) {
                View other = getChildAt(i);
                if (other != row) {
                    float shift = i > from && i <= to ? -step : i < from && i >= to ? step : 0;
                    other.animate().translationY(shift).setDuration(150);
                }
            }
        }

        private void autoScroll() {
            View list = scroller();
            if (list == null) {
                return;
            }
            list.getLocationOnScreen(location);
            int edge = dp(88);
            int direction = fingerY < location[1] + edge ? -1
                    : fingerY > location[1] + list.getHeight() - edge ? 1 : 0;
            if (direction != 0 && list.canScrollVertically(direction)) {
                list.scrollBy(0, direction * dp(6));
                follow();
            }
        }

        private void drop() {
            lifted = false;
            row.removeCallbacks(this);
            float rest = getChildAt(to).getTop() - row.getTop();
            row.animate().scaleX(1).scaleY(1).translationY(rest).setDuration(160).withEndAction(() -> {
                for (int i = 0; i < getChildCount(); i++) {
                    getChildAt(i).animate().cancel();
                    getChildAt(i).setTranslationY(0);
                }
                row.setTranslationZ(0);
                row.setBackground(Ui.pressable(surface(SURFACE)));
                if (to != from) {
                    devices.add(to, devices.remove(from));
                    removeView(row);
                    addView(row, to, row.getLayoutParams());
                    Devices.save(getContext(), devices);
                }
                dragging = false;
            });
        }
    }

    /** 两列三行的凸点：下方一圈投影，球面左上高光，整体半透明透出底色。 */
    private static final class Dots extends Drawable {
        private final Paint shadow = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint dome = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final float density;

        Dots(float density) {
            this.density = density;
            shadow.setColor(0x333C4660);
        }

        @Override
        public void draw(Canvas canvas) {
            float radius = 2.8f * density;
            for (int column = 0; column < 2; column++) {
                for (int line = 0; line < 3; line++) {
                    float x = getBounds().left + (3.5f + column * 8.5f) * density;
                    float y = getBounds().top + (3.5f + line * 8.5f) * density;
                    canvas.drawCircle(x + 0.7f * density, y + 1.1f * density, radius, shadow);
                    dome.setShader(new RadialGradient(x - radius * 0.35f, y - radius * 0.4f, radius * 1.5f,
                            new int[]{0xF2FFFFFF, 0xB3EEF1F8, 0x80B9C2D4}, new float[]{0, 0.5f, 1},
                            Shader.TileMode.CLAMP));
                    canvas.drawCircle(x, y, radius, dome);
                }
            }
        }

        @Override
        public int getIntrinsicWidth() {
            return Math.round(15.5f * density);
        }

        @Override
        public int getIntrinsicHeight() {
            return Math.round(24 * density);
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
}
