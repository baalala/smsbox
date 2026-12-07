package com.qwen.smsbox;

import android.content.Context;
import android.database.Cursor;
import android.provider.Telephony;

import java.util.ArrayList;

/**
 * 补漏：只在「打开 app」的时候跑一次，把库里比上次多出来的收件箱短信补转出去。
 *
 * v1.9 起不常驻、不轮询、不闹钟、不后台服务 —— 平时靠两件事把本 app 拉起来：
 *   1. 系统发出 SMS_RECEIVED 广播（普通短信，静态 receiver 就能收）
 *   2. 系统短信弹通知，通知监听被系统唤醒（小米/ROOT 特权通道的通知类短信、验证码）
 * 万一两条路都漏了（机器被冻透、进程被强杀），打开 app 这一下就补上。
 */
public class Catchup {

    public static void scanAsync(Context c) {
        final Context app = c.getApplicationContext();
        Thread t = new Thread(new Runnable() {
            public void run() {
                scan(app);
            }
        }, "sms-catchup");
        t.start();
    }

    public static void scan(Context app) {
        long last = Prefs.watchId(app);
        Cursor c = null;
        try {
            c = app.getContentResolver().query(Telephony.Sms.CONTENT_URI,
                    new String[]{"_id", "address", "body", "date", "type"},
                    null, null, "_id DESC");
            if (c == null) return;
            ArrayList<long[]> ids = new ArrayList<long[]>();
            ArrayList<String[]> rows = new ArrayList<String[]>();
            long max = last;
            int n = 0;
            while (c.moveToNext() && n < 200) {
                n++;
                long id = c.getLong(0);
                if (id > max) max = id;
                if (id <= last) continue;
                if (c.getInt(4) != 1) continue; // 只认收件箱
                String a = c.getString(1) == null ? "未知号码" : c.getString(1);
                String b = c.getString(2) == null ? "" : c.getString(2);
                ids.add(new long[]{id, c.getLong(3)});
                rows.add(new String[]{a, b});
            }
            if (last == 0) {
                // 第一次跑：只记基线，别把历史短信全转出去
                Prefs.setWatchId(app, max);
                LogX.i(app, "catchup baseline id=" + max);
                return;
            }
            int added = 0;
            for (int i = ids.size() - 1; i >= 0; i--) {
                String a = rows.get(i)[0];
                String b = rows.get(i)[1];
                long t = ids.get(i)[1];
                // 广播/通知那条路已经转过的，这里别再转一遍
                if (LocalStore.has(app, a, b, t, 10 * 60 * 1000L)) continue;
                LogX.i(app, "catchup found " + a);
                Forwarder.enqueue(app, a, b, t, "补扫");
                added++;
            }
            if (max > last) Prefs.setWatchId(app, max);
            if (added > 0 && Prefs.forwardEnabled(app)) Forwarder.kick(app);
        } catch (Throwable t) {
            LogX.e(app, "catchup", t);
        } finally {
            if (c != null) c.close();
        }
    }
}
