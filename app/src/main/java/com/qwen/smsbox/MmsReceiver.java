package com.qwen.smsbox;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

public class MmsReceiver extends BroadcastReceiver {
    public void onReceive(Context ctx, Intent intent) {
        LogX.i(ctx, "mms push: " + intent.getAction());
        Notifier.mms(ctx);
    }
}
