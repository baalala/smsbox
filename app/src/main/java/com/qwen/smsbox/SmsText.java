package com.qwen.smsbox;

import java.util.regex.Pattern;

/** 判断一条通知是不是"一条短信"，以及发件人该叫什么 */
public class SmsText {
    private static final Pattern APP_NAME = Pattern.compile(
            "^(短信|信息|短信息|新短信|消息|Messages?|Messaging|短信应用)$");

    private static final Pattern COUNT_ONLY = Pattern.compile(
            "^(\\d+\\s*条(新消息|未读消息|新信息)?|您有\\s*\\d+\\s*条.*)$");

    /** 系统自己的提示（"…正在运行"、"点按即可了解详情"）不是短信，别转 */
    private static final Pattern NOISE = Pattern.compile(
            "(正在运行|点按即可|了解详情|停止应用|正在后台运行|应用信息|已被禁止|通知已关闭)");

    private static final Pattern CODE_WORDS = Pattern.compile(
            "(验证码|动态码|校验码|确认码|激活码|取件码|登录码|安全码|verification code|code)[:：]?\\s*\\d{3,8}",
            Pattern.CASE_INSENSITIVE);

    /** 发件人：优先通讯录名字，其次号码；实在没有就叫「通知类短信」 */
    public static String sender(String raw) {
        String s = raw == null ? "" : raw.trim();
        if (s.length() == 0) return "通知类短信";
        if (APP_NAME.matcher(s).matches()) return "通知类短信";
        if (s.length() > 24) s = s.substring(0, 24);
        return s;
    }

    public static boolean accept(String sender, String body) {
        if (body == null) return false;
        String b = body.trim();
        if (b.length() < 3) return false;
        if (NOISE.matcher(b).find()) return false;
        if (sender != null && NOISE.matcher(sender).find()) return false;
        if (COUNT_ONLY.matcher(b).matches()) return false;
        if (b.contains("条新消息") && b.length() < 20) return false;
        return true;
    }

    /** 短信数据库里 3 分钟内有没有同样内容的（广播先入库的那种） */
    public static boolean seenInDb(android.content.Context c, String body, long date) {
        android.database.Cursor cur = null;
        try {
            cur = c.getContentResolver().query(
                    android.provider.Telephony.Sms.CONTENT_URI,
                    new String[]{"body", "date"},
                    "date>?", new String[]{String.valueOf(date - 180000L)}, "date DESC");
            while (cur != null && cur.moveToNext()) {
                if (body.equals(cur.getString(0))) return true;
            }
        } catch (Throwable ignored) {
        } finally {
            if (cur != null) cur.close();
        }
        return false;
    }

    public static boolean looksLikeCode(String body) {
        return body != null && CODE_WORDS.matcher(body).find();
    }

    /** 日志里别把验证码整条打出来 */
    public static String mask(String body) {
        if (body == null) return "";
        String b = body.replaceAll("\\d{4,8}", "***");
        return b.length() > 40 ? b.substring(0, 40) + "…" : b;
    }
}
