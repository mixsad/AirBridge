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
            version = "0.12.0",
            date = "2026-12-19",
            notes = """
                ### 新增

                - **全新液体玻璃界面**：低饱和柔和背景、半透明磨砂玻璃卡片、高光描边与顶部反光；主按钮改为低饱和雾蓝玻璃渐变。
                - **首次引导选择角色**：先选择这台手机是发送端还是接收端；选接收端会看到一页 ntfy 准备说明，提醒另一台发送端安卓也启用 ntfy 并填写同一套服务器和主题。
                - 所有按钮、卡片、圆形开关和列表项都增加明显的按压反馈。

                ### 改进

                - 底部标签按角色精简：发送端保留状态 / 传输 / 通道 / 规则 / 日志，接收端只保留消息 / 传输 / 日志。
                - 转发类型与各类开关统一颜色语义：蓝色表示已开启，白色 / 浅灰表示已关闭；不可用按钮改为中性灰白。
                - 发送端通道页点未启用通道右侧开关会直接打开配置页并预先开启。
                - 状态页移除快捷操作，「重走引导」移至设置页；修复点「启动服务」后界面不刷新的问题。
            """.trimIndent()
        ),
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
        )
    )
}
