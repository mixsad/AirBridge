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
            version = "0.15.10",
            date = "2026-12-26",
            notes = """
                ### 新增

                - 设置页新增「一键恢复初始状态」：清除全部数据与权限并重新进入引导。
                - 接收端新增应用内新消息横幅，并修复系统通知只闪小图标不弹横幅的问题。

                ### 改进

                - 首页合并后台保活与放行卡片，完成后不再显示「去设置」；全局点击加入震动与按压反馈。
            """.trimIndent()
        ),
        ChangelogEntry(
            version = "0.15.9",
            date = "2026-12-26",
            notes = """
                ### 改进

                - 首次引导「后台放行」自动识别手机品牌与系统版本，按品牌给出对应权限步骤；电池优化、通知权限自动检查，其余步骤可一键跳到系统设置逐项确认。
            """.trimIndent()
        ),
        ChangelogEntry(
            version = "0.15.8",
            date = "2026-12-25",
            notes = """
                ### 修复

                - 呼叫转移适配 OPPO / 一加等机型：识别 MMI 无效失败原因，自动改为拨号盘确认，并清理号码格式、优先使用通话卡。
                - 补全各品牌后台保活引导：按本机品牌显示自启动、后台耗电、关闭省电与睡眠待机、锁屏保持网络和最近任务锁定步骤。
            """.trimIndent()
        )
    )
}
