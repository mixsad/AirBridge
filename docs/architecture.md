# 架构与设计

## 模块划分

| 包 | 文件 | 职责 |
|---|---|---|
| `collect` | `SmsReceiver` | 监听 `SMS_RECEIVED` 广播，多卡与长短信拼接 |
| | `NotificationCollector` | `NotificationListenerService`，读通知；来电号码兜底 |
| | `CallCollector` | 通话状态机：来电、已接、未接 |
| | `CallDetails` | 来电通知正文拼装：归属地、来电时间、响铃时长、联系人、被呼号码、呼叫转移 |
| `core` | `Relay` | 采集层统一入口：过滤 → 去重 → 入队 → 发送 |
| | `RuleEngine` | 类型开关、通知来源、关键词、免打扰 |
| | `VerificationCode` | 验证码识别 |
| | `Dedupe` | 进程内 LRU 去重 |
| | `MessageQueue` | 入队、三层发送、失败重试、过期清理 |
| | `AppGraph` | 进程级单例：设置仓库 + 后台协程作用域 |
| `send` | `Sender` / `SenderRegistry` | 通道接口与注册表 |
| | `BarkSender` 等 8 个 | 各通道实现 |
| | `Http` / `Sign` | OkHttp 封装、HMAC 签名、响应解析 |
| `receive` | `NtfyReceiver` | 接收端：ntfy WebSocket 订阅、指数退避重连、网络恢复重连 |
| | `NtfyMessage` | WebSocket 消息 DTO：类型标签、标题、正文、时间 |
| | `CopyCodeReceiver` | 通知上的「复制验证码」按钮 |
| `update` | `UpdateChecker` | 读 GitHub 最新 Release、按点分段比较版本号 |
| `feedback` | `FeedbackSender` | 反馈提交到 Worker（Bark 推送）；未配置端点时生成邮件 App 的 mailto |
| `work` | `SendWorker` | 补发积压消息 |
| | `CallForwardWorker` | 定时开关呼叫转移 |
| | `FlushScheduler` | WorkManager 任务编排 |
| `service` | `RelayService` | 常驻前台服务、来电监听、周期补发 |
| | `BootReceiver` | 开机 / 更新后拉起服务 |
| `telephony` | `CallForwardingManager` | MMI 码、USSD、拨号盘兜底、卡槽列表 |
| `data` | `AppDatabase` / `MessageDao` / `MessageEntity` | Room 持久化队列与日志（v2 起包含接收记录） |
| | `ReceivedDao` / `ReceivedEntity` | 接收端收到的消息，按时间倒序保留 30 天 |
| | `SettingsRepository` | 设置、通道配置、呼叫转移配置、来电通知内容选项、接收端配置、主题模式（SharedPreferences + JSON） |
| `transfer` | `TransferServer` / `TransferClient` / `TransferStorage` | 局域网传文件的 HTTP 服务、配对与上传下载、保存到「下载/AirBridge」 |
| | `TransferFileOpener` | 收到的文件点击后用系统安装器或默认应用打开 |
| `ui` | `Theme` | 配色（iOS 系统色）、字号阶梯 |
| | `Glass` | 液体玻璃组件：低饱和氛围背景、磨砂卡片、按钮、输入框、开关、芯片、状态点、按压动效、说明弹层 |
| | `Motion` | 弹层与菜单的统一入场动效（短促淡入 + 轻微上浮） |
| | `Guide` | 新手引导：状态模型、7 步向导、每步的表单；首次选择发送端 / 接收端，接收端带准备说明 |
| | `MainScreen` | 引导入口 + 按角色精简的玻璃标签栏 + 页面切换 |
| | `HomeScreen` | 状态总览、"下一步"卡片、转发开关、运行状况、来电提醒入口 |
| | `CallDetailOptionsSheet` | 来电通知内容自定义弹层：实时预览 + 六个字段开关 |
| | `RulesAppPicker` | 规则页通知来源：模式卡片 + 应用图标网格 |
| | `ReceiverScreen` | 接收模式开关、服务器 / 主题配置、收到的消息列表 |
| | `SettingsScreen` | 外观、后台、重走引导、版本与更新、作者、许可与隐私、期望功能反馈 |
| | `ChannelsScreen` / `RulesScreen` / `CallForwardScreen` / `LogsScreen` | 四个功能页 |
| `util` | `Perms` | 权限快照与系统设置页跳转 |
| | `PhoneArea` | 内置离线号段数据查询号码归属地与运营商 |

