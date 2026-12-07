package com.qwen.smsbox;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.provider.Telephony;
import android.telephony.SmsMessage;

/** SMS_DELIVER：默认短信应用收这条；SMS_RECEIVED：还不是默认应用时收这条 */
public class SmsReceiver extends BroadcastReceiver {
    public void onReceive(Context ctx, Intent intent) {
        final Context app = ctx.getApplicationContext();
        final PendingResult pr = goAsync();
        try {
            String action = intent.getAction();
            boolean deliver = Telephony.Sms.Intents.SMS_DELIVER_ACTION.equals(action);
            if (!deliver && Setup.isDefault(app)) {
                pr.finish();
                return; // 已经是默认应用，SMS_DELIVER 会来，别重复
            }
            SmsMessage[] msgs = Telephony.Sms.Intents.getMessagesFromIntent(intent);
            if (msgs == null || msgs.length == 0) {
                pr.finish();
                return;
            }
            String addr = null;
            long ts = 0;
            StringBuilder sb = new StringBuilder();
            for (SmsMessage m : msgs) {
                if (m == null) continue;
                String o = m.getOriginatingAddress();
                if (o != null && o.length() > 0) addr = o;
                String b = m.getMessageBody();
                if (b != null) sb.append(b);
                if (m.getTimestampMillis() > 0) ts = m.getTimestampMillis();
            }
            final String address = (addr == null || addr.length() == 0) ? "未知号码" : addr;
            final String body = sb.toString();
            final long time = ts > 0 ? ts : System.currentTimeMillis();
            LogX.i(app, "sms in from " + address + " via " + (deliver ? "DELIVER" : "RECEIVED"));

            Thread th = new Thread(new Runnable() {
                public void run() {
                    try {
                        long tid = -1;
                        boolean saved = false;
                        if (Setup.isDefault(app)) {
                            saved = SmsStore.insertInbox(app, address, body, time);
                            if (saved) tid = SmsStore.threadIdFor(app, address);
                        }
                        if (!saved) {
                            // 拿不到写库权限时自己存一份，界面照样能看到
                            LocalStore.add(app, address, body, time, "sms");
                        }
                        Notifier.newSms(app, tid, address, body);
                        Forwarder.enqueue(app, address, body, time);
                        Forwarder.waitIdle(5000);
                    } catch (Throwable t) {
                        LogX.e(app, "sms receiver", t);
                    } finally {
                        try {
                            pr.finish();
                        } catch (Throwable ignored) {
                        }
                    }
                }
            }, "sms-in");
            th.start();
        } catch (Throwable t) {
            LogX.e(app, "onReceive", t);
            try {
                pr.finish();
            } catch (Throwable ignored) {
            }
        }
    }
}
