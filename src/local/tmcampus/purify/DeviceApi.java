package local.tmcampus.purify;

import android.content.Context;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.lang.reflect.Constructor;
import java.lang.reflect.Method;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Consumer;

import de.robv.android.xposed.XposedBridge;

/**
 * 首页上查设备状态和原地解锁。走应用自己的 mtop 通道，接口和参数与解锁页网页发出的一致，
 * 区别是不带优惠券和限时折扣。
 */
final class DeviceApi {
    interface Transport {
        /**
         * 成功时返回接口的 data 字段。服务端明确拒绝时抛 {@link Refused}；网络错误、超时等
         * 不确定请求是否生效的情况抛其他异常。
         */
        JSONObject send(String api, JSONObject data) throws Exception;
    }

    static final class Refused extends Exception {
        Refused(String message) {
            super(message);
        }
    }

    static final class Info {
        final String status;
        final String type;
        final String address;
        final boolean usable;
        /** 正在运行且是本人的订单。 */
        final boolean mine;
        /** 这类设备解锁后还要在网页上点“开始出水”。 */
        final boolean startsOnPage;
        private final JSONObject device;

        private Info(JSONObject device) {
            this.device = device;
            status = device.optString("userDeviceStatus");
            type = text(device, "deviceName");
            address = text(device, "address");
            usable = device.optBoolean("deviceCanUse", true);
            mine = status.equals("RUNNING") && !text(device, "serviceOrderId").isEmpty();
            String platform = device.optString("platform");
            startsOnPage = platform.equals("XingBang")
                    || (platform.equals("XiZhiLang") && !device.optBoolean("xizhilangWaterDeviceNew"));
        }

        private static String text(JSONObject object, String key) {
            return object.isNull(key) ? "" : object.optString(key);
        }

        /** 和设备列表里的叫法一致；认不出的状态返回空串。 */
        String label() {
            if (!usable) {
                return "暂不可用";
            }
            switch (status) {
                case "IDLE":
                    return "空闲中";
                case "RUNNING":
                    return mine ? "已解锁" : "工作中";
                case "MALFUNCTIONING":
                    return "故障中";
                case "NON_SERVICE_HOURS":
                    return "已歇业";
                case "PRESETING":
                    return "预约中";
                default:
                    return "";
            }
        }

        boolean idle() {
            return usable && status.equals("IDLE");
        }
    }

    enum Next {
        /** 留在首页。 */
        STAY,
        /** 打开设备页，由用户操作。 */
        OPEN_PAGE,
        /** 打开设备页并自动按解锁：首页没办成的情况交给页面处理，它有完整的提示和引导。 */
        UNLOCK_ON_PAGE
    }

    static final class Outcome {
        final Next next;
        final String message;

        private Outcome(Next next, String message) {
            this.next = next;
            this.message = message;
        }
    }

    private static final ExecutorService WORKERS = Executors.newFixedThreadPool(3);
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    /** 最近一次查到的状态，首页重建时先用它显示。 */
    private static final Map<String, Info> LAST = new ConcurrentHashMap<>();

    static Info last(Devices.Device device) {
        return LAST.get(device.code);
    }

    /** 后台查询，成功后在主线程回调；失败只记日志，界面保留原状。 */
    static void refresh(Transport transport, Devices.Device device, Consumer<Info> done) {
        WORKERS.execute(() -> {
            try {
                Info info = query(transport, device);
                MAIN.post(() -> done.accept(info));
            } catch (Exception e) {
                XposedBridge.log("TmCampusPurify: device status: " + e);
            }
        });
    }

    static void unlockAsync(Transport transport, Devices.Device device, Consumer<Outcome> done) {
        WORKERS.execute(() -> {
            Outcome outcome = unlock(transport, device);
            MAIN.post(() -> done.accept(outcome));
        });
    }

