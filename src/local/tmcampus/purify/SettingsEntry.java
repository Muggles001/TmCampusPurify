package local.tmcampus.purify;

import android.app.Activity;
import android.app.Dialog;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.os.Process;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.style.ForegroundColorSpan;
import android.text.style.RelativeSizeSpan;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;

/**
 * 在天猫校园“设置”页顶部加一行“插件设置”。模块不能给目标应用新增页面，
 * 所以开关面板用全屏对话框呈现，值存在天猫校园自己的 SharedPreferences 里。
 */
final class SettingsEntry {
    private static final String TAG = "tm-campus-purify-entry";
    /** 模块资源在目标进程里读不到，版本号写在这里，和 AndroidManifest 一致。 */
    private static final String VERSION = "5.5";
    private static final int TEXT = 0xFF191919;
    private static final int SECONDARY = 0xFF7A7A7A;

    static void add(Activity activity) {
        View userInfo = activity.findViewById(id(activity, "cl_user_info", "id"));
        if (userInfo == null || !(userInfo.getParent() instanceof View)) {
            return;
        }
        View content = (View) userInfo.getParent();
        if (!(content.getParent() instanceof ViewGroup)) {
            return;
        }
        ViewGroup scroll = (ViewGroup) content.getParent();
        if (scroll.findViewWithTag(TAG) != null) {
            return;
        }
        // 原内容是带约束的布局，往里插行要改一串约束；在外面套一列更稳
        LinearLayout column = new LinearLayout(activity);
        column.setOrientation(LinearLayout.VERTICAL);
        scroll.removeView(content);
        LinearLayout.LayoutParams rowParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        int gap = dimen(activity, "dp_12", 12);
        rowParams.setMargins(gap, gap, gap, 0);
        column.addView(entryRow(activity), rowParams);
        column.addView(content, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        scroll.addView(column, new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
    }

    private static View entryRow(Activity activity) {
        LinearLayout row = new LinearLayout(activity);
        row.setTag(TAG);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setMinimumHeight(dimen(activity, "dp_54", 54));
        int inset = dimen(activity, "dp_12", 12);
        row.setPadding(inset, 0, inset, 0);
        int background = id(activity, "bg_white_8", "drawable");
        if (background != 0) {
            row.setBackgroundResource(background);
        } else {
            row.setBackgroundColor(Color.WHITE);
        }
        TextView title = text(activity, "插件设置", 14, TEXT);
        title.setTextSize(TypedValue.COMPLEX_UNIT_PX, dimen(activity, "sp_14", 14));
        row.addView(title, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        int arrow = id(activity, "ic_right_grayarrow", "drawable");
        if (arrow != 0) {
            ImageView image = new ImageView(activity);
            image.setImageResource(arrow);
            row.addView(image, new LinearLayout.LayoutParams(inset, inset));
        }
        row.setOnClickListener(v -> show(activity));
        return row;
    }

    private static void show(Activity activity) {
        Dialog dialog = new Dialog(activity, android.R.style.Theme_DeviceDefault_Light_NoActionBar);
        Context context = dialog.getContext();
        SharedPreferences prefs = activity.getSharedPreferences(Option.PREFS, Context.MODE_PRIVATE);

        LinearLayout root = new LinearLayout(context);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackground(new Ui.Backdrop());
        root.addView(titleBar(context, dialog));

        LinearLayout list = new LinearLayout(context);
        list.setOrientation(LinearLayout.VERTICAL);
        list.setPadding(0, 0, 0, Ui.dp(context, 16));
        addToggles(context, list, prefs);
        ScrollView scroll = new ScrollView(context);
        scroll.addView(list);
        root.addView(scroll, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));

        TextView restart = Ui.text(context, "重启天猫校园使设置生效", 17, Color.WHITE);
        restart.setTypeface(Typeface.DEFAULT_BOLD);
        restart.setGravity(Gravity.CENTER);
        restart.setMinHeight(Ui.dp(context, 50));
        restart.setBackground(Ui.pressable(Ui.round(0xC7007AFF, Ui.dp(context, 16))));
        restart.setStateListAnimator(Ui.pressScale());
        restart.setOnClickListener(v -> restart(activity, prefs));
        root.addView(restart, Ui.cardParams(context));

        // 调试模式下才有记录可复制
        if (!prefs.getBoolean(Option.DEBUG.name(), Option.DEBUG.defaultOn)) {
            finish(dialog, root);
            return;
        }
        TextView diagnose = Ui.text(context, "复制诊断信息", 15, Ui.BLUE);
        diagnose.setGravity(Gravity.CENTER);
        diagnose.setMinHeight(Ui.dp(context, 44));
        diagnose.setOnClickListener(v -> {
            android.content.ClipboardManager clipboard = (android.content.ClipboardManager)
                    context.getSystemService(Context.CLIPBOARD_SERVICE);
            clipboard.setPrimaryClip(android.content.ClipData.newPlainText("诊断信息",
                    Diagnostics.report(VERSION, context)));
            android.widget.Toast.makeText(context, "已复制", android.widget.Toast.LENGTH_SHORT).show();
        });
        root.addView(diagnose, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));
        finish(dialog, root);
    }

    private static void finish(Dialog dialog, View root) {
        dialog.setContentView(root);
        Window window = dialog.getWindow();
        window.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
        window.setBackgroundDrawable(new ColorDrawable(Ui.PAGE));
        window.setStatusBarColor(Ui.PAGE);
        window.getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR);
        dialog.show();
    }

