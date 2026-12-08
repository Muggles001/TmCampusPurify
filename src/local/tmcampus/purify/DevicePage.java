package local.tmcampus.purify;

import android.app.Activity;
import android.os.SystemClock;
import android.view.View;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.Collections;
import java.util.Set;
import java.util.WeakHashMap;

import de.robv.android.xposed.XposedBridge;

/**
 * 解锁页上的两件事：右上角“固定到首页”按钮；首页原地解锁没办成时打开页面，替用户按下页面自己的
 * 解锁按钮，下单参数、余额和设备状态的检查、失败提示都由页面完成。
 */
final class DevicePage {
    private static final long UNLOCK_WINDOW_MILLIS = 15000;
    private static final long UNLOCK_STEP_MILLIS = 100;
    private static final long IDLE_STEP_MILLIS = 400;
    /** 不在设备页时只是等用户进去，慢一点问。 */
    private static final long AWAY_STEP_MILLIS = 1000;

    static final String SCRIPT = """
            (function () {
              if (!document.documentElement || document.__tmDevice
                  || !/(^|\\.)confong\\.cn$/.test(location.hostname)) return;
              document.__tmDevice = true;

              // 记下还没返回的接口请求。应用里走 WindVane 桥，浏览器环境走 XHR
              var pending = 0, last = 0;
              var track = function () {
                pending++;
                last = Date.now();
                var open = true;
                return function () {
                  if (open) { open = false; pending--; last = Date.now(); }
                };
              };
              var xhr = XMLHttpRequest.prototype, open = xhr.open, send = xhr.send;
              xhr.open = function (method, url) {
                this.__tmApi = /mtop\\./.test(url);
                return open.apply(this, arguments);
              };
              xhr.send = function () {
                if (this.__tmApi) this.addEventListener('loadend', track());
                return send.apply(this, arguments);
              };
              var wrap = function (bridge) {
                if (!bridge || !bridge.call || bridge.call.__tm) return;
                var call = bridge.call;
                var wrapped = function (name, method, params, ok, fail) {
                  if (name !== 'MtopWVPlugin') return call.apply(this, arguments);
                  var done = track(), args = Array.prototype.slice.call(arguments);
                  args[3] = function () { done(); if (ok) return ok.apply(this, arguments); };
                  args[4] = function () { done(); if (fail) return fail.apply(this, arguments); };
                  return call.apply(this, args);
                };
                wrapped.__tm = true;
                bridge.call = wrapped;
              };
              // 桥对象由页面脚本稍后创建
              var hooking = setInterval(function () {
                wrap(window.WindVane);
                wrap(window.lib && window.lib.windvane);
                if (window.WindVane && window.WindVane.call && window.WindVane.call.__tm) clearInterval(hooking);
              }, 30);
              setTimeout(function () { clearInterval(hooking); }, 6000);

              var content = function (name) {
                var node = document.querySelector('[class*="waterContainer--"] [class*="' + name + '--"]');
                return node ? node.textContent.trim() : '';
              };
              // 设备信息返回后页面上才有编号
              var device = function () {
                if (!/\\/laundry\\/waterDetail/.test(location.pathname)) return null;
                var params = new URLSearchParams(location.search);
                var key = params.get('id') ? 'id' : params.get('result') ? 'result' : null;
                var code = content('deviceNo').replace(/^-/, '').trim();
                if (!key || !code) return null;
                return { code: code, name: content('address') || code,
                    query: key + '=' + encodeURIComponent(params.get(key)) };
              };

              var pinned = [], wanted = null, button = null;
              var showButton = function (current) {
                if (!current) {
                  if (button) button.style.display = 'none';
                  return;
                }
                if (!button) {
                  button = document.createElement('button');
                  button.type = 'button';
                  button.className = 'tm-pin';
                  button.style.cssText = 'position:fixed;right:12px;z-index:900;height:30px;padding:0 12px;border:0;'
                      + 'border-radius:15px;background:rgba(0,122,255,.13);color:#007aff;font-size:13px;'
                      + 'font-weight:600;line-height:30px';
                  button.addEventListener('click', function () {
                    var now = device();
                    if (!now) return;
                    wanted = now;
                    var at = pinned.indexOf(now.code);
                    if (at < 0) pinned.push(now.code); else pinned.splice(at, 1);
                    showButton(now);
                  });
                  document.body.appendChild(button);
                }
                var on = pinned.indexOf(current.code) >= 0;
                var label = on ? '★ 已固定' : '☆ 固定到首页';
                if (button.textContent !== label) button.textContent = label;
                button.setAttribute('aria-pressed', on);
                // 对齐页面自己的标题行
                var bar = document.querySelector('[class*="waterContainer--"] [class*="navigator--"]');
                var bottom = bar ? bar.getBoundingClientRect().bottom : 0;
                button.style.top = (bottom > 44 ? bottom - 37 : 10) + 'px';
                button.style.display = '';
              };

              var touched = false, loaded = 0;
              document.addEventListener('pointerdown', function (e) {
                if (e.target !== button) touched = true;
              }, true);
              // 返回 done 表示这次请求到此为止：按过了、用户自己在操作，或设备已经在用
              var unlock = function (request, current) {
                if (touched || sessionStorage.getItem('tm-unlock') === request.nonce) return 'done';
                if (!current || current.query !== request.query) return 'wait';
                if (document.querySelector('[class*="xzlLockButton--"]')) return 'done';
                if (!loaded) loaded = Date.now();
                var go = document.querySelector('[class*="unlockButton--"]');
                if (!go) return 'wait';
                // 设备信息之后的请求主要是查优惠券：很快回来就带上券，拖得久就不等了
                var waited = Date.now() - loaded;
                var settled = !pending && Date.now() - last >= 120 && waited >= 200;
                if (!settled && waited < 600) return 'wait';
                // 页面出错时会自己刷新，记号保证刷新后不会再按一次
                sessionStorage.setItem('tm-unlock', request.nonce);
                go.click();
                return 'done';
              };

              window.__tmDeviceStep = function (codes, request) {
                var result = { page: /\\/laundry\\/waterDetail/.test(location.pathname) };
                if (wanted) {
                  result.toggle = wanted;
                  wanted = null;
                } else {
                  pinned = codes;
                }
                var current = device();
                showButton(current);
                if (request) result.state = unlock(request, current);
                return result;
              };
            })();
            """;

