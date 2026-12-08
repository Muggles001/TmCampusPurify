package local.tmcampus.purify;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Build;
import android.os.SystemClock;

import java.util.ArrayDeque;
import java.util.Deque;

/**
 * 首页加载过程的简要记录，供用户在插件设置里复制给开发者。只记模块类型、入口名称和控件状态，
 * 不记账号信息和链接。存在设置里，重启应用后仍可复制上一次的记录。只在调试模式下记录，
 * 关掉后清除留下的记录。
 */
final class Diagnostics {
    private static final String KEY = "diagnostics";
    private static final int LIMIT = 60;
    private static final Deque<String> LINES = new ArrayDeque<>();
    private static final long START = SystemClock.elapsedRealtime();
    private static SharedPreferences prefs;
    private static String previous = "";

    private static volatile boolean enabled;

    static synchronized void init(Context context, boolean on) {
        SharedPreferences store = context.getSharedPreferences(Option.PREFS, Context.MODE_PRIVATE);
        if (!on) {
            if (store.contains(KEY)) {
                store.edit().remove(KEY).apply();
            }
            return;
        }
        enabled = true;
        prefs = store;
        previous = prefs.getString(KEY, "");
    }

    /** 调用方拼记录文字前先问一下，关着时连字符串都不用拼。 */
    static boolean on() {
        return enabled;
    }

    static synchronized void note(String line) {
        if (!enabled) {
            return;
        }
        long seconds = (SystemClock.elapsedRealtime() - START) / 100;
        LINES.addLast(String.format(java.util.Locale.ROOT, "%5.1fs %s", seconds / 10f, line));
        while (LINES.size() > LIMIT) {
            LINES.removeFirst();
        }
        if (prefs != null) {
            prefs.edit().putString(KEY, String.join("\n", LINES)).apply();
        }
    }

    static synchronized String report(String version, Context context) {
        String app;
        try {
            app = context.getPackageManager().getPackageInfo(context.getPackageName(), 0).versionName;
        } catch (Exception e) {
            app = "?";
        }
        StringBuilder text = new StringBuilder()
                .append("插件 ").append(version).append(" / 天猫校园 ").append(app)
                .append(" / Android ").append(Build.VERSION.RELEASE).append('\n')
                .append("== 本次启动 ==\n").append(String.join("\n", LINES));
        if (!previous.isEmpty()) {
            text.append("\n== 上次启动 ==\n").append(previous);
        }
        return text.toString();
    }
}