    static Info query(Transport transport, Devices.Device device) throws Exception {
        JSONObject request = new JSONObject().put("isv", "CAMPUS").put("businessType", "WASH_AND_CARE")
                .put("resNo", number(device)).put("paymentChannel", "TMXY_APP");
        JSONObject data = transport.send("mtop.tmall.campus.share.applet.general.device.info",
                new JSONObject().put("requestType", "DEVICE_INFO_GET").put("requestJson", request.toString()));
        Info info = new Info(data.getJSONObject("data").getJSONObject("deviceResponse"));
        LAST.put(device.code, info);
        return info;
    }

    static Outcome unlock(Transport transport, Devices.Device device) {
        try {
            Info info = query(transport, device);
            if (info.mine) {
                return info.startsOnPage ? new Outcome(Next.OPEN_PAGE, "已解锁")
                        : new Outcome(Next.STAY, "已经解锁，请在设备上取水");
            }
            if (info.status.equals("PRESETING")) {
                return new Outcome(Next.OPEN_PAGE, "设备预约中");
            }
            if (!info.idle()) {
                String label = info.label();
                return label.isEmpty() ? new Outcome(Next.UNLOCK_ON_PAGE, null)
                        : new Outcome(Next.STAY, "设备" + label);
            }
            JSONObject start = new JSONObject().put("deviceId", number(device)).put("paymentChannel", "TMXY_APP");
            // 有水卡时要带上卡号，否则会改从钱包扣款
            JSONArray cards = waterCards(transport, device, info);
            if (cards.length() > 0) {
                start.put("discountCardInstanceIds", cards.toString());
            }
            try {
                transport.send("mtop.tmall.campus.share.applet.device.water.start", start);
            } catch (Refused e) {
                // 余额不足之类，交给页面再按一次，它会给出充值等引导
                XposedBridge.log("TmCampusPurify: unlock refused: " + e.getMessage());
                return new Outcome(Next.UNLOCK_ON_PAGE, null);
            } catch (Exception e) {
                // 不知道服务端有没有收到，再按一次可能重复下单，只打开页面让用户看状态
                XposedBridge.log("TmCampusPurify: unlock unknown: " + e);
                LAST.remove(device.code);
                return new Outcome(Next.OPEN_PAGE, "没收到解锁结果，请在页面上确认");
            }
            LAST.remove(device.code);
            return info.startsOnPage ? new Outcome(Next.OPEN_PAGE, "已解锁，请点“开始出水”")
                    : new Outcome(Next.STAY, "解锁成功，请在设备上取水");
        } catch (Exception e) {
            XposedBridge.log("TmCampusPurify: unlock: " + e);
            return new Outcome(Next.UNLOCK_ON_PAGE, null);
        }
    }

    private static JSONArray waterCards(Transport transport, Devices.Device device, Info info) throws Exception {
        JSONObject request = new JSONObject().put("businessType", "WASH_AND_CARE").put("toolCode", "NUMBER_CARD")
                .put("deviceCode", number(device))
                .put("campusAreaCode", info.device.opt("campusAreaId"))
                .put("relationShipId", info.device.opt("relationshipId"))
                .put("washDeviceType", info.device.opt("deviceType"));
        JSONObject data = transport.send("mtop.tmall.campus.share.new.activity.list.optimal.get", request)
                .optJSONObject("data");
        JSONArray ids = new JSONArray();
        if (data != null && data.optBoolean("hasAvailableCard")) {
            JSONArray cards = data.getJSONArray("availableCardList");
            for (int i = 0; i < cards.length(); i++) {
                ids.put(cards.getJSONObject(i).get("id"));
            }
        }
        return ids;
    }

    /** 接口认的设备号。扫码进来的页面带的是二维码网址，取法和网页一致。 */
    static String number(Devices.Device device) throws JSONException {
        Uri query = Uri.parse("x:/?" + device.query);
        String id = query.getQueryParameter("id");
        if (id != null) {
            return id;
        }
        String result = query.getQueryParameter("result");
        if (result == null) {
            throw new JSONException("no device number in " + device.query);
        }
        String link = Uri.decode(result);
        String inLink = Uri.parse(link).getQueryParameter("id");
        return inLink != null ? inLink : link.substring(link.lastIndexOf('/') + 1);
    }

