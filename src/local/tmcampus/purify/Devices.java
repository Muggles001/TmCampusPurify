package local.tmcampus.purify;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

import de.robv.android.xposed.XposedBridge;

/** 固定到首页的饮水机，顺序即首页顺序。 */
final class Devices {
    private static final String KEY = "devices";
    private static final String PAGE =
            "https://share.confong.cn/app/tmall-xiaoyuan/tmxy-m-share/laundry/waterDetail?";

    static final class Device {
        /** 机身编号，用来判断是不是同一台。 */
        final String code;
        /** 位置。 */
        final String name;
        /** 热水、直饮这类名称，查到设备信息前为空。 */
        final String type;
        /** 解锁页认设备用的参数：从列表进是 id=…，扫码进是 result=…。 */
        final String query;

        Device(String code, String name, String type, String query) {
            this.code = code;
            this.name = name;
            this.type = type;
            this.query = query;
        }

        String url() {
            return PAGE + query + "&hideNavigator=true";
        }
    }

    private static String parsedFrom;
    private static List<Device> parsed;

    /** 网页轮询和首页都频繁读取，内容没变时直接用上次解析的结果。 */
    static synchronized List<Device> load(Context context) {
        String raw = prefs(context).getString(KEY, "[]");
        if (raw.equals(parsedFrom)) {
            return new ArrayList<>(parsed);
        }
        List<Device> devices = new ArrayList<>();
        try {
            JSONArray saved = new JSONArray(raw);
            for (int i = 0; i < saved.length(); i++) {
                JSONObject item = saved.getJSONObject(i);
                devices.add(new Device(item.getString("code"), item.getString("name"), item.optString("type"),
                        item.getString("query")));
            }
        } catch (JSONException e) {
            XposedBridge.log("TmCampusPurify: devices: " + e);
        }
        parsedFrom = raw;
        parsed = devices;
        return new ArrayList<>(devices);
    }

    static void save(Context context, List<Device> devices) {
        JSONArray array = new JSONArray();
        try {
            for (Device device : devices) {
                array.put(new JSONObject().put("code", device.code).put("name", device.name)
                        .put("type", device.type).put("query", device.query));
            }
        } catch (JSONException e) {
            XposedBridge.log("TmCampusPurify: devices: " + e);
            return;
        }
        prefs(context).edit().putString(KEY, array.toString()).apply();
    }

    /** 已固定则取消，否则加到末尾。返回操作后是否处于固定状态。 */
    static boolean toggle(Context context, Device device) {
        List<Device> devices = load(context);
        boolean removed = devices.removeIf(other -> other.code.equals(device.code));
        if (!removed) {
            devices.add(device);
        }
        save(context, devices);
        return !removed;
    }

    /** 记下查到的名称和位置，下次打开时不用等查询就能显示。返回更新后的设备。 */
    static Device describe(Context context, Device device, String name, String type) {
        String place = name.isEmpty() ? device.name : name;
        if (place.equals(device.name) && type.equals(device.type)) {
            return device;
        }
        Device updated = new Device(device.code, place, type, device.query);
        List<Device> devices = load(context);
        devices.replaceAll(other -> other.code.equals(device.code) ? updated : other);
        save(context, devices);
        return updated;
    }

    static void remove(Context context, String code) {
        List<Device> devices = load(context);
        devices.removeIf(device -> device.code.equals(code));
        save(context, devices);
    }

    private static SharedPreferences prefs(Context context) {
        return context.getSharedPreferences(Option.PREFS, Context.MODE_PRIVATE);
    }
}
