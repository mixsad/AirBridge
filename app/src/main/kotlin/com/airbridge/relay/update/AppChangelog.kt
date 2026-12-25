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
            version = "0.15.8",
            date = "2026-12-25",
            notes = """
                ### 修复

                - 呼叫转移适配 OPPO / 一加等机型：识别 MMI 无效失败原因，自动改为拨号盘确认，并清理号码格式、优先使用通话卡。
                - 补全各品牌后台保活引导：按本机品牌显示自启动、后台耗电、关闭省电与睡眠待机、锁屏保持网络和最近任务锁定步骤。
            """.trimIndent()
        ),
        ChangelogEntry(
            version = "0.15.7",
            date = "2026-12-25",
            notes = """
                ### 新增

                - 华为 / 荣耀设备新增「鸿蒙后台保活」引导，3 步设置直达启动管理、电池设置，避免锁屏后掉服务。
            """.trimIndent()
        ),
        ChangelogEntry(
            version = "0.15.6",
            date = "2026-12-25",
            notes = """
                ### 修复

                - 锁屏收到短信时保持短时唤醒，减少深睡或后台网络受限时转发卡住。
                - 补充华为 / 荣耀省电与启动管理的设置路径提示。
            """.trimIndent()
        )
    )
}
