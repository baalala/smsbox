package com.qwen.smsbox;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.InputType;
import android.view.View;
import android.widget.EditText;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.util.ArrayList;

/**
 * 短信转发 —— 唯一一个界面，就是设置页。
 * 这里不再显示短信：看短信还是用手机自带的短信程序，本 app 只管收下来往邮箱里转。
 */
public class MainActivity extends Activity {
    private Switch sw;
    private EditText email;
    private EditText auth;
    private EditText to;
    private TextView status;
    private final Handler ui = new Handler(Looper.getMainLooper());

    protected void onCreate(Bundle b) {
        super.onCreate(b);
        setContentView(R.layout.activity_main);
        LogX.i(this, "app start, sdk=" + Build.VERSION.SDK_INT);

        sw = (Switch) findViewById(R.id.sw_forward);
        email = (EditText) findViewById(R.id.field_email);
        auth = (EditText) findViewById(R.id.field_auth);
        to = (EditText) findViewById(R.id.field_to);
        status = (TextView) findViewById(R.id.status);

        email.setText(Prefs.email(this));
        auth.setText(Prefs.auth(this));
        to.setText(Prefs.to(this));
        sw.setChecked(Prefs.forwardEnabled(this));
        auth.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);

        findViewById(R.id.btn_save).setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                save();
                Toast.makeText(MainActivity.this, "已保存", Toast.LENGTH_SHORT).show();
            }
        });

        findViewById(R.id.btn_test).setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                test();
            }
        });

        findViewById(R.id.btn_diag).setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                showText("诊断", Diag.capabilityReport(MainActivity.this));
            }
        });

        findViewById(R.id.btn_log).setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                showText("日志", tailLog());
            }
        });

        findViewById(R.id.btn_note).setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                Setup.openNotificationAccess(MainActivity.this);
            }
        });

        askPermissions(false);
        rebindListener();
        // 打开 app 这一下顺手补一次漏（平时不跑任何常驻服务）
        Catchup.scanAsync(this);
    }

    /** 通知监听服务被杀过就再叫醒它 */
    private void rebindListener() {
        try {
            if (SmsNotificationListener.enabled(this)) {
                android.service.notification.NotificationListenerService.requestRebind(
                        new android.content.ComponentName(this, SmsNotificationListener.class));
            }
        } catch (Throwable t) {
            LogX.e(this, "rebind", t);
        }
    }

    protected void onResume() {
        super.onResume();
        refreshStatus();
        ((TextView) findViewById(R.id.btn_note)).setText(
                SmsNotificationListener.enabled(this) ? "✅ 通知读取已开启" : "开启通知读取");
        Forwarder.kick(this);
    }

    private boolean hasSmsPermissions() {
        return checkSelfPermission(Manifest.permission.READ_SMS) == PackageManager.PERMISSION_GRANTED
                && checkSelfPermission(Manifest.permission.RECEIVE_SMS) == PackageManager.PERMISSION_GRANTED;
    }

    private void askPermissions(boolean again) {
        ArrayList<String> need = new ArrayList<String>();
        String[] ps = new String[]{
                Manifest.permission.READ_SMS,
                Manifest.permission.RECEIVE_SMS,
                Manifest.permission.SEND_SMS,
                Manifest.permission.RECEIVE_MMS
        };
        for (String p : ps) {
            if (checkSelfPermission(p) != PackageManager.PERMISSION_GRANTED) need.add(p);
        }
        if (Build.VERSION.SDK_INT >= 33
                && checkSelfPermission("android.permission.POST_NOTIFICATIONS") != PackageManager.PERMISSION_GRANTED) {
            need.add("android.permission.POST_NOTIFICATIONS");
        }
        if (!need.isEmpty()) {
            requestPermissions(need.toArray(new String[0]), again ? 12 : 11);
        }
    }

    public void onRequestPermissionsResult(int code, String[] perms, int[] res) {
        super.onRequestPermissionsResult(code, perms, res);
        refreshStatus();
    }

    private void save() {
        Prefs.saveMail(this, email.getText().toString().trim(),
                auth.getText().toString().trim(), to.getText().toString().trim());
        Prefs.setForwardEnabled(this, sw.isChecked());
        refreshStatus();
    }

    private void test() {
        save();
        final String e = Prefs.email(this);
        final String a = Prefs.auth(this);
        final String t = Prefs.to(this);
        if (e.length() == 0 || a.length() == 0 || t.length() == 0) {
            Toast.makeText(this, "三个空都要填", Toast.LENGTH_SHORT).show();
            return;
        }
        status.setText("正在发测试邮件…");
        new Thread(new Runnable() {
            public void run() {
                final String err = Mailer.trySend(e, a, t);
                ui.post(new Runnable() {
                    public void run() {
                        if (err == null) {
                            Prefs.setStatus(MainActivity.this,
                                    "✅ 测试邮件发出去了 · " + Ui.hm(System.currentTimeMillis()));
                        } else {
                            Prefs.setStatus(MainActivity.this, "❌ " + err);
                        }
                        refreshStatus();
                    }
                });
            }
        }).start();
    }

    private void refreshStatus() {
        StringBuilder sb = new StringBuilder();
        String s = Prefs.status(this);
        sb.append(s.length() > 0 ? s : "还没有转过短信");
        sb.append("\n待转发：").append(Forwarder.pending(this)).append(" 条");
        sb.append("\n转发方式：").append("短信广播 + 系统短信通知");
        status.setText(sb.toString());
    }

    private void showText(String title, String body) {
        try {
            new AlertDialog.Builder(this)
                    .setTitle(title)
                    .setMessage(body)
                    .setPositiveButton("关闭", null)
                    .show();
        } catch (Throwable t) {
            Toast.makeText(this, body, Toast.LENGTH_LONG).show();
        }
    }

    private String tailLog() {
        try {
            File f = LogX.file(this);
            if (f == null || !f.exists()) return "还没有日志";
            FileInputStream in = new FileInputStream(f);
            ByteArrayOutputStream bos = new ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) > 0) bos.write(buf, 0, n);
            in.close();
            String all = new String(bos.toByteArray(), "UTF-8");
            if (all.length() > 12000) all = "…\n" + all.substring(all.length() - 12000);
            return all.length() == 0 ? "日志是空的" : all;
        } catch (Throwable t) {
            return "读日志失败：" + t;
        }
    }
}
