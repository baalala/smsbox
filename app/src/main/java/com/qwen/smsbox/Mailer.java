package com.qwen.smsbox;

import android.util.Base64;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.Locale;

import javax.net.ssl.SNIHostName;
import javax.net.ssl.SSLParameters;
import javax.net.ssl.SSLSocket;
import javax.net.ssl.SSLSocketFactory;

/** 最小 SMTP 客户端：QQ 邮箱 smtp.qq.com:465（SSL），账号 + 授权码登录 */
public class Mailer {
    public static final String HOST = "smtp.qq.com";
    public static final int PORT = 465;

    public static void send(String user, String pass, String to, String subject, String body)
            throws IOException {
        String u = user.trim();
        String p = pass.trim();
        String r = to.trim();
        SSLSocket sock = null;
        try {
            SSLSocketFactory f = (SSLSocketFactory) SSLSocketFactory.getDefault();
            sock = connectPreferred(f);
            sock.setSoTimeout(30000);
            try {
                SSLParameters params = sock.getSSLParameters();
                params.setServerNames(java.util.Collections.singletonList(new SNIHostName(HOST)));
                sock.setSSLParameters(params);
            } catch (Throwable ignored) {
            }
            sock.startHandshake();

            BufferedReader in = new BufferedReader(new InputStreamReader(sock.getInputStream(), "UTF-8"));
            BufferedWriter out = new BufferedWriter(new OutputStreamWriter(sock.getOutputStream(), "UTF-8"));

            read(in, "220");
            cmd(in, out, "EHLO smsbox", "250");
            cmd(in, out, "AUTH LOGIN", "334");
            cmd(in, out, b64(u), "334");
            cmd(in, out, b64(p), "235");
            cmd(in, out, "MAIL FROM:<" + u + ">", "250");
            cmd(in, out, "RCPT TO:<" + r + ">", "250");
            cmd(in, out, "DATA", "354");
            out.write(buildMessage(u, r, subject, body));
            out.write("\r\n.\r\n");
            out.flush();
            read(in, "250");
            try {
                cmd(in, out, "QUIT", "221");
            } catch (Throwable ignored) {
            }
        } catch (IOException e) {
            throw e;
        } catch (Throwable t) {
            throw new IOException("连接失败：" + t);
        } finally {
            try {
                if (sock != null) sock.close();
            } catch (Throwable ignored) {
            }
        }
    }

    private static String cmd(BufferedReader in, BufferedWriter out, String line, String code)
            throws IOException {
        out.write(line);
        out.write("\r\n");
        out.flush();
        return read(in, code);
    }

    /** 优先 IPv4：有些运营商网络 IPv6 到 smtp.qq.com:465 是拒连的，先走 v4，全挂了再试 v6 */
    private static SSLSocket connectPreferred(SSLSocketFactory f) throws IOException {
        InetAddress[] all = InetAddress.getAllByName(HOST);
        ArrayList<InetAddress> v4 = new ArrayList<InetAddress>();
        ArrayList<InetAddress> v6 = new ArrayList<InetAddress>();
        for (InetAddress a : all) {
            if (a instanceof Inet4Address) v4.add(a);
            else v6.add(a);
        }
        ArrayList<InetAddress> order = new ArrayList<InetAddress>();
        order.addAll(v4);
        order.addAll(v6);
        if (order.isEmpty()) throw new IOException("解析不到 " + HOST);
        IOException last = null;
        for (InetAddress a : order) {
            Socket raw = new Socket();
            try {
                raw.connect(new InetSocketAddress(a, PORT), 10000);
                raw.setTcpNoDelay(true);
                return (SSLSocket) f.createSocket(raw, HOST, PORT, true);
            } catch (IOException e) {
                last = e;
                try {
                    raw.close();
                } catch (Throwable ignored) {
                }
            }
        }
        throw new IOException("连不上 " + HOST + ":" + PORT + "（" + order.size() + " 个地址都试过）："
                + (last == null ? "未知" : last.getMessage()));
    }

    /** 读回复，多行回复要吃到最后一行，不然下一步会错位 */
    private static String read(BufferedReader in, String code) throws IOException {
        String last = null;
        for (int i = 0; i < 50; i++) {
            String line = in.readLine();
            if (line == null) throw new IOException("服务器断开了连接");
            last = line;
            if (line.length() >= 4 && line.charAt(3) == '-') continue;
            break;
        }
        if (last == null) throw new IOException("没有回复");
        if (!last.startsWith(code)) {
            throw new IOException(friendly(last));
        }
        return last;
    }

    private static String friendly(String line) {
        String code = line.length() >= 3 ? line.substring(0, 3) : line;
        if ("535".equals(code) || "530".equals(code)) return "登录失败（535），授权码不对或没开 SMTP：" + line;
        if ("550".equals(code)) return "被服务器拒绝（550）：" + line;
        if ("554".equals(code)) return "被判定为垃圾邮件（554）：" + line;
        return line;
    }

    private static String buildMessage(String from, String to, String subject, String body)
            throws IOException {
        StringBuilder sb = new StringBuilder();
        sb.append("From: ").append(enc("短信转发")).append(" <").append(from).append(">\r\n");
        sb.append("To: <").append(to).append(">\r\n");
        sb.append("Subject: ").append(enc(subject)).append("\r\n");
        sb.append("Date: ").append(rfc822(System.currentTimeMillis())).append("\r\n");
        sb.append("MIME-Version: 1.0\r\n");
        sb.append("Content-Type: text/plain; charset=UTF-8\r\n");
        sb.append("Content-Transfer-Encoding: base64\r\n");
        sb.append("\r\n");
        sb.append(wrap(b64(body), 76));
        return sb.toString();
    }

    private static String rfc822(long t) {
        return new SimpleDateFormat("EEE, d MMM yyyy HH:mm:ss Z", Locale.US).format(new Date(t));
    }

    private static String enc(String s) {
        return "=?UTF-8?B?" + b64(s) + "?=";
    }

    private static String b64(String s) {
        try {
            return Base64.encodeToString(s.getBytes("UTF-8"), Base64.NO_WRAP);
        } catch (Exception e) {
            return Base64.encodeToString(s.getBytes(), Base64.NO_WRAP);
        }
    }

    private static String wrap(String s, int width) {
        StringBuilder sb = new StringBuilder();
        int i = 0;
        while (i < s.length()) {
            int end = Math.min(i + width, s.length());
            sb.append(s, i, end).append("\r\n");
            i = end;
        }
        return sb.toString();
    }

    /** 设置页点测试时用 */
    public static String trySend(String user, String pass, String to) {
        try {
            ArrayList<String> lines = new ArrayList<String>();
            send(user, pass, to, "短信转发 · 测试邮件",
                    "这是一封测试邮件，收到就说明转发通道通了。\n\n" + Ui.full(System.currentTimeMillis()));
            return null;
        } catch (Throwable t) {
            return t.getMessage();
        }
    }
}
