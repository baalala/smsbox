# 短信转发 v2.0

> 安卓上的短信转发：收到短信就用 QQ 邮箱 SMTP 转到指定邮箱。纯原生、零第三方库、apk 55KB。

只管一件事：把收到的短信（含通知类短信/验证码）用 QQ 邮箱的 SMTP 转到你指定的邮箱。
**不再显示短信**，看短信还是用手机自带的短信程序；打开 app 看到的就是设置页。

## 装完怎么弄（三步）
1. 装 `成品/短信转发.apk`，打开，给短信权限、通知权限。
2. 点「开启通知读取」→ 在系统列表里给「短信转发」打勾。
3. 填三样：QQ 邮箱账号、SMTP 授权码、收件邮箱 → 开启转发 → 保存。点「发测试邮件」验一下。

## 里头怎么做的
- 收短信两条路：`SMS_RECEIVED` 广播（非默认应用也能收）+ 读系统短信应用的通知
  （`SmsNotificationListener`，从 EXTRA_MESSAGES / EXTRA_TEXT_LINES / EXTRA_BIG_TEXT / EXTRA_TEXT 抠正文，
  `SmsText` 过滤「您有 3 条新消息」这类计数行，`LocalStore.has` 按号码+正文+10 分钟去重）。
- 邮件：自己写的迷你 SMTP 客户端（`Mailer`），`smtp.qq.com:465` SSL + `AUTH LOGIN`，
  主题和正文 base64 成 UTF-8。没引 JavaMail。
- 转发走队列（`Forwarder`，SharedPreferences 存 JSON）：发不出去留着重试，最多 3 次，最多堆 50 条；
  重试时机＝下次来短信或下次打开 app。
- 收短信的广播用 `goAsync` + 后台线程，发完等最多 5 秒再 finish。
- 日志：`/sdcard/Android/data/com.qwen.smsbox/files/sms.log`（设置页 → 日志直接看）。

## 已知不做 / 做不了
- 被「强行停止」或清理工具强杀之后，NLS 会解绑，得手动打开一次 app（任何保活都救不了）。
- 系统短信自己的通知得开着，不然通知那条路没有东西可读。
- 彩信只弹个通知，不下载不显示。
- 不读通讯录，只显示号码。
- 只支持 QQ 邮箱这一条 SMTP 通道。
- 界面里还留着 SEND_SMS / RECEIVE_MMS 等权限声明（当年当默认应用时加的），不影响使用。

## 构建
`bash /workspace/源码/smsbox-native/build.sh` → `/workspace/成品/短信转发.apk`（同一个 whale 签名）
v1.8 原样备份在 `源码/smsbox-native.bak-1.8/`。
