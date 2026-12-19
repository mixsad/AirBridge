# AirBridge

把安卓备用机上的**短信 / 验证码 / App 通知 / 来电**，转发到你的 iPhone，或者另一台安卓。

![license](https://img.shields.io/badge/license-PolyForm%20Noncommercial%201.0.0-blue)
![platform](https://img.shields.io/badge/Android-8.0%2B-3DDC84)
![version](https://img.shields.io/badge/version-0.10.0-lightgrey)

<p align="center">
  <a href="https://37pgbq8yp7qr4h7a8xa.traesite.cn/#video">
    <img src="docs/media/demo-preview.gif" width="340" alt="AirBridge 30 秒演示视频预览">
  </a>
</p>
<p align="center">
  <a href="https://37pgbq8yp7qr4h7a8xa.traesite.cn/#video"><b>▶ 看 30 秒完整演示</b></a>
  &nbsp;·&nbsp;
  <a href="https://github.com/mixsad/AirBridge/raw/main/docs/media/airbridge-demo.mp4">下载 MP4</a>
</p>

<p align="center">
  <img src="docs/images/guide.jpg" width="30%" alt="引导页">
  <img src="docs/images/home.jpg" width="30%" alt="状态页">
  <img src="docs/images/channels.jpg" width="30%" alt="通道页">
</p>

## 为什么做这个

很多人日常生活里有两台手机，甚至两台以上：一台主力，一台备用、一台工作用、或者插着另一张卡。
但不可能时时刻刻把两三部沉甸甸的手机都揣在身上。主力机是 iPhone 的人，
安卓备用机往往被扔在抽屉里、车里或者家里。

所以就做了这个 App：安卓备用机留在有电有网的地方，它收到的短信、验证码、通知和来电，
由它转发到你的 iPhone 上。人只带 iPhone 出门，也不会漏掉信息。

- **电话**：使用运营商呼叫转移，在运营商网络侧完成，**安卓机关机也能转**。
- **短信 / 通知 / 来电提醒**：App 采集后推送到 iPhone，或者另一台安卓。
- **iPhone 侧不装任何定制 App**：用 Bark（验证码自动进剪贴板）或邮箱（iOS 17+ 自动填充）就能收。
- **安卓接收端也不装别的**：同一个 APK 打开「接收」页，内置 ntfy 直接收。

## 功能

- **短信转发**：多卡、长短信拼接、自动识别验证码。
- **App 通知转发**：黑名单 / 白名单、关键词过滤、免打扰时段。
- **来电与未接来电提醒**。
- **8 个发送通道**：Bark、飞书、企业微信、钉钉、Telegram、ntfy、邮箱、自定义 Webhook。
- **安卓 → 安卓**：接收端装同一个 APK，在「接收」页填同一个 ntfy 主题就能收消息，
  不用再单独装 ntfy 客户端；引导页可以直接选「这台手机只做接收端」跳过短信和电话权限。
- **运营商呼叫转移**：开通 / 查询 / 关闭，支持无条件与无应答，可定时自动开关。
  「关闭」会依次取消四项转移（无条件 / 无应答 / 遇忙 / 不可及）。
- **暂停转发**：一键停掉所有外发，采集和队列保留，恢复后补发。
- **一键关闭监听**：状态页点「关闭监听」直接停掉前台服务，常驻通知消失、不再读取短信 / 通知 / 来电；
  点「开启监听」恢复，重启 App 或手机后保持关闭。
- **失败重试、断网补发、转发日志**，发不出去时手机会弹通知告诉你。
- **首次打开有 7 步引导**，每一步只放当前要做的事；之后状态页会一直提示「下一步」。
- **隐藏后台**：开启后 App 不出现在最近任务列表，随手「一键清理后台」时不会误删；
  随时可从桌面图标重新打开，重启后也保持。
- **完整内容与链接**：收到的消息和发送日志都可以点开查看全文，正文里的链接可直接跳转浏览器；
  安卓接收端点通知直达对应消息详情，iPhone 上的长通知则通过 Bark 跳转只读详情页查看全文（内容只在链接片段里本地解码，不上传服务器）。
- **局域网传文件**：两台手机连在同一个 Wi-Fi 时，打开「传输」页即可双向互传照片、视频和文件；
  iPhone 用 Safari 扫地址输入配对码就能用，不用装新 App，也不经过任何服务器，关闭传输后连接立即失效。
- **设置页**：应用内检查更新并直接下载安装（可见进度，校验签名）、历史更新日志（最近三个版本）、浅色 / 深色 / 跟随系统、隐藏后台、作者与许可、期望功能反馈。
- 安静的信标界面：浅灰纸面、墨黑大字和单一钴蓝强调色；状态页信标随监听状态扩散，浅色 / 深色都适配。

## 支持的通道

| 通道 | 适合谁 | 备注 |
|---|---|---|
| **Bark** | iPhone 用户，推荐 | 免费、可自建服务端，验证码自动复制到剪贴板 |
| **邮箱** | 想用系统级自动填充 | iOS 17+ 会在键盘上方直接给出验证码 |
| **飞书 / 企业微信 / 钉钉** | 已经在用的人 | 群自定义机器人 Webhook |
| **Telegram** | 能访问 Telegram 的人 | 需要 Bot Token 和 chat id |
| **ntfy** | 想自建、或不想用第三方推送 | 主题名等于密码，起个猜不到的；安卓接收端用 AirBridge 自带的接收模式 |
| **自定义 Webhook** | 要接自己的服务 | POST JSON，支持 HMAC-SHA256 签名 |

每个通道在 App 里都有**分步配置说明和官方文档链接**，不是丢给你一个空表单。

## 快速开始

### 1. 装到安卓手机

从 [Releases](https://github.com/mixsad/AirBridge/releases) 下载 APK，或自己构建：

```bash
bash scripts/build.sh        # 产物：dist/AirBridge-debug.apk
```

安装前需要在手机上允许「安装未知来源应用」。

### 2. 跟着引导走完

打开 App，7 步引导依次是：欢迎 → 基础权限 → 通知使用权 → 后台放行 → 推送通道 → 呼叫转移 → 完成。
大约 3 分钟，期间会发一条测试推送确认 iPhone 能收到。

### 3. 配一个接收端

- **Bark**（推荐）：iPhone 从 App Store 装 Bark，打开后首页那串字符就是 Device Key，粘进 App。
- **邮箱**：开 SMTP 拿授权码，收件人填 iPhone 上登录的邮箱。

### 4. 安卓当接收端（可选）

接收端也是安卓时，不需要另装 App：

1. 接收端装同一个 AirBridge，首次打开点引导页的「这台手机只做接收端」。
2. 发送端「通道」里启用 ntfy，记下服务器和主题。
3. 接收端「接收」页填同样的服务器和主题，打开接收模式。
4. 接收端同样要做后台放行：自启动、电池优化「无限制」、设置里打开「隐藏后台」（或最近任务加锁）。

收到消息会弹本地通知，识别出验证码时通知上带「复制验证码」按钮。
注意：转发到接收端的是一条通知，不会变成系统短信。

### 5. 局域网传文件（可选）

两台手机连在同一个 Wi-Fi 时，可以互相传照片、视频和文件：

1. 备用机打开 AirBridge 底部「传输」页，点「开启局域网传输」，记下页面上的地址和 6 位配对码。
2. iPhone 用 Safari 打开这个地址，输入配对码连接（不需要安装 App）。
3. iPhone 页面选文件即可上传到备用机，自动保存到「下载 / AirBridge」；备用机在「传输」页点「选择文件」共享文件后，iPhone 页面点一下即可下载。

只走局域网，不经过任何服务器；关闭备用机上的「传输」后地址立即失效。传输时请让 iPhone 的 Safari 保持在前台。

## 使用两台手机做适配测试

| | 小米 15 Ultra | 荣耀 8x |
|---|---|---|
| 系统 | HyperOS / Android 15 | EMUI / Android 8–10 |
| 必做放行 | 自启动 + 省电策略改「无限制」 | 应用启动管理放行 + 锁屏清理白名单 |
| 呼叫转移 | 支持，USSD 被拒会自动退回拨号盘 | 同左 |

**锁屏后不转发？** 九成是后台被系统掐了，按这三项放行：

1. 状态页点电池优化的「设置」，在系统弹框里允许。
2. 自启动 / 启动管理里允许 AirBridge。
3. 打开设置页的「隐藏后台」（或最近任务里锁定这个 App）：小米下拉卡片锁定，荣耀长按卡片锁定。

放行后锁屏放着也能转发。发不出去时手机会弹「有 N 条消息没发出去」，点进去看原因。

## 设置与反馈

状态页右上角的齿轮进入设置：

- **检查更新**：读 GitHub 最新 Release 并比较版本，有新版本显示更新摘要并跳转官网下载；
  连不上 GitHub 时给手动打开官网下载页的链接。
- **外观**：跟随系统 / 浅色 / 深色，切换即时生效。
- **后台**：隐藏后台（从最近任务列表隐藏，防止一键清理误删）。
- **作者**：GitHub 主页、源码仓库、问题反馈。
- **许可与隐私**：PolyForm Noncommercial 1.0.0 与隐私承诺。
- **期望功能 / 定制 App**：填完一键发送，作者 iPhone 上的 Bark 会收到推送；
  每小时最多 2 条、24 小时最多 4 条；反馈服务未配置时自动回退到邮件 App。

反馈走一个国内可达的 Node.js 中转（[feedback-relay/](feedback-relay/)），再由中转直连 Bark。
Bark 的 Device Key 只存在部署环境变量里，不会打进 APK。
[feedback-worker/](feedback-worker/) 是 Cloudflare 版本，`workers.dev` 在国内不可达，仅作备选。

## 项目结构

```
airbridge/
├── app/                 安卓工程（Kotlin + Jetpack Compose）
│   └── src/main/kotlin/com/airbridge/relay/
│       ├── collect/     采集：短信、通知、来电
│       ├── core/        规则引擎、去重、队列
│       ├── send/        发送通道（每个通道自带配置教学）
│       ├── receive/     接收端：ntfy WebSocket、本地通知、复制验证码
│       ├── update/      检查更新：GitHub Release + 版本比较
│       ├── feedback/    期望功能反馈：Worker 中转 + 邮件退路
│       ├── work/        WorkManager 兜底任务
│       ├── service/     前台服务、开机自启
│       ├── telephony/   呼叫转移
│       ├── ui/          界面（含设置页、主题模式）
│       ├── data/        Room 数据库、设置仓库
│       └── util/        权限与设置页跳转
├── feedback-relay/      反馈中转：Node.js（国内可达），直连 Bark
├── feedback-worker/     反馈中转备选：Cloudflare Worker + Bark
├── docs/                文档与截图
├── scripts/             env.sh（挂工具链）、build.sh（一键构建）
├── gradle/              版本目录与 wrapper
└── dist/                构建产物，已 gitignore
```

构建工具链（JDK 17 / Android SDK / Gradle）不在本仓库里，`scripts/env.sh` 会按
`AIR_TOOLS_ANDROID` 环境变量找；找不到时沿用系统已有的 `JAVA_HOME` / `ANDROID_HOME`。
没有 `local.properties`，换机器不用改文件。

## 文档

| 文档 | 内容 |
|---|---|
| [docs/usage.md](docs/usage.md) | 安装、权限与厂商放行、通道配置、呼叫转移、验证清单、排障 |
| [docs/architecture.md](docs/architecture.md) | 模块划分、数据流、关键决策、安全与隐私 |
| [CHANGELOG.md](CHANGELOG.md) | 版本记录 |

## 隐私

- 采集、过滤、排队都在本机完成，**没有自建服务器、没有账号体系**。
- 转发内容会经过你选的通道（Bark 官方服务器 / 飞书 / 企业微信 / 钉钉 / Telegram / ntfy / 你的邮箱），
  这些第三方能看到内容，敏感场景建议自建 Bark 服务端或用自己的 Webhook。
- 通道密钥以明文存在本机的 SharedPreferences 里，这是已知弱点，后续计划换加密存储。
- 设备不 root，App 不读取其他 App 的数据，只用系统公开的通知使用权。

## 许可

本项目采用 **[PolyForm Noncommercial License 1.0.0](LICENSE)**，简单说：

| | |
|---|---|
| ✅ 可以 | 自己用、改、fork、分享给别人，个人学习 / 研究 / 兴趣项目都算 |
| ✅ 可以 | 学校、慈善机构、公益组织、政府机构等非商业组织使用 |
| ❌ 不可以 | 任何商业目的：卖、卖基于它的服务、放进商业产品、公司内部业务使用 |
| 📌 要求 | 分发时保留许可文本和 `Required Notice` 那行版权信息 |

**想商用请联系作者获取单独授权。**

以上为中文摘要，以 [LICENSE](LICENSE) 的英文原文为准。

## 免责声明

- 本软件按「现状」提供，不附带任何担保。转发失败、延迟、漏发导致的任何后果由使用者自行承担。
- 呼叫转移会在运营商侧产生通话费用，计费规则以你的套餐为准。
- 请遵守当地法律与运营商条款，不要用它做任何侵犯他人隐私或违法的事情。
- 采集他人短信 / 通话属于违法行为，本工具仅适用于**你自己名下的号码**。

## 反馈

提 Issue 时请附上：手机型号与系统版本、App 版本、日志页那条记录的状态和错误文字。
特征明显的现象（比如锁屏不转发）请说明是否已按「使用两台手机做适配测试」放行完三项。
