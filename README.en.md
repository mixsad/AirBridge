# AirBridge

[简体中文](README.md) | **English**

Forward **SMS / verification codes / app notifications / incoming calls** from an Android spare phone to your iPhone, another Android phone, or your computer (macOS / Windows).

![license](https://img.shields.io/badge/license-PolyForm%20Noncommercial%201.0.0-blue)
![platform](https://img.shields.io/badge/Android-8.0%2B-3DDC84)
![desktop](https://img.shields.io/badge/Desktop-macOS%20%7C%20Windows-3565CC)
![version](https://img.shields.io/badge/version-0.15.10-lightgrey)

<p align="center">
  <a href="https://37pgbq8yp7qr4h7a8xa.traesite.cn/#video">
    <img src="docs/media/demo-preview.gif" width="340" alt="AirBridge 30-second demo preview">
  </a>
</p>
<p align="center">
  <a href="https://37pgbq8yp7qr4h7a8xa.traesite.cn/#video"><b>▶ Watch the 30-second demo</b></a>
  &nbsp;·&nbsp;
  <a href="https://github.com/mixsad/AirBridge/raw/main/docs/media/airbridge-demo.mp4">Download MP4</a>
</p>

<p align="center">
  <img src="docs/images/guide.jpg" width="30%" alt="Setup guide">
  <img src="docs/images/home.jpg" width="30%" alt="Status screen">
  <img src="docs/images/channels.jpg" width="30%" alt="Channels screen">
</p>
<p align="center">
  <img src="docs/images/desktop-messages.png" width="49%" alt="AirBridge Desktop message list">
  <img src="docs/images/desktop-transfer.png" width="49%" alt="AirBridge Desktop LAN transfer">
</p>

## Why this exists

Many people carry two phones, or more: a primary phone, a spare, a work phone, or one with an extra SIM.
You can't always carry two or three heavy phones with you. If your primary phone is an iPhone, the Android spare often sits in a drawer, a car, or at home.

So I built this app: leave the Android spare somewhere with power and a network, and it forwards incoming SMS, verification codes, notifications and calls to your iPhone. You only carry the iPhone and never miss a message. The same AirBridge can now mirror messages to your computer (macOS / Windows) at the same time.

- **Calls**: handled by carrier call forwarding on the carrier side — **it works even when the Android phone is powered off**.
- **SMS / notifications / call alerts**: collected by the app and pushed to your iPhone or another Android phone.
- **No custom app on iPhone**: use Bark (verification codes copied to clipboard automatically) or email (autofill on iOS 17+).
- **No extra app on an Android receiver either**: install the same APK, choose “Receiver” on first launch, and use the built-in ntfy receiver.

## Features

- **SMS forwarding**: dual SIM, long SMS reassembly, automatic verification-code detection.
- **App notification forwarding**: pick apps from an icon grid to forward or block (“Forward selected” / “Block selected” one-tap switch), with keyword filters and quiet hours.
- **Incoming and missed call alerts**: call notifications include call time, number region and missed-call ring duration. Region lookup uses built-in offline data; no network, no number upload. Customize which fields are shown with live preview under “Status → Call alerts → Call notification details”.
- **9 sending channels**: Bark, Feishu, WeCom, DingTalk, Telegram, ntfy, **Desktop**, Email, and custom Webhook.
- **Android → Android**: install the same APK on the receiver, choose “Receiver” on first launch, and enter the same ntfy server and topic — no separate ntfy client needed. The guide reminds you to enable ntfy on the sender too; the receiver skips SMS and phone permissions.
- **Carrier call forwarding**: activate / check / cancel, supporting unconditional and no-answer forwarding, with scheduled switching.
  “Cancel” attempts to clear all four forwarding types (unconditional / no answer / busy / unreachable).
- **Pause forwarding**: stop all outgoing messages with one tap; collection and queue are kept and flushed on resume.
- **One-tap stop listening**: tap “Stop listening” on the status screen to stop the foreground service, remove the persistent notification, and stop reading SMS / notifications / calls. Tap “Start listening” to resume; stays off after app or phone restarts.
- **Retry on failure, offline resend, forwarding log**, and a phone notification when messages cannot be sent.
- **7-step first-run guide**, showing only the current task on each step; the status screen keeps showing “Next step” afterwards.
- **Hide from recents**: the app disappears from the recent tasks list so a casual “clear all” won't kill it. Reopen from the launcher anytime; the setting persists across restarts.
- **Full content and links**: received messages and forwarding logs can be opened to read the full text, and links in the body open in the browser. On an Android receiver, tapping a notification jumps straight to the message detail; on iPhone, long notifications open a read-only detail page via Bark (content is decoded locally from the link fragment and never uploaded).
- **LAN file transfer**: connect both phones to the same Wi‑Fi, open “Transfer” to show a QR code, and scan it from the other phone to send photos, videos and files both ways. iPhone opens a browser page from the camera scan; Android uses “Scan to connect” in AirBridge. You can also enter the address and pairing code manually. Tap a received file to install it with the system installer or open it in the phone's default app. No server is involved; closing transfer invalidates the connection immediately.
- **AirBridge Desktop**: available for macOS (separate Apple Silicon and Intel builds) and Windows 64-bit. Open the pairing page on your computer to show a QR code, then scan it from the new “Desktop” channel in the Android app; messages arrive on both your main phone and your computer at the same time. The desktop app also has LAN file transfer (scan or enter the address to exchange files with your phone), in-app update check/download/install, a direct link to the open-source repository, and a contact form.
- **Settings**: in-app update check and download/install with visible progress and signature verification, update history (last three versions), light / dark / follow system, hide from recents, author & license, feature requests.
- **Multilingual UI**: Simplified Chinese, English, 日本語, 한국어, Español, Français, Deutsch, Русский and Português; switch anytime in Settings → Appearance → Language.
- **Liquid glass interface**: low-saturation soft background, translucent frosted glass cards and highlight strokes; blue means enabled, white / light gray means disabled; buttons and cards have clear press feedback; works in light and dark themes.
- **Choose a role on first launch**: the sender keeps Status / Transfer / Channels / Rules / Logs; the receiver keeps Messages / Transfer / Logs. You can re-run the guide later in Settings → General.

## Supported channels

| Channel | Best for | Notes |
|---|---|---|
| **Bark** | iPhone users, recommended | Free, self-hostable, copies verification codes to clipboard |
| **Email** | System-level autofill | iOS 17+ shows verification codes above the keyboard |
| **Feishu / WeCom / DingTalk** | People already using them | Group custom bot webhooks |
| **Telegram** | People who can access Telegram | Requires a Bot Token and chat id |
| **ntfy** | Self-hosting or avoiding third-party push | Topic name acts as password — pick an unguessable one; Android receivers use AirBridge's built-in receiver |
| **Desktop** | People who want messages on their computer | Scan to pair AirBridge Desktop; AES-256-GCM encrypted; works alongside your main phone channel |
| **Custom Webhook** | Connecting your own service | POST JSON, supports HMAC-SHA256 signing |

Every channel has **step-by-step setup instructions and official documentation links** inside the app — not just an empty form.

## AirBridge Desktop

<p align="center">
  <img src="docs/images/desktop-icon.png" width="96" alt="AirBridge app icon">
</p>

AirBridge now has a desktop app for macOS (separate Apple silicon and Intel builds) and Windows 64-bit:

- **Scan to pair**: open the Pairing page on your computer to show a QR code, then scan it from Channels → Desktop in AirBridge on your phone — no server, topic, or password to type. Messages are encrypted with AES-256-GCM, so the public ntfy relay only sees ciphertext.
- **Delivered alongside your main phone**: enable both the main phone channel and Desktop at once; messages go to both in parallel.
- **LAN file transfer**: the Transfer page on the left can host a LAN transfer session with a QR code and address that your phone can scan or open in a browser; you can also paste the address and 6-digit code shown on the phone to connect the other way. Choose where received files are saved.
- **In-app updates**: check the latest GitHub release in Settings, read the notes, then download, verify, and install the package inside the app with an automatic restart.
- **Author & feedback**: open the GitHub repository and issue tracker directly from Settings, or send feature requests / custom app ideas to the author.

<p align="center">
  <img src="docs/images/desktop-settings.png" width="80%" alt="AirBridge Desktop settings screen">
</p>

Download from [GitHub Releases](https://github.com/mixsad/AirBridge/releases) (`AirBridge-Desktop-<version>-mac-arm64.zip`, `mac-x64.zip`, or `win-x64.zip`). The macOS archive includes `AirBridge.app` plus an illustrated `安装教程.html` and a text `安装教程.txt`: drag the app into Applications, then allow it once in System Settings → Privacy & Security → Security → Open Anyway. On Windows, if SmartScreen appears, choose "More info → Run anyway".

## Quick start

### 1. Install on the Android phone

Download the APK from [Releases](https://github.com/mixsad/AirBridge/releases), or build it yourself:

```bash
bash scripts/build.sh        # output: dist/AirBridge-debug.apk
```

Allow “Install unknown apps” on the phone before installing.

### 2. Follow the guide

Open the app; the 7-step guide runs in order: Welcome → Basic permissions → Notification access → Background access → Push channel → Call forwarding → Done.
It takes about 3 minutes and sends a test push to confirm your iPhone receives it.

### 3. Configure a receiver

- **Bark** (recommended): install Bark from the App Store on the iPhone, open it, and paste the key shown on its home screen into the app.
- **Email**: enable SMTP and get an authorization code; set the recipient to the mailbox signed in on the iPhone.

### 4. Android as receiver (optional)

When the receiver is also Android, no extra app is needed:

1. Install the same AirBridge on the receiver, choose “Receiver” at step 1 of the guide, and confirm the receiver preparation note.
2. On the sender, enable ntfy under “Channels” and note the server and topic.
3. On the receiver, enter the same server and topic under “Messages → Connection settings” and tap “Save and connect”.
4. Apply the same background allowances on the receiver: auto-start, battery optimization “Unrestricted”, and “Hide from recents” in settings (or lock it in recent tasks).

Received messages appear as local notifications; when a verification code is detected, the notification includes a “Copy code” action.
Note: what arrives on the receiver is a notification, not a system SMS.

### 5. LAN file transfer (optional)

Connect both phones to the same Wi‑Fi to send photos, videos and files to each other:

1. On one phone, open the “Transfer” tab, tap “Enable LAN transfer”, and a QR code appears (the address and 6-digit pairing code are shown below as well).
2. Scan from the other phone: on iPhone, the system camera opens a browser page and pairs automatically; on Android, tap “Scan to connect” on the Transfer tab to enter the in-app receiver; you can also open the address in a browser and enter the pairing code.
3. Pick files on the other phone to upload; they are saved automatically to “Download / AirBridge” on the target phone. After one side shares files with “Choose files” on the Transfer tab, the other side can download them with a tap.

Traffic stays on the LAN and never passes through a server. Stopping “Transfer” on the hosting phone invalidates the address immediately. Keep the browser page in the foreground while transferring.

### 6. Desktop app (optional)

AirBridge Desktop is available for macOS and Windows:

1. Download the matching package from [Releases](https://github.com/mixsad/AirBridge/releases): `mac-arm64` for Apple Silicon, `mac-x64` for Intel Macs, or `win-x64` for Windows. Unzip and open AirBridge Desktop; the Pairing page shows a QR code.
2. On your phone: AirBridge → Channels → Desktop → Scan to pair. The channel is enabled automatically and can run alongside your main phone channel, so messages go to both at once.
3. The “Transfer” page on the left works with the phone’s Transfer page: enable LAN transfer to show a QR code and address, then scan it with AirBridge or open it in a phone browser; you can also paste the address and 6-digit pairing code shown on the phone to connect the other way.
4. In Settings you can choose where transfer files are saved, check for updates and download/install them inside the app, open the GitHub repository, and send feedback to the author.

## Compatibility testing on two phones

| | Xiaomi 15 Ultra | Honor 8x |
|---|---|---|
| OS | HyperOS / Android 15 | EMUI / Android 8–10 |
| Required allowances | Auto-start + battery policy “Unrestricted” | App launch manager + lock-screen cleanup whitelist |
| Call forwarding | Supported; falls back to dialer if USSD is rejected | Same |

**Not forwarding after lock screen?** Nine times out of ten the system killed the background. Apply these three allowances:

1. Tap “Settings” next to Battery optimization on the status screen and allow it in the system dialog.
2. Allow AirBridge in auto-start / launch management.
3. Turn on “Hide from recents” in settings (or lock the app in recent tasks): pull down the card on Xiaomi to lock; long-press the card on Honor to lock.

Once allowed, forwarding continues with the screen locked. When messages cannot be sent, the phone shows “N messages not sent” — tap it to see why.

## Settings & feedback

Tap the gear at the top right of the status screen to open Settings:

- **Check for updates**: reads the latest GitHub Release and compares versions; when a new version exists, shows the update summary and opens the website download page. If GitHub is unreachable, provides a manual link to the download page.
- **Appearance**: follow system / light / dark, applied instantly.
- **Background**: hide from recents (hide from the recent tasks list to avoid accidental removal).
- **Author**: GitHub profile, source repository, issue tracker.
- **License & privacy**: PolyForm Noncommercial 1.0.0 and privacy commitments.
- **Feature requests / custom app**: fill in and send; a Bark push arrives on the author's iPhone. Limited to 2 per hour and 4 per 24 hours; automatically falls back to the mail app when the feedback service is not configured.

Feedback goes through a China-reachable Node.js relay ([feedback-relay/](feedback-relay/)) which forwards directly to Bark.
The Bark Device Key only lives in deployment environment variables and is never packaged into the APK.
[feedback-worker/](feedback-worker/) is a Cloudflare version; `workers.dev` is unreachable in China and is kept only as a fallback.

## Project structure

```
airbridge/
├── app/                 Android project (Kotlin + Jetpack Compose)
│   └── src/main/kotlin/com/airbridge/relay/
│       ├── collect/     Collection: SMS, notifications, calls
│       ├── core/        Rule engine, dedupe, queue
│       ├── send/        Sending channels (each with its own setup guide)
│       ├── receive/     Receiver: ntfy WebSocket, local notifications, code copy
│       ├── update/      Update check: GitHub Release + version comparison
│       ├── feedback/    Feature request feedback: Worker relay + mail fallback
│       ├── work/        WorkManager fallback tasks
│       ├── service/     Foreground service, boot receiver
│       ├── telephony/   Call forwarding
│       ├── ui/          Interface (settings, theme, language)
│       ├── data/        Room database, settings repository
│       └── util/        Permissions and system settings jumps
├── desktop/             AirBridge Desktop (Electron, macOS / Windows)
├── feedback-relay/      Feedback relay: Node.js (reachable in China), direct to Bark
├── feedback-worker/     Feedback relay fallback: Cloudflare Worker + Bark
├── docs/                Documentation and screenshots
├── scripts/             env.sh (toolchain), build.sh (one-step build)
├── gradle/              Version catalog and wrapper
└── dist/                Build output, gitignored
```

The build toolchain (JDK 17 / Android SDK / Gradle) is not in this repository. `scripts/env.sh` looks it up via the `AIR_TOOLS_ANDROID` environment variable, or falls back to the existing `JAVA_HOME` / `ANDROID_HOME`.
There is no `local.properties`, so nothing needs editing when switching machines.

## Documentation

| Document | Contents |
|---|---|
| [docs/usage.md](docs/usage.md) | Installation, permissions and vendor allowances, channel setup, call forwarding, verification checklist, troubleshooting |
| [docs/architecture.md](docs/architecture.md) | Modules, data flow, key decisions, security and privacy |
| [CHANGELOG.md](CHANGELOG.md) | Release history |

## Privacy

- Collection, filtering and queueing all happen on the device; **there is no self-hosted server and no account system**.
- Forwarded content passes through the channel you choose (Bark official server / Feishu / WeCom / DingTalk / Telegram / ntfy / your mailbox). Those third parties can see the content; for sensitive use, self-host Bark or use your own Webhook.
- Channel secrets are stored in plain SharedPreferences on the device. This is a known weakness; encrypted storage is planned.
- The device is not rooted, the app does not read other apps' data, and it only uses the system's public notification access.

## License

This project uses the **[PolyForm Noncommercial License 1.0.0](LICENSE)**. In short:

| | |
|---|---|
| ✅ Allowed | Use, modify, fork and share with others for personal learning / research / hobby projects |
| ✅ Allowed | Non-commercial organizations such as schools, charities, public-interest groups and government agencies |
| ❌ Not allowed | Any commercial purpose: selling, selling a service based on it, bundling into commercial products, or internal business use |
| 📌 Required | Keep the license text and the `Required Notice` copyright line when distributing |

**For commercial use, contact the author for a separate license.**

The summary above is translated from Chinese; the English text in [LICENSE](LICENSE) prevails.

## Disclaimer

- This software is provided “as is”, without warranty of any kind. Any consequence of forwarding failure, delay or loss is borne by the user.
- Call forwarding may incur carrier charges according to your plan.
- Follow local laws and carrier terms; do not use it to violate anyone's privacy or any law.
- Collecting other people's SMS or calls is illegal; this tool is only for **numbers registered to you**.

## Feedback

When opening an issue, include: phone model and OS version, app version, and the status and error text of the log entry.
For distinctive symptoms (e.g. not forwarding after lock screen), mention whether all three allowances in “Compatibility testing on two phones” are already applied.
