package com.qwen.smsbox;

import android.app.Service;
import android.content.Intent;
import android.net.Uri;
import android.os.IBinder;
import android.telephony.SmsManager;

/**
 * 系统判定「能不能当默认短信应用」时要找的这个东西：
 * 来电界面「用短信回复」（HeadlessSmsSendService 是 AOSP/第三方短信应用的标准写法）。
 */
public class HeadlessSmsSendService extends Service {
    public IBinder onBind(Intent intent) {
        handle(intent);
        return null;
    }

    public int onStartCommand(Intent intent, int flags, int startId) {
        handle(intent);
        stopSelf(startId);
        return START_NOT_STICKY;
    }

    private void handle(Intent intent) {
        try {
            if (intent == null) return;
            Uri data = intent.getData();
            String addr = data == null ? "" : data.getSchemeSpecificPart();
            String text = intent.getStringExtra(Intent.EXTRA_TEXT);
            LogX.i(this, "headless respond " + addr);
            if (addr == null || addr.length() == 0 || text == null || text.length() == 0) return;
            SmsManager.getDefault().sendTextMessage(addr, null, text, null, null);
            SmsStore.insertSent(this, addr, text, System.currentTimeMillis());
        } catch (Throwable t) {
            LogX.e(this, "headless", t);
        }
    }
}
