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
        ),
        ChangelogEntry(
            version = "0.15.22",
            date = "2026-12-28",
            notes = """
                ### 新增

                - 首次进入主界面时，右侧边缘会浮出一道很淡的光轻轻滑过再消失，提示可以左右横滑切页；只出现一次。

                ### 优化

                - 粒子动画全程跟随屏幕刷新率，120Hz 屏幕按 120fps 渲染，静止时的呼吸与波动不再降到 30fps。
                - 优化粒子绘制：缓存光晕画刷、预计算截面频率，切换页面和滚动时更跟手、更丝滑。
                - 回到前台时重新确认最高刷新率显示模式，兼容更多高刷机型。
            """.trimIndent()
        ),
        ChangelogEntry(
            version = "0.15.21",
            date = "2026-12-27",
            notes = """
                ### 新增

                - 主导航支持左右全屏横滑切换页面，页面、底部导航和粒子随手指跟手移动；点击标签仍有过渡动画。
                - 规则页直接显示已选应用名单，可展开查看全部；点开可按「全部 / 已选」切换、搜索应用名或包名并点按移除。

                ### 修复

                - Bark 通道粘贴 Bark 首页的示例命令、JSON 或「地址和密钥」时也能正确取出 Device Key。
                - Bark 提示 failed to get device token 时，会说明怎么重新复制正确的密钥。
            """.trimIndent()
        )
    )
}
