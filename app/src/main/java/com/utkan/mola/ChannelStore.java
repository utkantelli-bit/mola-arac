package com.utkan.mola;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/** Kanal listesi: telefonda düzenlenir, araçta gösterilir. */
public final class ChannelStore {

    public static final class Channel {
        public final String name, url, color;
        Channel(String name, String url, String color) {
            this.name = name; this.url = url; this.color = color;
        }
    }

    private static final String PREF = "mola", KEY = "channels";

    private static final String DEFAULTS = "["
            + "{\"name\":\"YouTube\",\"url\":\"https://m.youtube.com\",\"color\":\"#FF0033\"},"
            + "{\"name\":\"TRT (tabii)\",\"url\":\"https://www.tabii.com/tr\",\"color\":\"#1E88E5\"},"
            + "{\"name\":\"ATV\",\"url\":\"https://www.atv.com.tr/canli-yayin\",\"color\":\"#F4511E\"},"
            + "{\"name\":\"Kanal D\",\"url\":\"https://www.kanald.com.tr/canli-yayin\",\"color\":\"#3949AB\"},"
            + "{\"name\":\"Show TV\",\"url\":\"https://www.showtv.com.tr/canli-yayin\",\"color\":\"#8E24AA\"},"
            + "{\"name\":\"Star TV\",\"url\":\"https://www.startv.com.tr/canli-yayin\",\"color\":\"#FDD835\"},"
            + "{\"name\":\"NOW\",\"url\":\"https://www.nowtv.com.tr/canli-yayin\",\"color\":\"#00ACC1\"},"
            + "{\"name\":\"TV8\",\"url\":\"https://www.tv8.com.tr/canli-yayin\",\"color\":\"#43A047\"}"
            + "]";

    private ChannelStore() {}

    private static SharedPreferences prefs(Context c) {
        return c.getApplicationContext().getSharedPreferences(PREF, Context.MODE_PRIVATE);
    }

    public static String json(Context c) {
        return prefs(c).getString(KEY, DEFAULTS);
    }

    /** Geçerli bir liste ise kaydeder. Sadece https adreslerini kabul eder. */
    public static boolean save(Context c, String json) {
        try {
            JSONArray in = new JSONArray(json), out = new JSONArray();
            for (int i = 0; i < in.length(); i++) {
                JSONObject o = in.getJSONObject(i);
                String url = o.optString("url", "").trim();
                String name = o.optString("name", "").trim();
                if (name.isEmpty() || !url.startsWith("https://")) continue;
                JSONObject n = new JSONObject();
                n.put("name", name.length() > 30 ? name.substring(0, 30) : name);
                n.put("url", url);
                n.put("color", o.optString("color", "#FF7A45"));
                out.put(n);
            }
            prefs(c).edit().putString(KEY, out.toString()).apply();
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    public static void reset(Context c) {
        prefs(c).edit().remove(KEY).apply();
    }

    public static List<Channel> list(Context c) {
        List<Channel> r = new ArrayList<>();
        try {
            JSONArray a = new JSONArray(json(c));
            for (int i = 0; i < a.length(); i++) {
                JSONObject o = a.getJSONObject(i);
                r.add(new Channel(o.optString("name"), o.optString("url"), o.optString("color", "#FF7A45")));
            }
        } catch (Exception ignored) { }
        return r;
    }
}