    private static Mtop channel;

    static Transport mtop(Context context, ClassLoader loader) {
        return (api, data) -> {
            Mtop mtop;
            synchronized (DeviceApi.class) {
                if (channel == null) {
                    channel = new Mtop(loader);
                }
                mtop = channel;
            }
            return mtop.send(context.getApplicationContext(), api, data);
        };
    }

    /** 应用自己的 mtop 通道，反射查到的方法只查一次。 */
    private static final class Mtop {
        private final Method instance;
        private final Method build;
        private final Method ttid;
        private final Constructor<?> newRequest;
        private final Method apiName;
        private final Method version;
        private final Method data;
        private final Method ecode;
        private final Method session;
        private final Method method;
        private final Object post;
        private final Method retry;
        private final Method connectTimeout;
        private final Method socketTimeout;
        private final Method sync;

        Mtop(ClassLoader loader) throws Exception {
            Class<?> mtop = Class.forName("mtopsdk.mtop.intf.Mtop", true, loader);
            Class<?> request = Class.forName("mtopsdk.mtop.domain.MtopRequest", true, loader);
            Class<?> methods = Class.forName("mtopsdk.mtop.domain.MethodEnum", true, loader);
            Class<?> builder = Class.forName("mtopsdk.mtop.intf.MtopBuilder", true, loader);
            instance = mtop.getMethod("instance", String.class, Context.class, String.class);
            build = mtop.getMethod("build", request, String.class);
            ttid = Class.forName("com.tmall.campus.utils.AppInfo", true, loader).getMethod("getTTID");
            newRequest = request.getConstructor();
            apiName = request.getMethod("setApiName", String.class);
            version = request.getMethod("setVersion", String.class);
            data = request.getMethod("setData", String.class);
            ecode = request.getMethod("setNeedEcode", boolean.class);
            session = request.getMethod("setNeedSession", boolean.class);
            method = builder.getMethod("reqMethod", methods);
            post = methods.getField("POST").get(null);
            retry = builder.getMethod("retryTime", int.class);
            connectTimeout = builder.getMethod("setConnectionTimeoutMilliSecond", int.class);
            socketTimeout = builder.getMethod("setSocketTimeoutMilliSecond", int.class);
            sync = builder.getMethod("syncRequest");
        }

        JSONObject send(Context app, String api, JSONObject body) throws Exception {
            String id = (String) ttid.invoke(null);
            Object request = newRequest.newInstance();
            apiName.invoke(request, api);
            version.invoke(request, "1.0");
            data.invoke(request, body.toString());
            ecode.invoke(request, true);
            session.invoke(request, true);
            Object builder = build.invoke(instance.invoke(null, "INNER", app, id), request, id);
            method.invoke(builder, post);
            // 默认会在网络出错时自动重发，启动请求重发可能下两次单
            boolean starts = api.endsWith(".water.start");
            retry.invoke(builder, starts ? 0 : 1);
            connectTimeout.invoke(builder, 5000);
            socketTimeout.invoke(builder, starts ? 15000 : 8000);
            Object response = sync.invoke(builder);
            Class<?> type = response.getClass();
            if (!(Boolean) type.getMethod("isApiSuccess").invoke(response)) {
                String code = String.valueOf(type.getMethod("getRetCode").invoke(response));
                String message = api + ": " + code + " " + type.getMethod("getRetMsg").invoke(response);
                // 系统级错误码（签名、网络、超时、限流）说明不了服务端是否处理过
                boolean unsure = (Boolean) type.getMethod("isNetworkError").invoke(response)
                        || code.startsWith("ANDROID_SYS") || code.startsWith("FAIL_SYS");
                throw unsure ? new IllegalStateException(message) : new Refused(message);
            }
            JSONObject result = (JSONObject) type.getMethod("getDataJsonObject").invoke(response);
            return result != null ? result : new JSONObject();
        }
    }
}
