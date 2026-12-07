package com.qwen.smsbox;

import android.app.Notification;
import android.content.ComponentName;
import android.content.Context;
import android.os.Bundle;
import android.os.Parcelable;
import android.provider.Settings;
import android.service.notification.NotificationListenerService;
import android.service.notification.StatusBarNotification;
import android.text.TextUtils;

import java.util.ArrayList;
import java.util.List;

/**
 * 小米（MIUI / HyperOS）把通知类短信、验证码牢牢攥在自己的短信应用里，
 * 第三方应用连默认短信应用都收不到广播，库里也查不着。
 * 那就退一步：读系统短信应用弹出的那条通知，从里面把正文抠出来。
 * 需要用户在「通知使用权」里授权。
 */
public class SmsNotificationListener extends NotificationListenerService {

    private static class Line {
        String sender = "";
        String body = "";
    }

    /** 已经处理过的，防止通知刷新时重复入库 */
    private static final List<String> SEEN = new ArrayList<String>();

    public static boolean enabled(Context c) {
        try {
            String flat = Settings.Secure.getString(c.getContentResolver(),
                    "enabled_notification_listeners");
            if (TextUtils.isEmpty(flat)) return false;
            ComponentName me = new ComponentName(c, SmsNotificationListener.class);
            return flat.contains(me.flattenToString()) || flat.contains(c.getPackageName());
        } catch (Throwable t) {
            return false;
        }
    }

    public void onListenerConnected() {
        LogX.i(this, "notification listener connected");
    }

    /**
     * 系统把监听解绑了（被强杀、省电策略、系统重启）。
     * 不靠任何常驻服务，就求系统把咱重新挂上 —— 下一次来短信照样能唤醒。
     */
    public void onListenerDisconnected() {
        LogX.i(this, "notification listener disconnected, rebind 请求");
        try {
            requestRebind(new ComponentName(this, SmsNotificationListener.class));
        } catch (Throwable t) {
            LogX.e(this, "rebind", t);
        }
    }

    public void onNotificationPosted(StatusBarNotification sbn) {
        final PendingResult2 p = new PendingResult2();
        try {
            if (sbn == null) return;
            final String pkg = sbn.getPackageName();
            if (!looksLikeSmsApp(pkg)) return;
            android.app.Notification n = sbn.getNotification();
            if (n == null) return;
            if ((n.flags & Notification.FLAG_GROUP_SUMMARY) != 0) return;
            Bundle ex = n.extras;
            if (ex == null) return;

            List<Line> lines = extract(ex);
            if (lines.isEmpty()) {
                LogX.i(this, "notify no text: " + pkg);
                return;
            }
            final long now = System.currentTimeMillis();
            final Context app = getApplicationContext();
            final List<Line> finalLines = lines;
            Thread th = new Thread(new Runnable() {
                public void run() {
                    try {
                        for (Line ln : finalLines) {
                            if (!SmsText.accept(ln.sender, ln.body)) continue;
                            if (LocalStore.has(app, ln.sender, ln.body, now, 10 * 60 * 1000L)) continue;
                            if (SmsText.seenInDb(app, ln.body, now)) continue;
                            String key = ln.sender + "|" + ln.body;
                            synchronized (SEEN) {
                                if (SEEN.contains(key)) continue;
                                SEEN.add(key);
                                while (SEEN.size() > 200) SEEN.remove(0);
                            }
                            LocalStore.add(app, ln.sender, ln.body, now, "note");
                            Notifier.newSms(app, -1, ln.sender, ln.body);
                            Forwarder.enqueueNote(app, ln.sender, ln.body, now);
                            LogX.i(app, "notify sms: " + ln.sender + " / " + SmsText.mask(ln.body));
                        }
                    } catch (Throwable t) {
                        LogX.e(app, "notify handle", t);
                    }
                }
            }, "sms-note");
            th.start();
        } catch (Throwable t) {
            LogX.e(this, "onNotificationPosted", t);
        }
    }

    private static class PendingResult2 {
    }

    /** 从通知里把 "谁 + 说了啥" 掏出来 */
    private static List<Line> extract(Bundle ex) {
        ArrayList<Line> out = new ArrayList<Line>();
        String title = s(ex.getCharSequence(android.app.Notification.EXTRA_TITLE));
        String conv = s(ex.getCharSequence(android.app.Notification.EXTRA_CONVERSATION_TITLE));
        String sub = s(ex.getCharSequence(android.app.Notification.EXTRA_SUB_TEXT));
        String text = s(ex.getCharSequence(android.app.Notification.EXTRA_TEXT));
        String big = s(ex.getCharSequence(android.app.Notification.EXTRA_BIG_TEXT));

        String who = firstNonEmpty(conv, title, sub);

        // MessagingStyle 里的每条
        try {
            Parcelable[] msgs = ex.getParcelableArray(android.app.Notification.EXTRA_MESSAGES);
            if (msgs != null) {
                for (Parcelable p : msgs) {
                    if (!(p instanceof Bundle)) continue;
                    Bundle b = (Bundle) p;
                    String t = s(b.getCharSequence("text"));
                    CharSequence cs = b.getCharSequence("sender");
                    String sn = cs == null ? "" : cs.toString();
                    if (TextUtils.isEmpty(t)) continue;
                    Line ln = new Line();
                    ln.sender = SmsText.sender(firstNonEmpty(sn, who));
                    ln.body = t;
                    out.add(ln);
                }
            }
        } catch (Throwable ignored) {
        }

        // InboxStyle 里的每一行
        try {
            CharSequence[] arr = ex.getCharSequenceArray(android.app.Notification.EXTRA_TEXT_LINES);
            if (arr != null && arr.length > 0) {
                for (CharSequence cs : arr) {
                    String t = s(cs);
                    if (TextUtils.isEmpty(t)) continue;
                    Line ln = new Line();
                    ln.sender = SmsText.sender(who);
                    ln.body = t;
                    out.add(ln);
                }
            }
        } catch (Throwable ignored) {
        }

        if (out.isEmpty()) {
            String body = !TextUtils.isEmpty(big) ? big : text;
            if (!TextUtils.isEmpty(body)) {
                Line ln = new Line();
                ln.sender = SmsText.sender(who);
                ln.body = body;
                out.add(ln);
            }
        }
        return out;
    }

    private static String s(CharSequence cs) {
        return cs == null ? "" : cs.toString().trim();
    }

    private static String firstNonEmpty(String... vs) {
        for (String v : vs) if (!TextUtils.isEmpty(v)) return v;
        return "";
    }

    static boolean looksLikeSmsApp(String pkg) {
        if (pkg == null) return false;
        String p = pkg.toLowerCase();
        if (p.contains("qwen")) return false;
        if (p.equals("com.android.mms")) return true;
        if (p.contains("miui.sms")) return true;
        if (p.contains("messaging")) return true;
        if (p.contains("mms")) return true;
        if (p.contains("sms")) return true;
        if (p.contains("telephony")) return true;
        return false;
    }
}
