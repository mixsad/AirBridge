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
            version = "0.15.6",
            date = "2026-12-25",
            notes = """
                ### 修复

                - 锁屏收到短信时保持短时唤醒，减少深睡或后台网络受限时转发卡住。
                - 补充华为 / 荣耀省电与启动管理的设置路径提示。
            """.trimIndent()
        ),
        ChangelogEntry(
            version = "0.15.5",
            date = "2026-12-25",
            notes = """
                ### 新增

                - 日志页新增「清除日志」按钮，只清除已结束记录，待发送消息会保留。
            """.trimIndent()
        ),
        ChangelogEntry(
            version = "0.15.4",
            date = "2026-12-25",
            notes = """
                ### 改进

                - 手机更新内容只保留核心要点，不再显示下载文件、安装教程等无关信息。
            """.trimIndent()
        )
    )
}
