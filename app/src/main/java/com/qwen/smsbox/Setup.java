package com.qwen.smsbox;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.provider.Settings;
import android.provider.Telephony;

public class Setup {
    public static final int REQ_ROLE = 1001;

    /**
     * 小米 HyperOS 的怪癖：ROLE_SMS 已经给过来了、SMS_DELIVER 也真的能收到，
     * 但 Telephony.Sms.getDefaultSmsPackage() 返回 null。
     * 只看那个接口会一直以为自己不是默认应用 → 不敢写库。所以两个都看。
     */
    public static boolean isDefault(Context c) {
        if (holdsRole(c)) return true;
        try {
            String p = Telephony.Sms.getDefaultSmsPackage(c);
            return c.getPackageName().equals(p);
        } catch (Throwable t) {
            return false;
        }
    }

    public static boolean holdsRole(Context c) {
        if (Build.VERSION.SDK_INT < 29) return false;
        try {
            android.app.role.RoleManager rm =
                    (android.app.role.RoleManager) c.getSystemService(Context.ROLE_SERVICE);
            return rm != null && rm.isRoleHeld(android.app.role.RoleManager.ROLE_SMS);
        } catch (Throwable t) {
            return false;
        }
    }

    /** 申请成为默认短信应用：29+ 走角色管理器，老的走系统对话框 */
    public static void requestDefault(Activity a) {
        try {
            if (Build.VERSION.SDK_INT >= 29 && Role29.request(a)) return;
            Intent i = new Intent(Telephony.Sms.Intents.ACTION_CHANGE_DEFAULT);
            i.putExtra(Telephony.Sms.Intents.EXTRA_PACKAGE_NAME, a.getPackageName());
            a.startActivityForResult(i, REQ_ROLE);
        } catch (Throwable t) {
            LogX.e(a, "requestDefault", t);
            openDefaultAppSettings(a);
        }
    }

    /** 打开「通知使用权」列表，让用户给本 app 打勾 */
    public static void openNotificationAccess(Activity a) {
        try {
            Intent i = new Intent("android.settings.ACTION_NOTIFICATION_LISTENER_SETTINGS");
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            a.startActivity(i);
            return;
        } catch (Throwable ignored) {
        }
        try {
            Intent i = new Intent(Settings.ACTION_SETTINGS);
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            a.startActivity(i);
        } catch (Throwable t) {
            LogX.e(a, "openNotificationAccess", t);
        }
    }

    /** ROM 自己那套：打开「默认应用」设置页让用户手动选 */
    public static void openDefaultAppSettings(Activity a) {
        try {
            Intent i = new Intent(Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS);
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            a.startActivity(i);
            return;
        } catch (Throwable ignored) {
        }
        try {
            Intent i = new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.fromParts("package", a.getPackageName(), null));
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            a.startActivity(i);
        } catch (Throwable t) {
            LogX.e(a, "openSettings", t);
        }
    }

    /** 单独放一层：老系统上根本不会加载到 RoleManager 这个类 */
    private static class Role29 {
        static boolean request(Activity a) {
            try {
                android.app.role.RoleManager rm =
                        (android.app.role.RoleManager) a.getSystemService(Context.ROLE_SERVICE);
                if (rm == null) return false;
                if (!rm.isRoleAvailable(android.app.role.RoleManager.ROLE_SMS)) {
                    LogX.i(a, "ROLE_SMS 不可用，改开系统默认应用设置页");
                    openDefaultAppSettings(a);
                    return true;
                }
                if (rm.isRoleHeld(android.app.role.RoleManager.ROLE_SMS)) return true;
                a.startActivityForResult(
                        rm.createRequestRoleIntent(android.app.role.RoleManager.ROLE_SMS), REQ_ROLE);
                return true;
            } catch (Throwable t) {
                LogX.e(a, "role", t);
                return false;
            }
        }
    }
}
