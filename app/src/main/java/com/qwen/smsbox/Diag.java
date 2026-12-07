package com.qwen.smsbox;

import android.content.Context;
import android.os.Build;

/**
 * 自检：权限、通知读取、存了多少、待转发多少。
 * 不再显示短信之后，出问题基本都在这几项里查。
 */
public class Diag {

    public static String capabilityReport(Context c) {
        StringBuilder sb = new StringBuilder();
        sb.append("安卓 ").append(Build.VERSION.RELEASE)
                .append("（API ").append(Build.VERSION.SDK_INT).append("）\n");
        sb.append("机型：").append(Build.MANUFACTURER).append(' ').append(Build.MODEL).append('\n');

        sb.append("\n【权限】\n");
        sb.append("读取短信 READ_SMS：").append(perm(c, "android.permission.READ_SMS")).append('\n');
        sb.append("接收短信 RECEIVE_SMS：").append(perm(c, "android.permission.RECEIVE_SMS")).append('\n');
        sb.append("发送短信 SEND_SMS：").append(perm(c, "android.permission.SEND_SMS")).append('\n');
        sb.append("接收彩信 RECEIVE_MMS：").append(perm(c, "android.permission.RECEIVE_MMS")).append('\n');
        if (Build.VERSION.SDK_INT >= 33) {
            sb.append("通知：").append(perm(c, "android.permission.POST_NOTIFICATIONS")).append('\n');
        }

        sb.append("\n【收短信的路子】\n");
        sb.append("通知使用权：").append(SmsNotificationListener.enabled(c)
                ? "已开启" : "没开（小米的通知类短信/验证码要靠它）").append('\n');
        sb.append("短信广播：").append(perm(c, "android.permission.RECEIVE_SMS")).append("（普通短信靠它）\n");
        sb.append("常驻服务：没有（v1.9 起不轮询、不闹钟、不看门狗，来短信才被系统拉起来）\n");

        int noteN = 0, smsN = 0;
        for (LocalStore.Item it : LocalStore.all(c)) {
            if ("note".equals(it.src)) noteN++;
            else smsN++;
        }
        sb.append("本地缓存：广播收到 ").append(smsN).append(" 条，通知抓到 ").append(noteN).append(" 条\n");

        sb.append("\n【数据】\n");
        int n = -1;
        long last = 0;
        try {
            java.util.List<SmsStore.Conv> list = SmsStore.loadConversations(c);
            n = list.size();
            for (SmsStore.Conv cv : list) if (cv.date > last) last = cv.date;
        } catch (Throwable ignored) {
        }
        sb.append("数据库里会话数：").append(n).append('\n');
        sb.append("数据库最新一条：").append(last > 0 ? Ui.full(last) : "无").append('\n');
        sb.append("本地缓存条数：").append(LocalStore.all(c).size()).append('\n');
        sb.append("待转发：").append(Forwarder.pending(c)).append('\n');
        sb.append("邮箱配置：").append(Prefs.configured(c) ? "已配好" : "没配好").append('\n');
        sb.append("转发状态：").append(Prefs.status(c)).append('\n');
        return sb.toString();
    }

    private static String perm(Context c, String p) {
        try {
            return c.checkSelfPermission(p) == android.content.pm.PackageManager.PERMISSION_GRANTED
                    ? "已允许" : "没给";
        } catch (Throwable t) {
            return "问不到";
        }
    }
}
