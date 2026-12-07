package com.qwen.smsbox;

import android.content.ContentResolver;
import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.net.Uri;
import android.provider.Telephony;
import android.telephony.SmsManager;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;

public class SmsStore {
    public static final Uri SMS = Uri.parse("content://sms");

    public static class Conv {
        public long threadId;
        public String address = "";
        public String snippet = "";
        public long date;
        public int unread;
    }

    public static class Msg {
        public long id;
        public String address = "";
        public String body = "";
        public long date;
        public int type;
        public int read;
    }

    public static List<Conv> loadConversations(Context ctx) {
        ArrayList<Conv> out = new ArrayList<Conv>();
        LinkedHashMap<Long, Conv> map = new LinkedHashMap<Long, Conv>();
        Cursor c = null;
        try {
            c = ctx.getContentResolver().query(SMS,
                    new String[]{"thread_id", "address", "body", "date", "read", "type"},
                    null, null, "date DESC");
            while (c != null && c.moveToNext()) {
                long tid = c.getLong(0);
                Conv cv = map.get(tid);
                if (cv == null) {
                    cv = new Conv();
                    cv.threadId = tid;
                    cv.address = c.getString(1) == null ? "" : c.getString(1);
                    cv.snippet = c.getString(2) == null ? "" : c.getString(2);
                    cv.date = c.getLong(3);
                    map.put(tid, cv);
                    out.add(cv);
                } else if (cv.address.length() == 0 && c.getString(1) != null) {
                    cv.address = c.getString(1);
                }
                if (c.getInt(4) == 0 && c.getInt(5) == 1) cv.unread++;
            }
        } catch (Throwable t) {
            LogX.e(ctx, "loadConversations", t);
        } finally {
            if (c != null) c.close();
        }
        return out;
    }

    public static List<Msg> loadMessages(Context ctx, long threadId, String address) {
        ArrayList<Msg> out = new ArrayList<Msg>();
        String sel;
        String[] args;
        if (threadId > 0) {
            sel = "thread_id=?";
            args = new String[]{String.valueOf(threadId)};
        } else {
            sel = "address=?";
            args = new String[]{address};
        }
        Cursor c = null;
        try {
            c = ctx.getContentResolver().query(SMS,
                    new String[]{"_id", "address", "body", "date", "type", "read"},
                    sel, args, "date ASC");
            while (c != null && c.moveToNext()) {
                Msg m = new Msg();
                m.id = c.getLong(0);
                m.address = c.getString(1) == null ? "" : c.getString(1);
                m.body = c.getString(2) == null ? "" : c.getString(2);
                m.date = c.getLong(3);
                m.type = c.getInt(4);
                m.read = c.getInt(5);
                out.add(m);
            }
        } catch (Throwable t) {
            LogX.e(ctx, "loadMessages", t);
        } finally {
            if (c != null) c.close();
        }
        return out;
    }

    public static String addressOf(Context ctx, long threadId) {
        Cursor c = null;
        try {
            c = ctx.getContentResolver().query(SMS, new String[]{"address"},
                    "thread_id=?", new String[]{String.valueOf(threadId)}, "date DESC");
            while (c != null && c.moveToNext()) {
                String a = c.getString(0);
                if (a != null && a.length() > 0) return a;
            }
        } catch (Throwable t) {
            LogX.e(ctx, "addressOf", t);
        } finally {
            if (c != null) c.close();
        }
        return "";
    }

    public static long threadIdFor(Context ctx, String address) {
        try {
            return Telephony.Threads.getOrCreateThreadId(ctx, address);
        } catch (Throwable t) {
            LogX.e(ctx, "threadIdFor", t);
            return -1;
        }
    }

    /** 默认短信应用要自己把收到的短信写进数据库，系统不再代劳 */
    public static boolean insertInbox(Context ctx, String address, String body, long date) {
        ContentValues v = new ContentValues();
        v.put("address", address);
        v.put("body", body);
        v.put("date", date);
        v.put("read", 0);
        v.put("seen", 0);
        v.put("type", 1);
        try {
            ContentResolver cr = ctx.getContentResolver();
            cr.insert(SMS, v);
            return true;
        } catch (Throwable t) {
            LogX.e(ctx, "insertInbox", t);
            return false;
        }
    }

    public static void insertSent(Context ctx, String address, String body, long date) {
        ContentValues v = new ContentValues();
        v.put("address", address);
        v.put("body", body);
        v.put("date", date);
        v.put("read", 1);
        v.put("seen", 1);
        v.put("type", 2);
        try {
            ctx.getContentResolver().insert(SMS, v);
        } catch (Throwable t) {
            LogX.e(ctx, "insertSent", t);
        }
    }

    public static void markRead(Context ctx, long threadId) {
        try {
            ContentValues v = new ContentValues();
            v.put("read", 1);
            v.put("seen", 1);
            if (threadId > 0) {
                ctx.getContentResolver().update(SMS, v, "thread_id=? and read=0",
                        new String[]{String.valueOf(threadId)});
            }
        } catch (Throwable t) {
            LogX.e(ctx, "markRead", t);
        }
    }

    public static boolean send(Context ctx, String address, String body) {
        try {
            SmsManager sm = SmsManager.getDefault();
            ArrayList<String> parts = sm.divideMessage(body);
            if (parts != null && parts.size() > 1) {
                sm.sendMultipartTextMessage(address, null, parts, null, null);
            } else {
                sm.sendTextMessage(address, null, body, null, null);
            }
            return true;
        } catch (Throwable t) {
            LogX.e(ctx, "send", t);
            return false;
        }
    }
}
