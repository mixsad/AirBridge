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
            version = "0.15.11",
            date = "2026-12-26",
            notes = """
                ### 修复

                - 后台保活弹层支持完整滚动，修复剩余步骤看不到、点不到。
                - 后台权限改为真实自动检测，品牌专属项标为手动确认。
                - 修复通道测试成功后消息仍显示待发送；日志页会显示未启用通道、转发暂停和部分送达原因。
                - 底部弹层统一支持滚动，小屏和大字体下不再显示不全。
            """.trimIndent()
        ),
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
        )
    )
}