## 数据流

```
短信广播 ─┐
通知监听 ─┼─► Relay.submit ─► RuleEngine ─► Dedupe ─► Room 入队
来电状态 ─┘                                              │
                                                          ▼
                                    进程内立即发送（低延迟）
                                                          │
                                    失败 / 进程被杀 / 当时没网
                                                          ▼
                              WorkManager 一次性任务 + 前台服务 60 秒轮询
```

三层发送的理由：

1. **进程内立即发送**：验证码对延迟敏感，广播或通知回调里直接起协程发送，通常几百毫秒到几秒。
2. **WorkManager 兜底**：进程被杀或当时没网时补发，带网络约束和指数退避。
3. **前台服务轮询**：最后一层保险，顺带把待发数量显示在常驻通知上。

重试规则：每条消息记录已成功的通道，重试时只补发失败的通道，不会重复推送；
累计 5 次仍失败标记为失败并写进日志；30 天后自动清理。

### 接收端

```
ntfy 服务器 ──WebSocket(/topic/ws)──► NtfyReceiver ─► 验证码识别 ─┬─► Room(received)
                                                                  └─► 本地通知（可复制验证码）
```

- WebSocket 每 30 秒 ping 一次；断线按 1/2/4/8/16/30 秒退避重连，网络恢复时立刻重连。
- 发送端在 ntfy 的 `Tags` 里带上 `airbridge` 和事件类型（sms / notification / call / missed_call），
  接收端据此选图标和通知类别；没有标签的外部消息按普通通知处理。
- 接收端和发送端共用一个前台服务，但模式互斥：接收模式下不采集本机短信、通知和通话。

## 界面

**液态玻璃。** 底是一层缓慢流动的极光色块（Android 12+ 额外加高斯模糊），
上面叠半透明玻璃卡片：竖向渐变的填充 + 上亮下暗的高光描边 + 柔和投影。
Android 12 以下没有模糊，卡片靠半透明和描边照样成立。
主色用 iOS 系统蓝，开关用 iOS 绿，状态点用绿 / 橙 / 红。

**动效。** 页面与标签切换短促淡入、弹层与菜单轻微上浮入场、按下快速回弹（去掉系统涟漪）、标签栏选中胶囊过渡；时长与位移都收紧，反馈干脆不拖尾。

**主题。** `AirBridgeTheme` 根据 `ThemeMode`（跟随系统 / 浅色 / 深色）算出当前深浅色，
通过 `LocalAppDark` 下发。组件一律读 `isAppDark()`，不再直接调 `isSystemInDarkTheme()`，
否则会出现 Material 主题变了、玻璃卡片没变的半截切换。

**引导。** 引导和状态页共用一个 `SetupState`：每一步做完与否都能算出来，
所以向导的"下一步"按钮和状态页的"下一步"卡片永远指向同一件事，不会各说各话。
通道测试失败时，向导不会把"下一步"变成主按钮。

**每一项都能点开看解释。** 状态页的运行状况、通道参数、规则项都带说明弹层，
避免"点开全是陈列"。

**通道自己带着教学。** 每个 `Sender` 除了声明参数，还声明 `guide()`（分步说明，可带链接）
和 `tip()`（容易踩的坑）。配置弹层统一渲染，新增通道不用改界面。

## 关键决策

