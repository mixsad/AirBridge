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
            version = "0.10.1",
            date = "2026-12-19",
            notes = """
                ### 改进

                - 局域网传文件的中性文案：App「传输」页与浏览器传输页不再默认另一台设备是 iPhone，统一显示为「另一台设备 / 另一台手机」，安卓之间互传时阅读更自然。
            """.trimIndent()
        ),
        ChangelogEntry(
            version = "0.10.0",
            date = "2026-12-19",
            notes = """
                ### 新增

                - **应用内下载并安装更新**：检查到新版本后，在更新弹层直接下载官网 APK，显示进度、已下载大小与百分比，支持取消下载和失败重试，不再需要跳转官网。
                - 下载完成后校验安装包的包名、版本号与签名是否和当前 App 一致，通过后才交给系统安装器。
                - 未授权「安装未知应用」时引导到系统授权页，授权后返回即可点「立即安装」；下载失败时仍保留官网手动下载入口。

                ### 改进

                - 历史更新日志更新为最近三个版本（0.10.0 / 0.9.1 / 0.9.0）。
            """.trimIndent()
        ),
        ChangelogEntry(
            version = "0.9.1",
            date = "2026-12-19",
            notes = """
                ### 新增

                - **历史更新日志**：设置页「版本」区域新增入口，点开即可查看最近三个版本的更新内容。当前版本带标记，更新说明按小标题、要点和段落排版，弹层内独立滚动。
                - 弹层底部可跳转到 GitHub 查看全部更新记录。
            """.trimIndent()
        )
    )
}