    private static final Set<View> WATCHED = Collections.newSetFromMap(new WeakHashMap<>());
    private static final Set<View> ON_DEVICE_PAGE = Collections.newSetFromMap(new WeakHashMap<>());

    private static String query;
    private static String nonce;
    private static long deadline;

    /** 打开这台设备的解锁页，页面准备好后自动解锁一次。 */
    static void unlock(Activity activity, ClassLoader loader, Devices.Device device) {
        query = device.query;
        nonce = Long.toString(System.currentTimeMillis());
        deadline = SystemClock.elapsedRealtime() + UNLOCK_WINDOW_MILLIS;
        open(activity, loader, device);
    }

    static void open(Activity activity, ClassLoader loader, Devices.Device device) {
        try {
            Class.forName("com.tmall.campus.route.RouterExtensionsKt", true, loader)
                    .getMethod("navigateToWebView", Activity.class, String.class)
                    .invoke(null, activity, device.url());
        } catch (Throwable t) {
            cancel();
            XposedBridge.log("TmCampusPurify: open device: " + t);
        }
    }

    /** 回到首页后，还没完成的解锁作废，之后手动打开同一台设备不会被自动按下。 */
    static void cancel() {
        nonce = null;
    }

    /** 网页控件显示期间定时和页面里的脚本对一下状态。 */
    static void watch(View web) {
        if (!WATCHED.add(web)) {
            return;
        }
        web.post(new Runnable() {
            @Override
            public void run() {
                if (!web.isAttachedToWindow()) {
                    WATCHED.remove(web);
                    return;
                }
                if (nonce != null && SystemClock.elapsedRealtime() > deadline) {
                    cancel();
                }
                if (web.isShown() && (nonce != null || web.hasWindowFocus()) && onWaterSite(web)) {
                    step(web);
                }
                web.postDelayed(this, nonce != null ? UNLOCK_STEP_MILLIS
                        : ON_DEVICE_PAGE.contains(web) ? IDLE_STEP_MILLIS : AWAY_STEP_MILLIS);
            }
        });
    }

    /** 同一个控件后来打开了别的网站时不用再问；地址读不出或不是网址时照常问。 */
    private static boolean onWaterSite(View web) {
        try {
            String url = Hook.urlOf(web);
            return url == null || !url.startsWith("http") || Hook.isWaterSite(url);
        } catch (Exception e) {
            return true;
        }
    }

    private static void step(View web) {
        JSONArray codes = new JSONArray();
        for (Devices.Device device : Devices.load(web.getContext())) {
            codes.put(device.code);
        }
        try {
            String request = nonce == null ? "null"
                    : new JSONObject().put("query", query).put("nonce", nonce).toString();
            String script = "window.__tmDeviceStep&&window.__tmDeviceStep(" + codes + "," + request + ")";
            Hook.evaluate(web, script, value -> apply(web, value));
        } catch (Exception e) {
            XposedBridge.log("TmCampusPurify: device step: " + e);
        }
    }

    private static void apply(View web, String value) {
        if (value == null || !value.startsWith("{")) {
            return;
        }
        try {
            JSONObject result = new JSONObject(value);
            if (result.optBoolean("page")) {
                // 刚进设备页，不等下一拍，马上再问一次让固定按钮尽快出现
                if (ON_DEVICE_PAGE.add(web)) {
                    web.post(() -> step(web));
                }
            } else {
                ON_DEVICE_PAGE.remove(web);
            }
            JSONObject toggle = result.optJSONObject("toggle");
            if (toggle != null) {
                Devices.toggle(web.getContext(), new Devices.Device(toggle.getString("code"),
                        toggle.getString("name"), "", toggle.getString("query")));
            }
            if ("done".equals(result.optString("state"))) {
                cancel();
            }
        } catch (JSONException e) {
            XposedBridge.log("TmCampusPurify: device result: " + e);
        }
    }
}
