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
            version = "0.15.4",
            date = "2026-12-25",
            notes = """
                ### 改进

                - 手机更新内容只保留核心要点，不再显示下载文件、安装教程等无关信息。
            """.trimIndent()
        ),
        ChangelogEntry(
            version = "0.15.3",
            date = "2026-12-25",
            notes = """
                ### 改进

                - 引导页右上角新增语言切换，首次打开就能换语言。
                - 接收端只需选择 iPhone 或安卓手机，不预设接收方式。
                - 手机更新日志精简为要点摘要。
            """.trimIndent()
        ),
        ChangelogEntry(
            version = "0.15.2",
            date = "2026-12-25",
            notes = """
                ### 修复

                - 输入框不再被键盘遮挡，滚动动画统一。
                - 接收端保存有明确提示，关闭后仍留在接收界面。
                - 局域网传输更稳定，减少网络切换导致连不上。
                - 引导按接收端是 iPhone 还是安卓给出对应步骤。
            """.trimIndent()
        )
    )
}
