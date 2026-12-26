package com.airbridge.relay.update

/** 应用内嵌的最近版本更新日志，设置页「历史更新日志」使用。 */
data class ChangelogEntry(
    val version: String,
    val date: String,
    val notes: String
)

object AppChangelog {

    /** 按时间倒序，只展示最近三个版本；手机端保持简短，详细内容放 GitHub Release。 */
    val recent: List<ChangelogEntry> = listOf(
        ChangelogEntry(
            version = "0.15.15",
            date = "2026-12-26",
            notes = """
                ### 改进

                - 官网启用新域名 airbridge.traesite.cn，应用内更新下载与长消息详情页同步切换。
            """.trimIndent()
        ),
        ChangelogEntry(
            version = "0.15.14",
            date = "2026-12-26",
            notes = """
                ### 新增

                - 支持转发通知里的图片和动图，接收端可在消息列表和详情查看图片，打开详情播放 GIF 动图。
                - 常见问题解答新增图片与动图转发说明，各通道适配情况一目了然。
            """.trimIndent()
        ),
        ChangelogEntry(
            version = "0.15.13",
            date = "2026-12-26",
            notes = """
                ### 改进

                - 设置页将「重走引导」和「恢复出厂设置」合并为一个卡片里的两个子菜单。
                - 新增「常见问题解答」，包含消息待发送、锁屏不转发、呼叫转移失败、通知不弹、Bark 内容异常、接收掉线等 9 组常见问题与解法。
            """.trimIndent()
        )
    )
}
