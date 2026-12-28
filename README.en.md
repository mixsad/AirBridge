# AirBridge

[简体中文](README.md) | **English**

Forward **SMS / verification codes / app notifications / missed calls** from an Android spare phone to your iPhone, another Android phone, or your computer (macOS / Windows). The desktop app now has a brand-new particle interface and Quick Drop — drag files in or share from your phone to send them straight across — plus QR-scanned file transfer both ways over your own Wi-Fi.

![license](https://img.shields.io/badge/license-PolyForm%20Noncommercial%201.0.0-blue)
![platform](https://img.shields.io/badge/Android-5.0%2B-3DDC84)
![desktop](https://img.shields.io/badge/Desktop-macOS%20%7C%20Windows-3565CC)
![version](https://img.shields.io/badge/version-0.15.23-lightgrey)

<p align="center">
  <img src="docs/images/app-status-01519.jpg" width="30%" alt="AirBridge 0.15.19 particle status screen">
  <img src="docs/images/app-settings-01519.jpg" width="30%" alt="Settings → Appearance: dark / light / system and Minimal mode">
  <img src="docs/images/app-transfer-01519.jpg" width="30%" alt="LAN transfer screen with QR code, address and 6-digit pairing code">
</p>
<p align="center">
  <b>Website: <a href="https://airbridge.traesite.cn">airbridge.traesite.cn</a></b>
  &nbsp;·&nbsp;
  <a href="https://github.com/mixsad/AirBridge/releases">Download APK / Desktop</a>
</p>

<p align="center">
  <img src="docs/images/desktop-messages.png" width="49%" alt="AirBridge Desktop: new particle interface and message list">
  <img src="docs/images/desktop-transfer.png" width="49%" alt="AirBridge Desktop: Quick Drop and transfer progress">
</p>

## What's new in 0.15.23

[Download the 0.15.23 APK](https://github.com/mixsad/AirBridge/releases/download/v0.15.23/AirBridge-debug.apk) · [Desktop packages and checksums](https://github.com/mixsad/AirBridge/releases/tag/v0.15.23)

- **New particle interface on desktop**: the Agent panel on the left shows live state as a continuous signal wave — listening, receiving, sending and reconnecting each have their own shape and rhythm. The window now uses top navigation, with a light / dark toggle in the top-right corner.
- **Quick Drop across devices**: in Desktop → Transfer → Quick Drop, show the QR code and bind your phone; files dropped on the computer land directly on the phone, and the phone can send files back the same way. On the phone, Transfer → Quick Drop pairs with the computer, receives its files automatically and shows progress.
- **Share to AirBridge from any Android app**: share a file or text from Photos, Files or any other app to AirBridge to drop it straight onto the paired computer.
- **Softer dark / light switching**: switching between dark, light and follow-system now cross-fades interface colours smoothly.
- Desktop's Transfer page now separates “Quick Drop” from “Temporary transfer”, the Pairing page is renamed “Message pairing”, and the browser transfer pages on phone and desktop use the particle interface too.

## 0.15.22 update

- **First-run swipe glow**: the first time you enter the main screen, a faint glowing light bar appears along the right edge, drifts slightly inward and dissolves. No text, no arrows, no touch blocking, shown only once; works in the particle interface and Minimal mode.
- **120fps particles**: the idle ~30fps throttle is gone. Particle breathing, transitions and scrolling follow the display refresh rate all the way up to 120fps, with a cached halo brush, precomputed section frequencies and more reliable high-refresh-rate mode selection on resume.

## 0.15.21 update

- **Full-screen swipe between tabs**: swipe left or right anywhere on the main pages to switch tabs. The pages, the bottom tab indicator and the particles follow your finger with a subtle scale and fade; tapping a tab keeps its transition animation. Works in the particle interface, Minimal mode, sender and receiver.
- **Selected apps on the Rules page**: the Rules page previews the chosen apps (first 4 by default, expandable to all). Tap the list to open the “Selected” view with All / Selected N, search by app name or package, and tap to remove; the picker also gains a search button and a selected-only filter.
- **Easier Bark key pasting**: paste an entire curl command or JSON from the Bark home example card and AirBridge still extracts the Device Key. When Bark returns `failed to get device token`, the app explains where to copy the key (“Copy Key” / “Copy Address and Key” on Bark's home page) and reminds self-hosted users to check that the server matches the key.

## 0.15.20 update

- AirBridge now installs on **Android 5.0 and later**, including Android 7. On Android 5.0 through 7.1, confirm call forwarding changes in the dialer. Scheduled switching requires Android 8.0 or later.
- **Quiet hours** can repeat on workdays, rest days, weekdays, weekends or specific days of the week. Existing schedules still run daily. Overnight intervals follow the day they start.
- Workdays and rest days account for mainland China's holidays and weekend workdays for 2025–2027 offline. Other years use Monday through Friday as workdays.

## Recent interface and feature updates

- **New particle interface**: idle, connected, paused and disconnected are no longer just icons — one breathing cloud of particles changes form with the state. Switch pages and the particles stay in place and reshape while lists glide out from their centre.
- **Dark by default**: the app opens in dark mode after install. Switch between dark, light and follow-system in Settings → Appearance.
- **Minimal mode**: also in Settings → Appearance. Turn it on to go back to the original list interface, turn it off to return to particles. The main screen restarts on switch; no data is cleared.
- **Redrawn envelope icon**: the same blue-and-white gradient line envelope with refined proportions, corners and strokes, updated across Android, the website and the desktop app.
- **Encrypted Bark push (since 0.15.17)**: add a key to the Bark channel and pushes are sent as AES-256-GCM ciphertext — the Bark server cannot read the body. A “Save to Bark history” toggle and an auto-expiry time keep verification codes out of long-term history.
- **Full URLs in update notes**: since 0.15.19, links in release notes are no longer truncated.

## Why this exists

Many people carry two phones, or more: a primary phone, a spare, a work phone, or one with an extra SIM.
You can't always carry two or three heavy phones with you. If your primary phone is an iPhone, the Android spare often sits in a drawer, a car, or at home.

So I built this app: leave the Android spare somewhere with power and a network, and it forwards incoming SMS, verification codes, notifications and calls to your iPhone. You only carry the iPhone and never miss a message. The same AirBridge can now mirror messages to your computer (macOS / Windows) at the same time.

- **Calls**: handled by carrier call forwarding on the carrier side — **it works even when the Android phone is powered off**.
- **SMS / notifications / missed-call alerts**: collected by the app and pushed to your iPhone or another Android phone.
- **No custom app on iPhone**: Bark is enough; the email channel also feeds iOS 17+ autofill.
- **No extra app on an Android receiver either**: install the same APK, choose “Receiver” on first launch, and use the built-in ntfy receiver.

## Features

- **SMS forwarding**: dual SIM, long SMS reassembly, automatic verification-code detection; full text and codes can be copied or opened from the push.
- **App notification forwarding**: pick apps from an icon grid to forward or block (“Forward selected” / “Block selected” one-tap switch), with keyword filters and quiet hours; the Rules page shows the chosen apps, expandable to all, searchable by name or package and removable with a tap.
- **Incoming and missed call alerts**: call notifications include call time, number region and missed-call ring duration. Region lookup uses built-in offline data; no network, no number upload. Customize which fields are shown with live preview under “Status → Call alerts → Call notification details”.
- **9 sending channels**: Bark, Feishu, WeCom, DingTalk, Telegram, ntfy, **Desktop**, Email SMTP, and custom Webhook.
- **Encrypted Bark push (0.15.17+)**: the Bark channel accepts an AES-256-GCM key (16 / 24 / 32 characters map to AES-128/192/256; 32 recommended) and then sends ciphertext only. “Save to Bark history” can be turned off (isArchive=0), and “Auto-expiry” removes notifications after a chosen time (ttl). Pasting “Address and Key”, a full push URL, an example command or JSON from Bark's home page still extracts the Device Key.
- **Android → Android**: install the same APK on the receiver, choose “Receiver” on first launch, and enter the same ntfy server and topic — no separate ntfy client needed. The guide reminds you to enable ntfy on the sender too; the receiver skips SMS and phone permissions.
- **Carrier call forwarding**: activate / check / cancel, supporting unconditional and no-answer forwarding, with scheduled switching on Android 8.0 and later.
  “Cancel” attempts to clear all four forwarding types (unconditional / no answer / busy / unreachable).
- **Pause forwarding**: stop all outgoing messages with one tap; collection and queue are kept and flushed on resume.
- **One-tap stop listening**: tap “Stop listening” on the status screen to stop the foreground service, remove the persistent notification, and stop reading SMS / notifications / calls. Tap “Start listening” to resume; stays off after app or phone restarts.
- **Retry on failure, offline resend, forwarding log**, and a phone notification when messages cannot be sent.
- **7-step first-run guide**, showing only the current task on each step; the status screen keeps showing “Next step” afterwards.
- **Hide from recents**: the app disappears from the recent tasks list so a casual “clear all” won't kill it. Reopen from the launcher anytime; the setting persists across restarts.
- **Full content and links**: received messages and forwarding logs can be opened to read the full text, and links in the body open in the browser. On an Android receiver, tapping a notification jumps straight to the message detail; on iPhone, long notifications open a read-only detail page via Bark (content is decoded locally from the link fragment and never uploaded).
- **LAN file transfer**: connect both phones to the same Wi-Fi, open “Transfer” to show a QR code, and scan it from the other phone to send photos, videos and files both ways. iPhone opens a browser page from the camera scan and pairs automatically (**no app needed**); Android uses “Scan to connect” in AirBridge; you can also enter the address and 6-digit pairing code manually. Tap a received file to install it with the system installer or open it in the phone's default app. No server is involved; closing transfer invalidates the connection immediately.
- **Quick Drop across devices (0.15.23+)**: scan the QR code in Phone → Transfer → Quick Drop to pair your computer; files dropped on Desktop → Quick Drop are saved automatically on the phone over the same Wi-Fi and can be paused anytime. Sharing a file or text to AirBridge from any app also drops it straight onto the computer. No server involved.
- **AirBridge Desktop**: available for macOS (separate Apple Silicon and Intel builds) and Windows 64-bit. Open the pairing page on your computer to show a QR code, then scan it from Channels → Desktop in the Android app; messages arrive on both your main phone and your computer at the same time. The desktop app also has LAN file transfer (scan or enter the address to exchange files with your phone), Quick Drop (drop files straight onto your phone), a particle interface with light / dark switching, in-app update check/download/install, a direct link to the open-source repository, and a contact form.
- **Settings**: in-app update check with direct APK download from the official site (visible progress, signature verification, then the system installer), update history (last three versions), dark / light / follow system (dark by default), Minimal mode, hide from recents, author & license, feature requests.
- **Particle interface**: idle, connected, paused and disconnected are expressed by one set of particles that stay in place and reshape between pages; swipe left or right for full-screen tab switching with the pages, tab indicator and particles following your finger; particle animation follows the display refresh rate (up to 120fps), and a faint glow on the right edge hints at swiping on first entry; turn on “Minimal mode” to go back to the original list interface.
- **Multilingual UI**: Simplified Chinese, English, 日本語, 한국어, Español, Français, Deutsch, Русский and Português; switch anytime in Settings → Appearance → Language.
- **Choose a role on first launch**: the sender keeps Status / Transfer / Channels / Rules / Logs; the receiver keeps Messages / Transfer / Logs. You can re-run the guide later in Settings → General.

## Supported channels

| Channel | Best for | Notes |
|---|---|---|
| **Bark** | iPhone users, recommended | Free, self-hostable; supports **AES-256-GCM encrypted push**, history toggle and auto-expiry (0.15.17+) |
| **Desktop** | People who want messages on their computer | Scan to pair AirBridge Desktop; AES-256-GCM encrypted; works alongside your main phone channel |
| **Email SMTP** | System-level autofill | iOS 17+ shows verification codes above the keyboard |
| **Feishu / WeCom / DingTalk** | People already using them | Group custom bot webhooks |
| **Telegram** | People who can access Telegram | Requires a Bot Token and chat id |
| **ntfy** | Self-hosting or avoiding third-party push | Topic name acts as password — pick an unguessable one; Android receivers use AirBridge's built-in receiver |
| **Custom Webhook** | Connecting your own service | POST JSON, supports HMAC-SHA256 signing |

Every channel has **step-by-step setup instructions and official documentation links** inside the app — not just an empty form.

## AirBridge Desktop

<p align="center">
  <img src="docs/images/desktop-icon.png" width="96" alt="AirBridge app icon">
</p>

AirBridge now has a desktop app for macOS (separate Apple silicon and Intel builds) and Windows 64-bit, with a brand-new particle interface and top navigation since 0.15.23:

<p align="center">
  <img src="docs/images/desktop-pairing.png" width="82%" alt="AirBridge Desktop message pairing: new particle interface and QR pairing">
</p>

- **Scan to pair**: open the Pairing tab at the top (Message pairing) to show a QR code, then scan it from Channels → Desktop in AirBridge on your phone — no server, topic, or password to type. Messages are encrypted with AES-256-GCM, so the public ntfy relay only sees ciphertext.
- **Delivered alongside your main phone**: enable both the main phone channel and Desktop at once; messages go to both in parallel. Messages are grouped by day with type filters, search and one-tap code copy.
- **Particle interface**: the Agent panel on the left is a continuous signal wave that changes shape and rhythm with listening, receiving, sending and reconnecting; the window now uses top navigation with a light / dark toggle in the top-right corner.
- **Quick Drop**: show the QR code in Transfer → Quick Drop and scan it from Phone → Transfer → Quick Drop to bind. Files dropped anywhere in the desktop window are saved straight onto the phone, and files or text shared to AirBridge on the phone drop onto the computer — LAN only.
- **Temporary transfer**: Transfer → Temporary transfer and the browser transfer pages can host a LAN transfer session with a QR code and address that your phone can scan or open in a browser; you can also paste the address and 6-digit code shown on the phone to connect the other way. Choose where received files are saved.
- **In-app updates**: check the latest GitHub release in Settings, read the notes, then download, verify, and install the package inside the app with an automatic restart.
- **Author & feedback**: open the GitHub repository and issue tracker directly from Settings, or send feature requests / custom app ideas to the author.

Download from [GitHub Releases](https://github.com/mixsad/AirBridge/releases) (`AirBridge-Desktop-<version>-mac-arm64.zip`, `mac-x64.zip`, or `win-x64.zip`). The macOS archive includes `AirBridge.app` plus an illustrated `安装教程.html` and a text `安装教程.txt`: drag the app into Applications, then allow it once in System Settings → Privacy & Security → Security → Open Anyway. On Windows, if SmartScreen appears, choose "More info → Run anyway".

## Download & upgrade

- **Website**: <https://airbridge.traesite.cn> (Chinese and English pages; APK and desktop downloads live here)
- **GitHub Releases**: <https://github.com/mixsad/AirBridge/releases>
- Android APK: current version **0.15.23**, about 22 MB, requires **Android 5.0 or newer**; the sender, the receiver and LAN transfer all use the same APK.
- Desktop: `mac-arm64` (Apple silicon), `mac-x64` (Intel Macs), `win-x64` (Windows 64-bit).

> **Upgrading from an older version? The previous domain is gone.**
> On 0.15.14 and earlier, [download the 0.15.23 APK](https://github.com/mixsad/AirBridge/releases/download/v0.15.23/AirBridge-debug.apk) in your phone browser and install it over the existing app.
> On 0.15.15 and later, use Settings → Version → Check for updates.

In-app update on 0.15.15+: fetch the latest GitHub Release → tap “Download and install” → the APK is downloaded from the official site → signature verified → system installer opens (the first time you'll be asked to allow “install unknown apps”).
The desktop app checks for updates under Settings → Version & updates, verifies the package and replaces itself on restart.

## Quick start

### 1. Install on the Android phone

[Download the APK for Android 5.0 and later](https://github.com/mixsad/AirBridge/releases/download/v0.15.23/AirBridge-debug.apk) or build it with the commands below.

```bash
bash scripts/build.sh        # output: dist/AirBridge-debug.apk
```

Allow “Install unknown apps” on the phone before installing.

### 2. Follow the guide

Open the app; the 7-step guide runs in order: Welcome → Basic permissions → Notification access → Background access → Push channel → Call forwarding → Done.
It takes about 3 minutes and sends a test push to confirm your iPhone receives it.

### 3. Configure a receiver

- **Bark** (recommended): install Bark from the App Store on the iPhone, open Bark, tap the menu next to “Copy” on its home page and choose “Copy Key” or “Copy Address and Key”, then paste it here. Pasting a full push URL, an example command or JSON also extracts the Device Key.
  To encrypt verification codes: open Bark home → Push Encryption, choose AES256 + GCM and enter a 32-character random key (e.g. the output of `openssl rand -hex 16`); then put the same key into the “Encryption key” field of AirBridge's Bark channel and save. Leave IV on automatic — it doesn't need to match.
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

Connect both phones to the same Wi-Fi to send photos, videos and files to each other:

1. On one phone, open the “Transfer” tab, tap “Enable LAN transfer”, and a QR code appears (the address and 6-digit pairing code are shown below as well).
2. Scan from the other phone: on iPhone, the system camera opens a browser page and pairs automatically (no app required); on Android, tap “Scan to connect” on the Transfer tab to enter the in-app receiver; you can also open the address in a browser and enter the pairing code.
3. Pick files on the other phone to upload; they are saved automatically to “Download / AirBridge” on the target phone. After one side shares files with “Choose files” on the Transfer tab, the other side can download them with a tap.

Traffic stays on the LAN and never passes through a server. Stopping “Transfer” on the hosting phone invalidates the address immediately. Keep the browser page in the foreground while transferring.

### 6. Desktop app (optional)

AirBridge Desktop is available for macOS and Windows:

1. Download the matching package from [Releases](https://github.com/mixsad/AirBridge/releases): `mac-arm64` for Apple Silicon, `mac-x64` for Intel Macs, or `win-x64` for Windows. Unzip and open AirBridge Desktop, then open the Pairing tab at the top to show the QR code.
2. On your phone: AirBridge → Channels → Desktop → Scan to pair. The channel is enabled automatically and can run alongside your main phone channel, so messages go to both at once.
3. The Transfer tab at the top works with the phone’s Transfer page: Quick Drop is selected by default — show its QR code to bind, then drop files anywhere in the window to send them straight to your phone (or share files/text from your phone back to the computer). Switch to Temporary transfer to host a LAN session with a QR code and address that your phone can scan or open in a browser; you can also paste the address and 6-digit pairing code shown on the phone to connect the other way.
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

- **Appearance**: dark (default) / light / follow system, applied instantly; “Minimal mode” below returns to the original list interface (restarts the main screen, keeps your data); language (9 languages) sits right after that.
- **Help**: FAQ, re-run the guide, factory reset.
- **Version**: current version and package name; “Check for updates” reads the latest GitHub Release, shows the summary in a sheet and “Download and install” (on 0.15.15+ the APK comes from the official site, signature is verified, then the system installer opens); “Changelog” lists the last three versions with a link to GitHub for the full history.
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
│       ├── update/      Update check: GitHub Release + version comparison + changelog
│       ├── feedback/    Feature request feedback: Worker relay + mail fallback
│       ├── work/        WorkManager fallback tasks
│       ├── service/     Foreground service, boot receiver
│       ├── telephony/   Call forwarding
│       ├── ui/          Interface (particle UI / Minimal mode, settings, theme, language)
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

- Collection, filtering and queueing all happen on the device; **there is no author server and no account system**.
- Forwarded content passes through the channel you choose (Bark official server / Feishu / WeCom / DingTalk / Telegram / ntfy / your mailbox). Those third parties can normally see the content; with **Bark encrypted push** they only see ciphertext, and you can always self-host Bark or use your own Webhook.
- LAN file transfer connects directly inside your own Wi-Fi and never touches a server.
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
