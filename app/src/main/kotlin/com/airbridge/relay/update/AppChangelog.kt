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
            version = "0.15.30",
            date = "2027-01-01",
            notes = """
                ### 改进

                - 耗电与流畅度优化：不再强行锁定最高屏幕刷新率；粒子界面在静止或省电时自动降帧，触摸交互与切页时立即恢复满帧；极简模式背景与呼吸点降低绘制频率；后台快投与待发送队列改为退避重试，不再空转轮询。
                - 接收端新增「后台保活与放行」引导与未放行提示，锁屏或切后台后更不容易断开推送。
                - 常见问题新增两条教程：接收端只有打开 App 才收到推送、验证码短信收不到或转发不了（各品牌关闭验证码安全保护）。
            """.trimIndent()
        ),
        ChangelogEntry(
            version = "0.15.29",
            date = "2027-01-01",
            notes = """
                ### 新增

                - 远程回复：设置 → 消息 → 远程回复开启后，可在接收端或电脑端消息详情里直接回复已转发的短信与应用通知，由发送手机通过原通知快捷回复提交到原会话，不打开原应用；默认关闭。
                - 规则页关键词拆分：短信与 App 通知分别设置关键词，App 通知关键词默认关闭；新增「只转发验证码短信」，来电不受关键词影响。
            """.trimIndent()
        ),
        ChangelogEntry(
            version = "0.15.28",
            date = "2026-12-31",
            notes = """
                ### 修复

                - 修复 0.15.27 安装后设置里仍显示 0.15.26、检查更新反复提示、更新后版本号仍是 0.15.26 的问题；已安装 0.15.27 可直接在应用内更新到 0.15.28。
                - 修正设备信息附带 App 版本与历史更新日志「当前版本」标记。
            """.trimIndent()
        )
    )
}
