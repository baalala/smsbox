package com.qwen.smsbox;

import android.content.Context;
import android.content.SharedPreferences;

public class Prefs {
    private static SharedPreferences sp(Context c) {
        return c.getSharedPreferences("smsbox", Context.MODE_PRIVATE);
    }

    public static boolean forwardEnabled(Context c) {
        return sp(c).getBoolean("forward_enabled", false);
    }

    public static void setForwardEnabled(Context c, boolean v) {
        sp(c).edit().putBoolean("forward_enabled", v).apply();
    }

    public static String email(Context c) {
        return sp(c).getString("email", "");
    }

    public static String auth(Context c) {
        return sp(c).getString("auth", "");
    }

    public static String to(Context c) {
        return sp(c).getString("to", "");
    }

    public static void saveMail(Context c, String email, String auth, String to) {
        sp(c).edit().putString("email", email).putString("auth", auth).putString("to", to).apply();
    }

    public static String status(Context c) {
        return sp(c).getString("status", "");
    }

    public static void setStatus(Context c, String s) {
        sp(c).edit().putString("status", s).apply();
    }

    public static String queue(Context c) {
        return sp(c).getString("queue", "[]");
    }

    public static void setQueue(Context c, String s) {
        sp(c).edit().putString("queue", s).apply();
    }

    public static boolean askedRole(Context c) {
        return sp(c).getBoolean("asked_role", false);
    }

    public static void setAskedRole(Context c, boolean v) {
        sp(c).edit().putBoolean("asked_role", v).apply();
    }

    /** 后台轮询已经处理到哪条 _id */
    public static long watchId(Context c) {
        return sp(c).getLong("watch_id", 0);
    }

    public static void setWatchId(Context c, long id) {
        sp(c).edit().putLong("watch_id", id).apply();
    }

    public static boolean configured(Context c) {
        return forwardEnabled(c)
                && email(c).length() > 0 && auth(c).length() > 0 && to(c).length() > 0;
    }
}
