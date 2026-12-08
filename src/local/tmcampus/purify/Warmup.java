package local.tmcampus.purify;

import android.app.Activity;
import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.view.View;

import de.robv.android.xposed.XposedBridge;

/**
 * 打开应用后在后台把常用网页的代码文件取进缓存，进饮水页、解锁页时不用现下载。
 * 网页缓存跟内核走，手机上应用用的是自带的 UC 内核，所以按应用自己的方式建一个不显示的网页控件。
 */
final class Warmup {
    /** 距上一次的等待时间。内核可能要几秒才准备好，没好就再等。 */
    private static final long[] WAIT_MILLIS = {2500, 3000, 6000, 10000};
    private static final long LIFETIME_MILLIS = 30000;
    /** 和饮水页同一个站点，缓存才算在一起。 */
    private static final String BASE = "https://share.confong.cn/app/tmall-xiaoyuan/tmxy-m-share/warmup";

    /**
     * 只取页面和文件清单的文本，再逐个预取，不执行页面脚本。版本号从页面里读，网站更新后照样有效；
     * 已经缓存的文件不会重复下载。
     */
    static final String PAGE = """
            <!doctype html><meta charset="utf-8"><head></head><body><script>
            fetch('/app/tmall-xiaoyuan/tmxy-m-share/laundry/deviceList', { credentials: 'include' })
              .then(function (r) { return r.text(); })
              .then(function (html) {
                var base = html.match(/https:\\/\\/g\\.alicdn\\.com\\/tmall-xiaoyuan\\/tmxy-m-share\\/[\\d.]+\\//);
                if (!base) throw new Error('no version');
                return fetch(base[0] + 'assets-manifest.json').then(function (r) { return r.json(); });
              })
              .then(function (manifest) {
                var files = (manifest.entries.main || []).slice();
                ['laundry-devicelist-index', 'laundry-waterdetail-index', 'mine-order-index',
                    'mine-order-laundry-detail-index', 'wallet-home-index', 'wallet-home-main']
                  .forEach(function (route) { files = files.concat(manifest.pages[route] || []); });
                var seen = {};
                files.forEach(function (file) {
                  if (seen[file]) return;
                  seen[file] = true;
                  var link = document.createElement('link');
                  link.rel = 'prefetch';
                  // 页面按匿名跨域方式加载脚本，预取方式一致缓存才用得上
                  if (/\\.js$/.test(file)) link.crossOrigin = 'anonymous';
                  link.href = manifest.publicPath + file;
                  document.head.appendChild(link);
                });
                console.log('tm-warm: ' + Object.keys(seen).length + ' files');
              })
              .catch(function (e) { console.log('tm-warm: ' + e); });
            </script></body>
            """;

    private static boolean scheduled;

    /** 每次启动只做一次，等首页画好、主线程空下来再动手。 */
    static void schedule(Activity activity, ClassLoader loader) {
        if (scheduled) {
            return;
        }
        scheduled = true;
        attempt(activity, loader, new Handler(Looper.getMainLooper()), 0);
    }

    private static void attempt(Activity activity, ClassLoader loader, Handler main, int index) {
        main.postDelayed(() -> Looper.myQueue().addIdleHandler(() -> {
            if (activity.isDestroyed()) {
                return false;
            }
            boolean last = index == WAIT_MILLIS.length - 1;
            // 内核没就绪时建出来的是系统控件，缓存对不上；最后一次不再等，兼顾本来就用系统内核的手机
            if ((!last && !engineReady(loader)) || !run(activity, loader, main)) {
                if (!last) {
                    attempt(activity, loader, main, index + 1);
                }
            }
            return false;
        }), WAIT_MILLIS[index]);
    }

    private static boolean engineReady(ClassLoader loader) {
        try {
            return (Boolean) Class.forName("android.taobao.windvane.extra.uc.WVUCWebView", true, loader)
                    .getMethod("getUCSDKSupport").invoke(null);
        } catch (Throwable t) {
            XposedBridge.log("TmCampusPurify: warmup engine: " + t);
            return false;
        }
    }

    private static boolean run(Activity activity, ClassLoader loader, Handler main) {
        try {
            Class<?> factory = Class.forName("com.tmall.campus.webview.WebViewFactory", true, loader);
            Object holder = factory.getMethod("genWebView", Context.class)
                    .invoke(factory.getField("INSTANCE").get(null), activity);
            Object web = holder.getClass().getMethod("getCoreView").invoke(holder);
            Object settings = web.getClass().getMethod("getSettings").invoke(web);
            settings.getClass().getMethod("setJavaScriptEnabled", boolean.class).invoke(settings, true);
            web.getClass().getMethod("loadDataWithBaseURL", String.class, String.class, String.class, String.class,
                    String.class).invoke(web, BASE, PAGE, "text/html", "utf-8", null);
            // 下载完就释放，不让这个控件一直占内存
            main.postDelayed(() -> {
                try {
                    ((View) web).setVisibility(View.GONE);
                    holder.getClass().getMethod("destroy").invoke(holder);
                } catch (Throwable t) {
                    XposedBridge.log("TmCampusPurify: warmup release: " + t);
                }
            }, LIFETIME_MILLIS);
            XposedBridge.log("TmCampusPurify: warmup started");
            return true;
        } catch (Throwable t) {
            XposedBridge.log("TmCampusPurify: warmup: " + t);
            return false;
        }
    }
}
