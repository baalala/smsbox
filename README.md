# 短信转发（原「鲸短信」，包名 `com.qwen.smsbox`，v2.0）

> 安卓上的短信转发：收到短信就用 QQ 邮箱 SMTP 转到指定邮箱。纯原生、零第三方库、apk 55KB。
> 下文写于作者自己的工作区，里面出现的 `/workspace/...`、`笔记/...` 是本地路径，仓库里对应不上。

只管一件事：把收到的短信（含通知类短信/验证码）用 QQ 邮箱的 SMTP 转到你指定的邮箱。
**不再显示短信**，看短信还是用手机自带的短信程序；打开 app 看到的就是设置页。

## 装完怎么弄（三步）
1. 装 `成品/短信转发.apk`，打开，给短信权限、通知权限。
2. 点「开启通知读取」→ 在系统列表里给「短信转发」打勾。
3. 填三样：QQ 邮箱账号、SMTP 授权码、收件邮箱 → 开启转发 → 保存。点「发测试邮件」验一下。

**没有第四步。** 不用放行后台、不用设自启动、不用管电池优化、不用装 Termux。

## v2.0 改动（2026-11-11）：先连 IPv4

S6 上两条转发失败（11-09 10000、11-11 106866701000030），日志里一个是 `UnknownHostException`（当时没网），
一个是 `ConnectException ... 240e:97c:2f:3::3 (port 465) ECONNREFUSED`——**运营商给的是 IPv6 出口，
QQ 邮箱那个 IPv6 的 465 是拒连的**，原来那版只连一个地址，失败就整条放弃。

- `Mailer.connectPreferred()`：手动 `getAllByName`，把 IPv4 排前面，逐个试（每个 10 秒超时），全挂了才试 IPv6。
- 建连方式改成 `createSocket(raw, HOST, PORT, true)`，SNI 靠这个自动带上，证书校验走 host 名。
- 失败信息带上"试了几个地址"，下次看日志能一眼分清是没网还是端口不通。
- 顺带：打开 app 时 `Catchup` 补扫照旧，堵在队列里的会补发（那两条就是 09:31 补发成功的）。

## v1.9 改动（2026-11-01）：只留「被系统拉起来」
用户嫌之前那套（静默音频 + 精确闹钟 + Termux 双向看门狗）设定太多、也费电，
决定全砍掉，只留事件驱动。

- 删掉的类：`SmsWatcher`（15 秒轮询前台服务）、`SilentAudio`、`AlarmReceiver`、
  `WakeReceiver`、`BootReceiver`、`TermuxBridge`，以及 `res/raw/silent.wav`。
- Manifest 同步去掉：FOREGROUND_SERVICE / WAKE_LOCK / RECEIVE_BOOT_COMPLETED /
  SCHEDULE_EXACT_ALARM / USE_EXACT_ALARM / REQUEST_IGNORE_BATTERY_OPTIMIZATIONS /
  QUERY_ALL_PACKAGES / com.termux.permission.RUN_COMMAND。
- 现在只剩两个唤醒源，都是系统来敲门：
  1. `SmsReceiver` 收 `SMS_RECEIVED` 广播（普通短信）——静态 receiver，进程不在也会被拉起来。
  2. `SmsNotificationListener` 收系统短信通知（通知类短信/验证码）——系统绑定的 NLS，
     分发通知时系统负责把它唤起。**实测证据：11-01 08:49 在整整 24 小时没有任何守护日志的情况下，
     一条腾讯科技的通知直接把进程叫醒、两秒内转发完成。**
- `onListenerDisconnected()` 里 `requestRebind()`，被系统解绑就求它重新挂上。
- 新增 `Catchup`：不打补丁不行——两条路都漏了的话，**打开 app 这一下**会扫一遍
  `content://sms`，把 `_id` 比上次新的收件箱短信补转出去（用 `LocalStore.has` 去重，不会重复发）。
- 设置页删掉「允许后台运行」按钮，加一行说明；`诊断` 里改成显示「常驻服务：没有」。
- apk 从 75KB 瘦到 55KB。

## 旧的保活路线（v1.5~v1.8，已废弃，留着当历史）
后台保活（静默音频 + 精确闹钟）、Termux 双向看门狗都做出来实测过，但：
- 静默音频顶不住：11-01 09:05 刚 `silent audio on`，两分钟后照样冻死。
- 精确闹钟在深度休眠里会被掐：出现过 6 小时 / 9.5 小时 / 24 小时三段完全没闹钟的空档。
- 看门狗三级联动全靠「自己还醒着」，两边一起睡死就互相救不了。
细节见 `笔记/鲸短信-保活.md`。

## 以前那些要求（留着当历史）
- 原先想当系统默认短信程序（要求一），vivo 和红米都不让设住，v1.4 起作废。
- v1.8：改名「短信转发」、删短信界面、设置页当主页。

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
