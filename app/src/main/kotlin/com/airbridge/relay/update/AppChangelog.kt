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
            version = "0.15.28",
            date = "2026-12-31",
            notes = """
                ### 修复

                - 修复 0.15.27 安装后设置里仍显示 0.15.26、检查更新反复提示、更新后版本号仍是 0.15.26 的问题；已安装 0.15.27 可直接在应用内更新到 0.15.28。
                - 修正设备信息附带 App 版本与历史更新日志「当前版本」标记。
            """.trimIndent()
        ),
        ChangelogEntry(
            version = "0.15.27",
            date = "2026-12-30",
            notes = """
                ### 新增

                - 传输页「发送文字」：输入文字后选一个已启用的通道，一键发到主力机或电脑，最多 1000 字。
                - 消息附带设备信息：设置 → 消息 → 附带设备信息，转发消息末尾附上发送机型和系统版本，主力机一眼认出发消息的备用机；可分别开关机型、系统版本和 App 版本，带实时预览，默认开启。
                - 隐藏前台通知（Android 13 及以上）：在通知栏滑掉常驻通知后不再弹出，服务和监听仍在后台运行。
            """.trimIndent()
        ),
        ChangelogEntry(
            version = "0.15.26",
            date = "2026-12-30",
            notes = """
                ### 返回导航

                - 设置、呼叫转移和设置内的弹层统一使用左上角返回按钮。滚动时按钮固定在顶部，粒子界面和极简模式均可使用。
                - 从设置重走引导时，第一步可以直接返回设置。按钮和系统返回手势逐层返回。
            """.trimIndent()
        )
    )
}