    private static View titleBar(Context context, Dialog dialog) {
        LinearLayout bar = new LinearLayout(context);
        bar.setOrientation(LinearLayout.VERTICAL);
        TextView back = Ui.text(context, "‹ 设置", 17, Ui.BLUE);
        back.setGravity(Gravity.CENTER_VERTICAL);
        back.setPadding(Ui.dp(context, 16), 0, Ui.dp(context, 16), 0);
        back.setContentDescription("返回");
        back.setOnClickListener(v -> dialog.dismiss());
        bar.addView(back, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, Ui.dp(context, 44)));
        TextView title = Ui.title(context, "插件设置", 30);
        title.setPadding(Ui.dp(context, 20), 0, 0, Ui.dp(context, 4));
        bar.addView(title);
        TextView version = Ui.text(context, "版本 " + VERSION, 13, Ui.SECONDARY);
        version.setPadding(Ui.dp(context, 20), 0, 0, Ui.dp(context, 4));
        bar.addView(version);
        return bar;
    }

    private static void addToggles(Context context, LinearLayout list, SharedPreferences prefs) {
        // “只保留扫一扫、校园饮水”开启时，首页细项不起作用
        List<View> homeDetails = new ArrayList<>();
        String section = null;
        LinearLayout card = null;
        for (Option option : Option.values()) {
            if (!option.section.equals(section)) {
                section = option.section;
                TextView header = Ui.text(context, section, 13, Ui.SECONDARY);
                header.setAccessibilityHeading(true);
                header.setPadding(Ui.dp(context, 32), Ui.dp(context, 8), 0, Ui.dp(context, 6));
                list.addView(header);
                card = Ui.card(context);
                list.addView(card, Ui.cardParams(context));
            } else {
                View line = new View(context);
                line.setBackgroundColor(0x1F3C3C43);
                LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, 1);
                params.setMarginStart(Ui.dp(context, 16));
                card.addView(line, params);
            }
            Switch toggle = new Switch(context);
            toggle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
            toggle.setMinHeight(Ui.dp(context, 50));
            toggle.setPadding(Ui.dp(context, 16), Ui.dp(context, 4), Ui.dp(context, 12), Ui.dp(context, 4));
            toggle.setText(label(option));
            toggle.setThumbTintList(checkedTint(Ui.BLUE, 0xFFFFFFFF));
            toggle.setTrackTintList(checkedTint(0x73007AFF, 0x33787880));
            toggle.setChecked(prefs.getBoolean(option.name(), option.defaultOn));
            toggle.setOnCheckedChangeListener((button, checked) -> {
                prefs.edit().putBoolean(option.name(), checked).apply();
                if (option == Option.HOME_MINIMAL) {
                    setEnabled(homeDetails, !checked);
                }
            });
            if (option != Option.HOME_MINIMAL && option.section.equals(Option.HOME_MINIMAL.section)) {
                homeDetails.add(toggle);
            }
            card.addView(toggle);
        }
        setEnabled(homeDetails, !prefs.getBoolean(Option.HOME_MINIMAL.name(), Option.HOME_MINIMAL.defaultOn));
    }

    private static ColorStateList checkedTint(int checked, int unchecked) {
        int[][] states = {{-android.R.attr.state_enabled}, {android.R.attr.state_checked}, {}};
        // 不可用的开关统一用灰色
        return new ColorStateList(states, new int[]{0x33787880, checked, unchecked});
    }

    private static void setEnabled(List<View> views, boolean enabled) {
        for (View view : views) {
            view.setEnabled(enabled);
        }
    }

    private static void restart(Activity activity, SharedPreferences prefs) {
        // 进程马上要结束，异步写入可能来不及落盘
        prefs.edit().commit();
        Intent launch = activity.getPackageManager().getLaunchIntentForPackage(activity.getPackageName());
        activity.startActivity(Intent.makeRestartActivityTask(launch.getComponent()));
        Process.killProcess(Process.myPid());
    }

    private static CharSequence label(Option option) {
        if (option.summary == null) {
            return option.title;
        }
        SpannableString text = new SpannableString(option.title + "\n" + option.summary);
        int start = option.title.length() + 1;
        text.setSpan(new RelativeSizeSpan(0.8f), start, text.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        text.setSpan(new ForegroundColorSpan(SECONDARY), start, text.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        return text;
    }

    private static TextView text(Context context, String content, int sp, int color) {
        TextView view = new TextView(context);
        view.setText(content);
        view.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        view.setTextColor(color);
        return view;
    }

    private static int id(Context context, String name, String type) {
        return context.getResources().getIdentifier(name, type, context.getPackageName());
    }

    /** 原应用的尺寸按屏幕宽度做了适配，取同名资源才能和相邻行对齐。 */
    private static int dimen(Context context, String name, int fallbackDp) {
        int id = id(context, name, "dimen");
        return id != 0 ? context.getResources().getDimensionPixelSize(id) : dp(context, fallbackDp);
    }

    private static int dp(Context context, int value) {
        return Math.round(value * context.getResources().getDisplayMetrics().density);
    }
}
