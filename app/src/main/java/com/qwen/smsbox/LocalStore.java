package com.qwen.smsbox;

import android.content.Context;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.util.ArrayList;
import java.util.List;

/**
 * 不是默认短信应用时，系统不给写 content://sms，
 * 收到的短信就自己存一份，界面上照常能看到。
 * src: "sms" = 广播收到， "note" = 从系统短信通知里抓到的（小米的通知类短信/验证码走这条）
 */
public class LocalStore {
    private static final Object LOCK = new Object();
    private static final int MAX = 800;

    public static class Item {
        public String address = "";
        public String body = "";
        public long date;
        public int type = 1;
        public String src = "sms";
    }

    private static File file(Context c) {
        try {
            File d = c.getFilesDir();
            if (!d.isDirectory()) d.mkdirs();
            return new File(d, "local_sms.json");
        } catch (Throwable t) {
            return null;
        }
    }

    private static JSONArray read(Context c) {
        try {
            File f = file(c);
            if (f == null || !f.exists()) return new JSONArray();
            FileInputStream in = new FileInputStream(f);
            ByteArrayOutputStream bos = new ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) > 0) bos.write(buf, 0, n);
            in.close();
            return new JSONArray(new String(bos.toByteArray(), "UTF-8"));
        } catch (Throwable t) {
            LogX.e(c, "local read", t);
            return new JSONArray();
        }
    }

    public static List<Item> all(Context c) {
        ArrayList<Item> out = new ArrayList<Item>();
        synchronized (LOCK) {
            JSONArray arr = read(c);
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.optJSONObject(i);
                if (o == null) continue;
                Item it = new Item();
                it.address = o.optString("a", "");
                it.body = o.optString("b", "");
                it.date = o.optLong("t", 0);
                it.type = o.optInt("y", 1);
                it.src = o.optString("s", "sms");
                out.add(it);
            }
        }
        return out;
    }

    /** 同一个号码 + 同样正文 + 时间很近 → 认为是同一条（通知更新会重复推） */
    public static boolean has(Context c, String address, String body, long date, long windowMs) {
        synchronized (LOCK) {
            JSONArray arr = read(c);
            for (int i = arr.length() - 1; i >= 0 && i > arr.length() - 120; i--) {
                JSONObject o = arr.optJSONObject(i);
                if (o == null) continue;
                if (!body.equals(o.optString("b", ""))) continue;
                if (Math.abs(o.optLong("t", 0) - date) <= windowMs) return true;
            }
        }
        return false;
    }

    public static void add(Context c, String address, String body, long date, String src) {
        synchronized (LOCK) {
            try {
                JSONArray arr = read(c);
                JSONObject o = new JSONObject();
                o.put("a", address);
                o.put("b", body);
                o.put("t", date);
                o.put("y", 1);
                o.put("s", src == null ? "sms" : src);
                arr.put(o);
                while (arr.length() > MAX) arr.remove(0);
                File f = file(c);
                if (f == null) return;
                FileOutputStream out = new FileOutputStream(f, false);
                try {
                    out.write(arr.toString().getBytes("UTF-8"));
                } finally {
                    out.close();
                }
            } catch (Throwable t) {
                LogX.e(c, "local add", t);
            }
        }
    }
}
