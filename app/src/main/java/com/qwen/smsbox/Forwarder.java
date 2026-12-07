package com.qwen.smsbox;

import android.content.Context;

import org.json.JSONArray;
import org.json.JSONObject;

/** 转发队列：收到短信先入队，后台线程一封封发，失败了下次再试 */
public class Forwarder {
    private static final Object LOCK = new Object();
    private static boolean running = false;
    private static final int MAX_PENDING = 50;
    private static final int MAX_TRY = 3;

    public static void enqueue(Context ctx, String sender, String body, long date) {
        enqueue(ctx, sender, body, date, "");
    }

    /** src 非空时在邮件里标一句「来自系统通知抓取」 */
    public static void enqueue(Context ctx, String sender, String body, long date, String src) {
        final Context app = ctx.getApplicationContext();
        if (!Prefs.forwardEnabled(app)) return;
        if (Prefs.email(app).length() == 0 || Prefs.auth(app).length() == 0
                || Prefs.to(app).length() == 0) {
            Prefs.setStatus(app, "没配置邮箱，短信没转发 · " + Ui.hm(System.currentTimeMillis()));
            LogX.i(app, "skip forward: not configured");
            return;
        }
        // 同一条短信可能既走广播又走通知抓取，队列里已经有就别再排
        synchronized (LOCK) {
            try {
                JSONArray old = new JSONArray(Prefs.queue(app));
                for (int i = 0; i < old.length(); i++) {
                    JSONObject o = old.optJSONObject(i);
                    if (o == null) continue;
                    if (body.equals(o.optString("b", ""))
                            && Math.abs(date - o.optLong("t", 0)) < 180000) {
                        LogX.i(app, "skip duplicate forward: " + sender);
                        return;
                    }
                }
            } catch (Throwable ignored) {
            }
        }
        synchronized (LOCK) {
            try {
                JSONArray q = new JSONArray(Prefs.queue(app));
                JSONObject o = new JSONObject();
                o.put("s", sender);
                o.put("b", body);
                o.put("t", date);
                o.put("n", 0);
                if (src != null && src.length() > 0) o.put("src", src);
                q.put(o);
                while (q.length() > MAX_PENDING) q.remove(0);
                Prefs.setQueue(app, q.toString());
                LogX.i(app, "queued sms from " + sender);
            } catch (Throwable t) {
                LogX.e(app, "enqueue", t);
                return;
            }
        }
        kick(app);
    }

    public static void kick(final Context ctx) {
        final Context app = ctx.getApplicationContext();
        synchronized (LOCK) {
            if (running) return;
            running = true;
        }
        Thread th = new Thread(new Runnable() {
            public void run() {
                try {
                    drain(app);
                } catch (Throwable t) {
                    LogX.e(app, "drain", t);
                } finally {
                    synchronized (LOCK) {
                        running = false;
                    }
                }
            }
        }, "sms-forward");
        th.setPriority(Thread.MIN_PRIORITY + 1);
        th.start();
    }

    /** 从通知里抓到的短信走这条 */
    public static void enqueueNote(Context ctx, String sender, String body, long date) {
        enqueue(ctx, sender, body, date, "系统通知");
    }

    /** 收短信的广播别急着收工，等一会儿让它把信发出去 */
    public static void waitIdle(long maxMs) {
        long end = System.currentTimeMillis() + maxMs;
        while (System.currentTimeMillis() < end) {
            synchronized (LOCK) {
                if (!running) return;
            }
            try {
                Thread.sleep(120);
            } catch (InterruptedException e) {
                return;
            }
        }
    }

    public static int pending(Context c) {
        try {
            return new JSONArray(Prefs.queue(c)).length();
        } catch (Throwable t) {
            return 0;
        }
    }

    private static void drain(Context app) {
        while (true) {
            JSONObject item;
            synchronized (LOCK) {
                try {
                    JSONArray q = new JSONArray(Prefs.queue(app));
                    if (q.length() == 0) return;
                    item = q.getJSONObject(0);
                } catch (Throwable t) {
                    return;
                }
            }
            if (!Prefs.configured(app)) return;

            String sender = item.optString("s", "");
            String body = item.optString("b", "");
            long date = item.optLong("t", System.currentTimeMillis());
            try {
                String src = item.optString("src", "");
                StringBuilder txt = new StringBuilder();
                txt.append("发件人：").append(sender).append('\n');
                txt.append("时间：").append(Ui.full(date)).append('\n');
                if (src.length() > 0) txt.append("来源：").append(src).append('\n');
                txt.append('\n').append(body);
                Mailer.send(Prefs.email(app), Prefs.auth(app), Prefs.to(app),
                        "短信转发｜" + sender, txt.toString());
                removeFirst(app);
                Prefs.setStatus(app, "✅ 已转发 " + sender + " · " + Ui.hm(System.currentTimeMillis()));
                LogX.i(app, "forwarded " + sender);
            } catch (Throwable t) {
                LogX.e(app, "send mail", t);
                int n = item.optInt("n", 0) + 1;
                if (n >= MAX_TRY) {
                    removeFirst(app);
                    Prefs.setStatus(app, "❌ 转发失败：" + brief(t) + " · " + Ui.hm(System.currentTimeMillis()));
                } else {
                    try {
                        item.put("n", n);
                        synchronized (LOCK) {
                            JSONArray cur = new JSONArray(Prefs.queue(app));
                            if (cur.length() > 0) cur.put(0, item);
                            Prefs.setQueue(app, cur.toString());
                        }
                    } catch (Throwable ignored) {
                    }
                    Prefs.setStatus(app, "⚠ 转发失败，稍后再试：" + brief(t));
                }
                return;
            }
        }
    }

    private static void removeFirst(Context app) {
        synchronized (LOCK) {
            try {
                JSONArray cur = new JSONArray(Prefs.queue(app));
                if (cur.length() > 0) cur.remove(0);
                Prefs.setQueue(app, cur.toString());
            } catch (Throwable ignored) {
            }
        }
    }

    public static String brief(Throwable t) {
        String m = t.getMessage();
        if (m == null) m = t.getClass().getSimpleName();
        if (m.length() > 90) m = m.substring(0, 90) + "…";
        return m;
    }
}
