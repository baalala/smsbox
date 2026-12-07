package com.qwen.smsbox;

import android.content.Context;
import android.util.TypedValue;

import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Date;
import java.util.Locale;

public class Ui {
    private static final SimpleDateFormat HM = new SimpleDateFormat("HH:mm", Locale.CHINA);
    private static final SimpleDateFormat MD = new SimpleDateFormat("M月d日", Locale.CHINA);
    private static final SimpleDateFormat YMD = new SimpleDateFormat("yyyy/M/d", Locale.CHINA);
    private static final SimpleDateFormat FULL = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.CHINA);

    public static int dp(Context c, float v) {
        return (int) TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v,
                c.getResources().getDisplayMetrics());
    }

    public static String hm(long t) {
        return HM.format(new Date(t));
    }

    public static String full(long t) {
        return FULL.format(new Date(t));
    }

    /** 会话列表用：今天只显示时间，今年显示月日，更早显示年月日 */
    public static String listTime(long t) {
        Calendar now = Calendar.getInstance();
        Calendar that = Calendar.getInstance();
        that.setTimeInMillis(t);
        if (now.get(Calendar.YEAR) == that.get(Calendar.YEAR)
                && now.get(Calendar.DAY_OF_YEAR) == that.get(Calendar.DAY_OF_YEAR)) {
            return HM.format(new Date(t));
        }
        if (now.get(Calendar.YEAR) == that.get(Calendar.YEAR)) {
            return MD.format(new Date(t));
        }
        return YMD.format(new Date(t));
    }

    public static String suffix(long t) {
        Calendar now = Calendar.getInstance();
        Calendar that = Calendar.getInstance();
        that.setTimeInMillis(t);
        if (now.get(Calendar.YEAR) == that.get(Calendar.YEAR)
                && now.get(Calendar.DAY_OF_YEAR) == that.get(Calendar.DAY_OF_YEAR)) {
            return HM.format(new Date(t));
        }
        return MD.format(new Date(t)) + " " + HM.format(new Date(t));
    }

    public static String shortAddr(String addr) {
        if (addr == null || addr.length() == 0) return "未知号码";
        String a = addr.trim();
        if (a.startsWith("+86")) a = a.substring(3);
        return a;
    }

    public static String initial(String addr) {
        String a = shortAddr(addr);
        if (a.startsWith("106")) return "通";
        return a.length() > 0 ? a.substring(0, 1) : "?";
    }
}
