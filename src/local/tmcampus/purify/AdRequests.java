package local.tmcampus.purify;

import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.Arrays;
import java.util.List;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;

/**
 * 让支付成功页拿不到广告和任务卡的数据，页面按没有处理。支付、订单等接口不在名单里。
 */
final class AdRequests extends XC_MethodHook {
    /** 商品推荐（阿里妈妈广告），只用于展示，不发请求。 */
    private static final List<String> BLOCKED = Arrays.asList(
            "mtop.tmall.campus.guide.advertising.tanx.item.page.v2");
    /** 小红花任务卡。这个请求同时给任务记数，所以照常发出，只是不把结果交给页面。 */
    private static final List<String> HIDDEN = Arrays.asList(
            "mtop.tmall.campus.guide.taskcenter.task.trigger.payment");

    private final ClassLoader loader;

    private AdRequests(ClassLoader loader) {
        this.loader = loader;
    }

    /** 同步和异步请求最终都走这个私有方法。 */
    static void hook(ClassLoader loader) throws Exception {
        Method send = Class.forName("mtopsdk.mtop.intf.MtopBuilder", false, loader)
                .getDeclaredMethod("asyncRequest", Class.forName("mtopsdk.mtop.common.MtopListener", false, loader));
        XposedBridge.hookMethod(send, new AdRequests(loader));
    }

    @Override
    protected void beforeHookedMethod(MethodHookParam p) throws Throwable {
        Object request = Class.forName("mtopsdk.mtop.intf.MtopBuilder", false, loader)
                .getField("request").get(p.thisObject);
        if (request == null) {
            return;
        }
        String api = (String) request.getClass().getMethod("getApiName").invoke(request);
        if (api == null) {
            return;
        }
        String name = api.toLowerCase(java.util.Locale.ROOT);
        String version = (String) request.getClass().getMethod("getVersion").invoke(request);
        if (HIDDEN.contains(name)) {
            p.args[0] = discardingResult(p.args[0], api, version);
            return;
        }
        if (!BLOCKED.contains(name)) {
            return;
        }
        Object handle = type("mtopsdk.mtop.common.ApiID")
                .getConstructor(type("mtopsdk.network.Call"),
                        type("mtopsdk.framework.domain.MtopContext"))
                .newInstance(null, null);
        fail(p.args[0], api, version);
        p.setResult(handle);
    }

    private Object failure(String api, String version) throws Exception {
        Class<?> responseType = type("mtopsdk.mtop.domain.MtopResponse");
        Object response = responseType
                .getConstructor(String.class, String.class, String.class, String.class)
                .newInstance(api, version, "AD_BLOCKED", "blocked");
        return type("mtopsdk.mtop.common.MtopFinishEvent").getConstructor(responseType).newInstance(response);
    }

    /** 包一层回调：请求结束时换成业务失败结果，缓存和分段数据不转交。 */
    private Object discardingResult(Object listener, String api, String version) throws Exception {
        Class<?> finish = type("mtopsdk.mtop.common.MtopCallback$MtopFinishListener");
        if (!finish.isInstance(listener)) {
            return listener;
        }
        Object event = failure(api, version);
        return Proxy.newProxyInstance(loader, new Class<?>[]{finish}, (proxy, method, args) -> {
            switch (method.getName()) {
                case "onFinished":
                    return method.invoke(listener, event, args[1]);
                case "equals":
                    return proxy == args[0];
                case "hashCode":
                    return System.identityHashCode(proxy);
                case "toString":
                    return "discarding " + listener;
                default:
                    return null;
            }
        });
    }

    private void fail(Object listener, String api, String version) throws Exception {
        Class<?> finish = type("mtopsdk.mtop.common.MtopCallback$MtopFinishListener");
        if (!finish.isInstance(listener)) {
            return;
        }
        Object event = failure(api, version);
        Method onFinished = finish.getMethod("onFinished", type("mtopsdk.mtop.common.MtopFinishEvent"), Object.class);
        // 同步调用方要先进入等待才收得到结果，所以稍后在另一条线程上回调
        new Thread(() -> {
            try {
                Thread.sleep(50);
                onFinished.invoke(listener, event, null);
            } catch (Exception e) {
                XposedBridge.log("TmCampusPurify: ad callback: " + e);
            }
        }).start();
    }

    private Class<?> type(String name) throws ClassNotFoundException {
        return Class.forName(name, false, loader);
    }
}
