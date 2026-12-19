package com.airbridge.relay.update

/** 应用内嵌的最近版本更新日志，设置页「历史更新日志」使用。 */
data class ChangelogEntry(
    val version: String,
    val date: String,
    val notes: String
)

object AppChangelog {

    /** 按时间倒序，只展示最近三个版本。 */
    val recent: List<ChangelogEntry> = listOf(
        ChangelogEntry(
            version = "0.11.2",
            date = "2026-12-19",
            notes = """
                ### 修复

                - 修复 iPhone 收到的通知标题和正文变成字面量 `title` / `body` 的问题。
                - Bark 通道自动清洗服务器地址和 Device Key，避免误贴完整推送链接后拼出会被 Bark 路径兼容规则解析的 URL。
                - 自定义 Webhook 填的是 Bark 兼容推送地址时，自动识别 Device Key 并改用标准 `/push` JSON 接口发送。
                - 发送前再兜一层占位文字保护，避免异常事件把字面量 `title` / `body` 发出去。
            """.trimIndent()
        ),
        ChangelogEntry(
            version = "0.11.1",
            date = "2026-12-19",
            notes = """
                ### 修复

                - 修复部分安卓手机（尤其 Android 8 / 9 等旧版本）应用内更新时误报「安装包签名与当前版本不一致」的问题：改为优先直接解析 APK 内的 v2 签名证书并与当前已安装版本比对，PackageManager 读不到签名时也能正常校验并安装。
            """.trimIndent()
        ),
        ChangelogEntry(
            version = "0.11.0",
            date = "2026-12-19",
            notes = """
                ### 新增

                - **局域网传文件改为扫码连接**：「传输」页开启后直接出示二维码，另一台手机扫码即可连接，下方仍保留手动地址与配对码。
                - iPhone 用系统相机扫码会直接打开浏览器传输页并自动配对，不用手动输入配对码。
                - 安卓用 AirBridge「扫码连接另一台手机」扫码后直接进入 App 内接收页：可查看并下载对方共享的文件，也可选择文件直接发送，上传和下载都有进度提示，失败可重试。
                - 安卓浏览器扫码打开页面时提供「在 AirBridge 中打开」入口，通过深链回到 App 的传输页并自动连接。

                ### 改进

                - 配对后自动刷新对方共享的文件列表；无法扫码时仍可用地址和配对码手动连接。
                - 新增相机权限，仅用于扫描局域网传输二维码。
            """.trimIndent()
        )
    )
}