**电话用运营商呼叫转移，不做 VoIP 桥接。**
iPhone Air 有一张可通话的 eSIM，呼叫转移在网络侧完成，不依赖安卓机开机，也不需要任何额外权限。
VoIP 桥接要抓通话音频，依赖 Android 13+ 的通话重定向接口和 Shizuku，重启后要手动拉起，
荣耀 8x 的系统版本根本不支持。只在呼叫转移实测走不通时才考虑它。

**不需要 root、不需要 Shizuku、不需要当默认短信应用。**
短信走系统广播，通知走通知使用权，来电走通话状态监听，都是普通应用能拿到的能力。

**验证码只在出现关键词时才提取。**
银行短信里满是金额和卡号尾号，不看关键词直接抓 4–8 位数字会误报。
提取窗口是关键词前 16 个字符到后 48 个字符。

**通知来源用图标网格选择。**
AndroidManifest 通过 `<queries>` 声明 MAIN / LAUNCHER 查询，规则页读取带桌面入口的应用图标与名称，
按中文名排序后以图标网格呈现；最近收到过通知的包和手动输入的包名作为补充也进入网格。
系统界面、桌面等默认包不展示也不转发，白名单模式下同样不会放行。

**通道参数由通道自己描述，界面自动生成表单。**
每个 `Sender` 声明 `params()`，新增通道不需要改界面代码。

**只支持 https。**
短信和验证码属于敏感内容，自定义 Webhook 强制 https，避免手滑写成 http 导致明文外发。

## 平台差异

- minSdk 26 / targetSdk 35，覆盖荣耀 8x（Android 8.1）到小米 15 Ultra（Android 15）。
- Android 13+ 需要单独授予通知权限；Android 14+ 前台服务必须声明类型，这里用 `specialUse`。
- 荣耀 8x 用 `PhoneStateListener`（Android 12 起标记废弃但仍可用），号码需要"通话记录"权限。
- iPhone 侧零开发：验证码自动填充只认系统"信息"和"邮件"，所以用 Bark 自动复制或邮箱转发来补。

## 安全与隐私

- 短信与通知内容以明文存在本机 Room 数据库，30 天自动清理；「日志」页会显示内容。
- 通道密钥以明文存在 SharedPreferences。**这是已知弱点**，后续应换成 EncryptedSharedPreferences。
- 自定义 Webhook 支持 HMAC-SHA256 签名，收方可以校验来源。
- 走第三方推送服务（如 Bark 官方服务器）时，验证码内容会经过对方服务器；介意就自建通道。
- 紧急呼叫不经过本 App，呼叫转移由运营商处理。

## 已知限制

- 后台保活完全依赖厂商放行，App 只能引导，不能保证。
- 免打扰与去重都是进程内状态，进程被杀后去重窗口会重置。
- 定时开关用 WorkManager 的 15 分钟周期，后台不能拉起拨号盘，USSD 被拒时只能等下一轮。
- 来电号码拿不到时只能显示"未知号码"。
- 接收端转发过去的是通知，不会写进系统短信收件箱。
- 接收端依赖 ntfy 服务器；公共 ntfy.sh 会经手消息内容，敏感场景请自建。
- 接收端连接靠前台服务 + WebSocket，被厂商省电策略杀掉后收不到，需要用户放行。
- 检查更新依赖 `api.github.com`，国内网络可能失败，界面只能提供手动打开 Release 页的退路。
- 反馈中转是公开端点，存在被刷的风险；需要限流，避免 Bark 通知被刷。
- Bark Device Key 只存在中转的部署环境变量里；不要写进 App 或仓库。
- `workers.dev` 在国内 DNS 污染且 SNI 被阻断，Cloudflare Worker 只能作海外备选。

## 后续路线

1. 真机验证两台手机的保活与 USSD 行为，按结果调整策略。
2. 通道密钥改加密存储。
3. 需要的话加远程指令（发短信、查通话、开关转发）。
4. 呼叫转移走不通时，接入 VoIP 桥接（小米 15 Ultra 具备条件）。
