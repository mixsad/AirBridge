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
            version = "0.11.3",
            date = "2026-12-19",
            notes = """
                ### 修复

                - 进一步修复部分旧机型（如荣耀 8x 等 Android 8 / 9 系统）应用内更新仍误报「安装包签名与当前版本不一致」的问题：当系统取不到签名证书、无法完成预检时不再拦截，直接交给系统安装器做强制签名校验；只有两边都能取到证书且确实不一致时才拦截。
            """.trimIndent()
        ),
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
        )
    )
}
