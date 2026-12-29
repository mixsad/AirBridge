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
            version = "0.15.25",
            date = "2026-12-30",
            notes = """
                ### 新增

                - 桌面小组件：支持 2×1、4×1、4×2 自适应尺寸，自动适配发送端 / 接收端，可直接暂停转发、开启或关闭监听、开启或关闭接收。
                - 快捷设置磁贴：通知栏下拉快捷中心新增「AirBridge 监听」和「AirBridge 转发 / 接收」两个磁贴。
                - 常驻通知支持暂停转发 / 恢复转发、关闭接收 / 开启接收、关闭监听等快捷按钮。
                - 设置 → 快捷控制：可一键请求添加桌面小组件和磁贴。

                ### 修复

                - Android 12+ 从小组件或磁贴开启监听时通过透明中转页启动前台服务，避免后台启动被系统拦截。
            """.trimIndent()
        ),
        ChangelogEntry(
            version = "0.15.24",
            date = "2026-12-29",
            notes = """
                ### 修复

                - 钉钉机器人 Webhook 只粘贴 access_token 值（或 access_token=...、缺少 https:// 的钉钉地址）时，会自动补全完整 Webhook 地址并正常测试 / 发送；已有配置也会在发送前自动纠正。
                - 配置加签密钥时正确拼接 timestamp 与 sign；无效地址会给出明确中文提示。
            """.trimIndent()
        ),
        ChangelogEntry(
            version = "0.15.23",
            date = "2026-12-28",
            notes = """
                ### 新增

                - 跨设备快投：在「传输」页扫码绑定电脑后，同一 Wi-Fi 下电脑拖入的文件会自动保存到手机；也可以从相册、文件管理等应用把文件或文字分享到 AirBridge，直接快投给电脑。
                - 深色 / 浅色切换加入柔和过渡动画，界面颜色平滑渐变。

                ### 优化

                - 浏览器传输页换成粒子界面，上传时粒子随进度变化。
                - 电脑端同步到 0.15.23：全新粒子界面与跨设备快投，可在电脑端「设置 → 版本与更新」升级。
            """.trimIndent()
        )
    )
}
