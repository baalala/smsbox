package com.qwen.smsbox;

import android.content.Context;

import java.io.File;
import java.io.FileOutputStream;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/** 出问题先看 设置 → 诊断与日志 */
public class LogX {
    private static final long MAX = 200 * 1024;
    private static final String NAME = "sms.log";

    public static synchronized void i(Context c, String msg) {
        write(c, "I", msg, null);
    }

    public static synchronized void e(Context c, String tag, Throwable t) {
        write(c, "E", tag, t);
    }

    public static File file(Context c) {
        if (c == null) return null;
        try {
            File d = c.getExternalFilesDir(null);
            if (d == null) d = c.getFilesDir();
            if (!d.isDirectory()) d.mkdirs();
            return new File(d, NAME);
        } catch (Throwable t) {
            return null;
        }
    }

    private static void write(Context c, String lvl, String msg, Throwable t) {
        try {
            File f = file(c);
            if (f == null) return;
            if (f.length() > MAX) {
                File old = new File(f.getAbsolutePath() + ".1");
                if (old.exists()) old.delete();
                f.renameTo(old);
            }
            StringBuilder sb = new StringBuilder();
            sb.append(new SimpleDateFormat("MM-dd HH:mm:ss", Locale.US).format(new Date()))
                    .append(' ').append(lvl).append(' ').append(msg);
            if (t != null) {
                sb.append(" | ").append(t.getClass().getSimpleName()).append(": ").append(t.getMessage());
                StackTraceElement[] st = t.getStackTrace();
                for (int i = 0; i < st.length && i < 4; i++) {
                    sb.append("\n    at ").append(st[i].toString());
                }
            }
            sb.append('\n');
            FileOutputStream fos = new FileOutputStream(f, true);
            try {
                fos.write(sb.toString().getBytes("UTF-8"));
            } finally {
                fos.close();
            }
        } catch (Throwable ignored) {
        }
    }
}
