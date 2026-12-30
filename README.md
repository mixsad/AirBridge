# AirBridge

**简体中文** | [English](README.en.md)

把安卓备用机上的**短信 / 验证码 / App 通知 / 未接来电**，转发到你的 iPhone、另一台安卓，或者电脑端（macOS / Windows）。AirBridge 现在有安卓（发送端 / 接收端）、桌面端（macOS / Windows）和可选的 **iOS 侧载客户端**：粒子界面搭配原生 Liquid Glass，支持局域网传文件、跨设备快投与应用内更新；iPhone 只当接收端时用 Bark 就能收，不需要安装 AirBridge。

![license](https://img.shields.io/badge/license-PolyForm%20Noncommercial%201.0.0-blue)
![platform](https://img.shields.io/badge/Android-5.0%2B-3DDC84)
![desktop](https://img.shields.io/badge/Desktop-macOS%20%7C%20Windows-3565CC)
![ios](https://img.shields.io/badge/iOS-15.0%2B%20sideload-000000)
![version](https://img.shields.io/badge/version-0.15.27-lightgrey)

<p align="center">
  <img src="docs/images/app-status-01519.jpg" width="30%" alt="AirBridge 粒子界面状态页">
  <img src="docs/images/app-settings-01519.jpg" width="30%" alt="设置 · 外观：深色 / 浅色 / 跟随系统与极简模式">
  <img src="docs/images/app-transfer-01519.jpg" width="30%" alt="局域网传文件页：二维码、地址与 6 位配对码">
</p>
<p align="center">
  <b>官网：<a href="https://airbridge.traesite.cn">airbridge.traesite.cn</a></b>
  &nbsp;·&nbsp;
  <a href="https://github.com/mixsad/AirBridge/releases">下载 APK / 电脑端</a>
  &nbsp;·&nbsp;
  <a href="https://airbridge.traesite.cn/ios.html">iOS 客户端</a>
</p>

<p align="center">
  <img src="docs/images/desktop-messages.png" width="49%" alt="AirBridge Desktop：全新粒子界面与消息列表">
  <img src="docs/images/desktop-transfer.png" width="49%" alt="AirBridge Desktop：主力机快投与传输进度">
</p>

## 为什么做这个

很多人日常生活里有两台手机，甚至两台以上：一台主力，一台备用、一台工作用、或者插着另一张卡。
但不可能时时刻刻把两三部沉甸甸的手机都揣在身上。主力机是 iPhone 的人，
安卓备用机往往被扔在抽屉里、车里或者家里。

所以就做了这个 App：安卓备用机留在有电有网的地方，它收到的短信、验证码、通知和来电，
由它转发到你的 iPhone 上。人只带 iPhone 出门，也不会漏掉信息；现在同一套 AirBridge 还能同步到电脑端（macOS / Windows），手机和电脑一起收。

- **电话**：使用运营商呼叫转移，在运营商网络侧完成，**安卓机关机也能转**。
- **短信 / 通知 / 未接来电提醒**：App 采集后推送到 iPhone，或者另一台安卓。
- **iPhone 只当接收端时不装任何定制 App**：用 Bark 就能收；邮件通道在 iOS 17+ 还能自动填充验证码。需要 iPhone 当发送端、内置 ntfy 接收端或局域网传输主机时，再安装可选的 AirBridge iOS 侧载版。
- **安卓接收端也不装别的**：同一个 APK 首次打开选择「接收端」，内置 ntfy 直接收。

## 功能

- **短信转发**：多卡、长短信拼接、自动识别验证码；正文与验证码可在推送里直接复制或查看全文。
- **App 通知转发**：用应用图标网格选择要转发或屏蔽的 App（「只转发选中的」/「只屏蔽选中的」一键切换），支持关键词过滤与免打扰时段；规则页直接显示已选应用名单，可展开全部、按名称或包名搜索并点按移除。
- **来电与未接来电提醒**：来电通知附带来电时间、号码归属地和未接响铃时长；归属地使用内置离线号段数据查询，不联网、不上传号码。可在「状态 → 来电提醒 → 来电通知内容」中自定义显示哪些字段并实时预览。
- **9 个发送通道**：Bark、飞书、企业微信、钉钉、Telegram、ntfy、**电脑端**、邮箱 SMTP、自定义 Webhook。
- **Bark 加密推送**：Bark 通道支持 AES-256-GCM 密钥（16 / 24 / 32 个字符的密钥对应 AES-128/192/256，推荐 32 位），开启后只发密文；「保存到 Bark 历史记录」可关闭（isArchive=0），「自动过期时间」可让通知在指定时间后自动消失（ttl）。粘贴 Bark 首页的「地址和密钥」、整条推送地址、示例命令或 JSON 都会自动取出 Device Key。
- **安卓 → 安卓**：接收端装同一个 APK，首次打开选择「接收端」，填同一个 ntfy 服务器和主题就能收消息，
  不用再单独装 ntfy 客户端；引导里会提醒发送端安卓也启用 ntfy，接收端跳过短信和电话权限。
- **运营商呼叫转移**：开通 / 查询 / 关闭，支持无条件与无应答，Android 8.0 及以上可定时自动开关。
  「关闭」会依次取消四项转移（无条件 / 无应答 / 遇忙 / 不可及）。
- **暂停转发**：一键停掉所有外发，采集和队列保留，恢复后补发。
- **一键关闭监听**：状态页点「关闭监听」直接停掉前台服务，常驻通知消失、不再读取短信 / 通知 / 来电；
  点「开启监听」恢复，重启 App 或手机后保持关闭。
- **失败重试、断网补发、转发日志**，发不出去时手机会弹通知告诉你。
- **首次打开有 7 步引导**，每一步只放当前要做的事；之后状态页会一直提示「下一步」。
- **隐藏后台**：开启后 App 不出现在最近任务列表，随手「一键清理后台」时不会误删；
  随时可从桌面图标重新打开，重启后也保持。
- **完整内容与链接**：收到的消息和发送日志都可以点开查看全文，正文里的链接可直接跳转浏览器；
  安卓接收端点通知直达对应消息详情；iPhone 上的长通知通过 Bark 跳转只读详情页查看全文（内容只在链接片段里本地解码，不上传服务器）。
- **局域网传文件**：两台手机连在同一个 Wi-Fi 时，打开「传输」页出示二维码，另一台手机扫码即可双向互传照片、视频和文件；
  iPhone 用相机扫码自动打开浏览器页面并配对（**不用装 App**），安卓用 AirBridge「扫码连接」进入 App 内接收页，也可以手动输入地址和 6 位配对码；收到的文件点一下即可用系统安装器安装或交给手机默认应用打开；不经过任何服务器，关闭传输后连接立即失效。
- **传输页发送文字**：在「传输」页直接输入文字，选一个已启用的通道就能一键发到主力机或电脑，最多 1000 字。
- **消息附带设备信息**：可在「设置 → 消息 → 附带设备信息」让转发出去的消息末尾附上发送机型与系统版本（如「来自：某机型 · Android 15」），主力机一眼看出是哪台备用机发的；机型、系统版本、App 版本可分别开关，弹层内实时预览，默认开启。
- **跨设备快投**：手机在「传输 → 跨设备快投」扫码绑定电脑后，电脑端「主力机快投」拖入的文件会在同一 Wi-Fi 内自动保存到手机，可随时暂停；在相册、文件管理等任意应用里把文件或文字分享到 AirBridge 也能快投给电脑。不经过服务器。
- **电脑端 AirBridge Desktop**：macOS（Apple 芯片与 Intel 分开打包）和 Windows 64 位都能装。电脑端打开配对页出示二维码，手机在「通道 → 电脑端」扫码配对，就能和主力机同时收到消息；电脑端也有局域网传文件（扫码或填写地址与手机互传）、跨设备快投（拖入文件直接落到手机）、粒子界面与深浅色切换、检查更新并在软件内下载安装、直接打开 GitHub 开源项目以及联系作者反馈。
- **iOS 客户端 AirBridge iOS（可选侧载）**：iPhone 当发送端时可用同一套 9 个通道、规则、去重、免打扰与发送日志，通过「写一条消息」、快捷指令或深链触发转发；也能当接收端订阅 ntfy、当局域网传输主机，并支持跨设备快投、续签助手与应用内检查更新（下载并校验未签名 IPA，再交给签名工具）。界面使用粒子舞台与原生 Liquid Glass（iOS 26+ 原生玻璃控件，旧系统回退），粒子动画跟随屏幕刷新率最高 120fps。
- **设置页**：应用内检查更新并从官网直接下载安装包（可见进度，校验签名后拉起系统安装器）、历史更新日志（最近三个版本）、深色 / 浅色 / 跟随系统（默认深色）、极简模式、隐藏后台、隐藏前台通知（Android 13 及以上，滑掉常驻通知后不再弹出，服务继续在后台运行）、附带设备信息、作者与许可、期望功能反馈。
- **桌面小组件与快捷磁贴**：桌面可添加 2×1 / 4×1 / 4×2 自适应小组件，发送端显示监听与暂停转发、接收端显示接收开关与连接状态；下拉控制中心可添加「AirBridge 监听」「AirBridge 转发 / 接收」两个快捷磁贴；常驻通知也提供暂停转发 / 恢复转发、关闭接收 / 开启接收和关闭监听按钮；在「设置 → 快捷控制」可一键请求添加小组件和磁贴。
- **粒子界面**：状态、连接、暂停与断开由同一组粒子形态变化呈现，切换页面时粒子留在原位变形；主导航支持左右全屏横滑切页，页面、底部导航和粒子随手指跟手移动；粒子动画全程跟随屏幕刷新率（最高 120fps），首次进入时右侧边缘有一道很淡的光滑过提示可以横滑；不习惯也可以一键开「极简模式」回到原版列表界面。
- **多语言界面**：内置简体中文、English、日本語、한국어、Español、Français、Deutsch、Русский、Português，在设置「外观 → 语言」里随时切换。
- **首次引导选择角色**：发送端保留状态 / 传输 / 通道 / 规则 / 日志，接收端只保留消息 / 传输 / 日志；之后可在设置「使用 → 重走引导」重新选择。

## 支持的通道

| 通道 | 适合谁 | 备注 |
|---|---|---|
| **Bark** | iPhone 用户，推荐 | 免费、可自建服务端；支持 **AES-256-GCM 加密推送**、关闭历史记录与自动过期 |
| **电脑端** | 想把消息同步到电脑的人 | 手机扫码配对电脑端，AES-256-GCM 加密，与主力机通道可同时启用 |
| **邮箱 SMTP** | 想用系统级自动填充 | iOS 17+ 会在键盘上方直接给出验证码 |
| **飞书 / 企业微信 / 钉钉** | 已经在用的人 | 群自定义机器人 Webhook |
| **Telegram** | 能访问 Telegram 的人 | 需要 Bot Token 和 chat id |
| **ntfy** | 想自建、或不想用第三方推送 | 主题名等于密码，起个猜不到的；安卓与 iOS 接收端都用 AirBridge 自带的接收模式 |
| **自定义 Webhook** | 要接自己的服务 | POST JSON，支持 HMAC-SHA256 签名 |

每个通道在 App 里都有**分步配置说明和官方文档链接**，不是丢给你一个空表单。

## 电脑端 AirBridge Desktop

<p align="center">
  <img src="docs/images/desktop-icon.png" width="96" alt="AirBridge 图标">
</p>

同一套 AirBridge 也有桌面端，支持 macOS（Apple 芯片 / Intel 分开打包）和 Windows 64 位，配备全新粒子界面与顶部导航：

<p align="center">
  <img src="docs/images/desktop-pairing.png" width="82%" alt="AirBridge Desktop 消息配对：全新粒子界面与扫码配对">
</p>

- **扫码配对**：在顶部「配对」页（消息配对）出示二维码，手机 AirBridge → 通道 → 电脑端 扫码即可，不需要手填服务器、主题或密码；消息经 AES-256-GCM 加密，公共 ntfy 只能看到密文。
- **与主力机同时转发**：手机端同时启用主力机通道和电脑端，消息并行发送到两边；消息按天分组，支持类型筛选、搜索与验证码一键复制。
- **粒子界面**：左侧「智能体」是一组连续信号波，随监听、接收、发送和重连改变形态与节奏；窗口改为顶部导航，右上角可一键切换深浅色。
- **主力机快投**：在「传输 → 主力机快投」出示二维码，用手机「传输 → 跨设备快投」扫码绑定；之后在电脑任意页面拖入文件都会直接存到手机，手机分享到 AirBridge 的文件或文字也会快投到电脑，仅在局域网内传输。
- **临时互传**：在「传输 → 临时互传」和浏览器传输页都可以在电脑上开启局域网传输出示二维码和地址，手机用 AirBridge 扫码或浏览器打开即可互传；也可以粘贴手机传输页的地址和 6 位配对码连接，保存位置可自行选择。
- **软件内更新**：设置页检查 GitHub 最新版本、查看更新说明，在软件内下载并校验安装包后自动替换并重启。
- **作者与反馈**：设置里可直接打开 GitHub 开源项目与问题反馈，也能填写期望功能 / 定制 App 反馈发给作者。

下载安装包：[GitHub Releases](https://github.com/mixsad/AirBridge/releases)（`AirBridge-Desktop-<版本>-mac-arm64.zip` / `mac-x64.zip` / `win-x64.zip`）。macOS 压缩包内除 `AirBridge.app` 外还附带图文版《安装教程.html》和《安装教程.txt》，按教程把应用拖进「应用程序」，首次在「系统设置 → 隐私与安全性 → 安全性」点「仍要打开」即可；Windows 若遇 SmartScreen 选择「更多信息 → 仍要运行」。

## iOS 客户端 AirBridge iOS（侧载）

<p align="center">
  <img src="docs/images/ios-home.jpg" width="30%" alt="AirBridge iOS 发送端状态页：粒子舞台与原生 Liquid Glass">
  <img src="docs/images/ios-channels.jpg" width="30%" alt="AirBridge iOS 通道页：9 个发送通道">
  <img src="docs/images/ios-messages.jpg" width="30%" alt="AirBridge iOS 接收端消息页：订阅 ntfy 主题">
</p>

**iPhone 只当接收端时不用安装 AirBridge**：在 App Store 装 Bark，把密钥填进安卓端就能收短信、验证码和通知；也可以把邮箱或电脑端作为接收端。需要 **iPhone 当发送端**、**内置 ntfy 接收端**或**局域网传输主机**时，再安装 AirBridge iOS（需要 iOS 15.0 及以上）。

- **发送端**：9 个推送通道（Bark、ntfy、电脑端、飞书、企业微信、钉钉、Telegram、邮箱 SMTP、自定义 Webhook）、关键词 / 免打扰 / 去重 / 来源黑白名单规则与发送日志，协议与安卓端一致。
- **写一条消息**：iOS 不允许第三方 App 读取本机短信、通知和通话记录，所以 iPhone 端通过「写一条消息」、快捷指令「发送消息」或 `airbridge://send` 深链发送，也能照常接收安卓端转来的消息。
- **接收端**：订阅 ntfy 主题实时接收消息与图片附件，弹成本地通知；识别到验证码可一键复制；在 App 里管理签名有效期，到期提醒与续签助手可帮助续签。
- **传文件与快投**：iPhone 可以当局域网传输主机（出示二维码 / 地址 / 6 位配对码），也能作为客户端收发文件；支持扫码绑定电脑端「主力机快投」，电脑拖入的文件自动保存到「文件」→ AirBridge。
- **界面与更新**：粒子舞台（16 种形态、页面间连续变形、滚动景深、高刷最高 120fps）、左右横滑切页与原生 Liquid Glass（iOS 26+ 使用系统原生玻璃控件，iOS 15–25 使用纯平面界面）；设置里可检查更新、在 App 内下载并校验官方未签名 IPA，再分享给签名工具或保存到「文件」。
- **安装方式**：官网 [iOS 安装页](https://airbridge.traesite.cn/ios.html) 提供未签名 IPA，可用免费 Apple ID 配合 SideStore / SideInstaller / AltStore / Sideloadly 等工具签名安装（7 天有效期，到期前覆盖刷新即可，数据保留）；也可以在支持的签名工具里添加官方 SideStore 源 `https://airbridge.traesite.cn/ios/source.json`。

## 下载与升级

- **官网**：<https://airbridge.traesite.cn>（中英文页面，APK、电脑端与 iOS 客户端下载都在这里）
- **GitHub Releases**：<https://github.com/mixsad/AirBridge/releases>
- Android 安装包：当前 **0.15.27**，约 22 MB，需要 **Android 5.0 及以上**；发送端、接收端、局域网传文件都用同一个 APK。
- 电脑端：`mac-arm64`（Apple 芯片）、`mac-x64`（Intel Mac）、`win-x64`（Windows 64 位）。
- **iOS 客户端**：未签名侧载版 IPA 与安装说明在 [官网 iOS 页面](https://airbridge.traesite.cn/ios.html)（也可在 [GitHub Releases](https://github.com/mixsad/AirBridge/releases) 下载），支持 iOS 15.0 及以上；iPhone 只当接收端时不需要安装。

> **从旧版本升级？之前的域名已经停用。**
> 0.15.14 及更早版本无法在 App 内更新：请用手机浏览器[下载 0.15.27 APK](https://github.com/mixsad/AirBridge/releases/download/v0.15.27/AirBridge-debug.apk) 并直接覆盖安装，无需卸载旧版。
> 0.15.15 及以后版本可在「设置 → 版本 → 检查更新」直接升级。

0.15.15+ 的应用内更新流程：读取 GitHub 最新 Release → 点「下载并安装」→ 从官网直接下载 APK → 校验签名 → 拉起系统安装器（首次需要允许「安装未知应用」）。
电脑端在「设置 → 版本与更新」里检查更新，下载并校验后自动替换重启。

## 快速开始

### 1. 装到安卓手机

[直接下载 Android 5.0 及以上版本的 APK](https://github.com/mixsad/AirBridge/releases/download/v0.15.27/AirBridge-debug.apk)，也可以用以下命令自行构建。

```bash
bash scripts/build.sh        # 产物：dist/AirBridge-debug.apk
```

安装前需要在手机上允许「安装未知来源应用」。

### 2. 跟着引导走完

打开 App，7 步引导依次是：欢迎 → 基础权限 → 通知使用权 → 后台放行 → 推送通道 → 呼叫转移 → 完成。
大约 3 分钟，期间会发一条测试推送确认 iPhone 能收到。

### 3. 配一个接收端

- **Bark**（推荐）：iPhone 从 App Store 装 Bark，在首页点「复制」旁边的菜单选「复制密钥」或「复制地址和密钥」，粘贴进 App 即可；粘贴整条推送地址、示例命令或 JSON 也会自动取出 Device Key。
  想把验证码加密：在 Bark 首页 → 推送加密，选 AES256 + GCM，填 32 位随机密钥（例如 `openssl rand -hex 16` 生成的结果），再把同一个密钥填到 AirBridge Bark 通道的「加密密钥」里保存即可；IV 保持自动生成，不用两边一致。
- **邮箱**：开 SMTP 拿授权码，收件人填 iPhone 上登录的邮箱。

### 4. 安卓当接收端（可选）

接收端也是安卓时，不需要另装 App：

1. 接收端装同一个 AirBridge，首次打开在引导第 1 步选择「接收端」，按提示确认接收端准备说明。
2. 发送端「通道」里启用 ntfy，记下服务器和主题。
3. 接收端在「消息」页的「连接设置」里填同样的服务器和主题，点「保存并连接」。
4. 接收端同样要做后台放行：自启动、电池优化「无限制」、设置里打开「隐藏后台」（或最近任务加锁）。

收到消息会弹本地通知，识别出验证码时通知上带「复制验证码」按钮。
注意：转发到接收端的是一条通知，不会变成系统短信。

### 5. 局域网传文件（可选）

两台手机连在同一个 Wi-Fi 时，可以互相传照片、视频和文件：

1. 一台手机打开 AirBridge 底部「传输」页，点「开启局域网传输」，页面会出示二维码（下方也保留地址和 6 位配对码）。
2. 另一台手机扫码连接：iPhone 用系统相机扫码直接打开浏览器页面并自动配对（无需安装 App）；安卓在 AirBridge「传输」页点「扫码连接另一台手机」扫码，直接进入 App 内接收页；也可以用浏览器打开地址手动输入配对码。
3. 在另一台手机选文件即可上传，自动保存到对方「下载 / AirBridge」；一方在「传输」页点「选择文件」共享文件后，另一方点一下就能下载。

只走局域网，不经过任何服务器；关闭开启传输那台手机上的「传输」后地址立即失效。用浏览器传输时请保持页面在前台。

### 6. 电脑端（可选）

电脑端 AirBridge Desktop 支持 macOS 与 Windows：

1. 从 [Releases](https://github.com/mixsad/AirBridge/releases) 下载对应安装包：macOS Apple 芯片选 `mac-arm64`，Intel 选 `mac-x64`；Windows 选 `win-x64`。解压后打开 AirBridge Desktop，进入顶部「配对」页出示二维码。
2. 手机 AirBridge → 通道 → 电脑端 → 扫码配对，配对成功后会自动启用；可以和主力机通道同时开启，消息会同时发到两边。
3. 电脑端顶部「传输」页：默认是「主力机快投」，出示二维码绑定手机后，在电脑任意页面拖入文件即可快投到手机（手机也能把文件或文字分享回电脑）；切到「临时互传」可开启局域网传输出示二维码和地址，手机用 AirBridge 扫码或浏览器打开即可互传，也可以粘贴手机传输页显示的地址和 6 位配对码反向连接。
4. 设置里可以选择传输文件保存位置、检查更新并在软件内下载安装、打开 GitHub 开源项目、联系作者反馈。

### 7. iPhone 当发送端或接收端（可选）

1. 打开官网 [iOS 安装页](https://airbridge.traesite.cn/ios.html)，按页面选择 SideInstaller / SideStore / AltStore 等方式，用免费 Apple ID 签名安装未签名 IPA（首次需要信任开发者证书；7 天到期后覆盖刷新）。
2. 想把 iPhone 当发送端：首次打开选择「发送端」，在「通道」里启用并配置 Bark、ntfy、电脑端等任一通道，点「写一条消息」手动发送；也可以在「快捷指令」里添加「发送消息」动作，配合个人自动化或分享菜单触发。
3. 想把 iPhone 当接收端：首次打开选择「接收端」，填与发送端相同的 ntfy 服务器和主题即可，不需要设置短信或电话权限。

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

- **外观**：深色（默认）/ 浅色 / 跟随系统，切换即时生效；下面的「极简模式」打开可回到原版列表界面（会自动重启主界面，不清数据）；再往下是界面语言（9 种）。
- **帮助**：常见问题解答、重走引导、恢复出厂设置。
- **版本**：查看当前版本与包名；「检查更新」读取 GitHub 最新 Release，有新版本时可在弹层里看更新摘要并直接「下载并安装」（0.15.15+ 从官网下载 APK，校验签名后拉起系统安装器）；「历史更新日志」展示最近三个版本，底部可跳转 GitHub 查看全部更新记录。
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
│       ├── update/      检查更新：GitHub Release + 版本比较 + 更新日志
│       ├── feedback/    期望功能反馈：Worker 中转 + 邮件退路
│       ├── work/        WorkManager 兜底任务
│       ├── service/     前台服务、开机自启
│       ├── telephony/   呼叫转移
│       ├── ui/          界面（粒子界面 / 极简模式、设置页、主题、语言）
│       ├── data/        Room 数据库、设置仓库
│       └── util/        权限与设置页跳转
├── desktop/             电脑端 AirBridge Desktop（Electron，macOS / Windows）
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

- 采集、过滤、排队都在本机完成，**没有作者服务器、没有账号体系**。
- 转发内容会经过你选的通道（Bark 官方服务器 / 飞书 / 企业微信 / 钉钉 / Telegram / ntfy / 你的邮箱），
  这些第三方通常能看到内容；使用 **Bark 加密推送** 时对方只能看到密文，敏感场景也可以自建 Bark 服务端或用自己的 Webhook。
- 局域网传文件只在你自己的 Wi-Fi 内直连，不经过任何服务器。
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
