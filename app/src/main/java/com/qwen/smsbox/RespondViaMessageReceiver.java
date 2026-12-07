package com.qwen.smsbox;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.telephony.SmsManager;

/** 来电界面「用短信回复」：系统把要说的话塞在 EXTRA_TEXT 里 */
public class RespondViaMessageReceiver extends BroadcastReceiver {
    public void onReceive(Context ctx, Intent intent) {
        try {
            Uri data = intent.getData();
            String addr = data == null ? "" : data.getSchemeSpecificPart();
            String text = intent.getStringExtra(Intent.EXTRA_TEXT);
            if (text == null) text = intent.getStringExtra("android.intent.extra.TEXT");
            LogX.i(ctx, "respondViaMessage " + addr);
            if (addr == null || addr.length() == 0 || text == null || text.length() == 0) return;
            SmsManager.getDefault().sendTextMessage(addr, null, text, null, null);
            SmsStore.insertSent(ctx, addr, text, System.currentTimeMillis());
        } catch (Throwable t) {
            LogX.e(ctx, "respondViaMessage", t);
        }
    }
}
