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
            version = "0.10.0",
            date = "2026-12-19",
            notes = """
                ### 新增

                - **应用内下载并安装更新**：检查到新版本后，在更新弹层直接下载官网 APK，显示进度、已下载大小与百分比，支持取消下载和失败重试，不再需要跳转官网。
                - 下载完成后校验安装包的包名、版本号与签名是否和当前 App 一致，通过后才交给系统安装器。
                - 未授权「安装未知应用」时引导到系统授权页，授权后返回即可点「立即安装」；下载失败时仍保留官网手动下载入口。

                ### 改进

                - 历史更新日志更新为最近三个版本（0.10.0 / 0.9.1 / 0.9.0）。
            """.trimIndent()
        ),
        ChangelogEntry(
            version = "0.9.1",
            date = "2026-12-19",
            notes = """
                ### 新增

                - **历史更新日志**：设置页「版本」区域新增入口，点开即可查看最近三个版本的更新内容。当前版本带标记，更新说明按小标题、要点和段落排版，弹层内独立滚动。
                - 弹层底部可跳转到 GitHub 查看全部更新记录。
            """.trimIndent()
        ),
        ChangelogEntry(
            version = "0.9.0",
            date = "2026-12-19",
            notes = """
                ### 新增

                - **局域网传文件**：底部新增「传输」页。备用机和主力机连在同一个 Wi-Fi 时，开启后显示局域网地址与 6 位配对码，iPhone 用 Safari 打开即可双向传文件，不用安装任何 App，也不经过任何服务器。
                - iPhone 端可以选择照片、视频或「文件」App 里的任意文件上传到备用机，支持多选、逐个进度显示，自动保存到「下载 / AirBridge」；备用机端可以选择文件共享给 iPhone，点一下即可下载。
                - 传文件安全：服务只在手动开启时运行，仅绑定 Wi-Fi 局域网 IPv4 地址；配对码验证成功后使用会话 token，限制配对失败次数；停止传输后地址和 token 立即失效。

                ### 改进

                - 大文件采用流式读写，不把整个文件读进内存；中文文件名、同名文件自动加序号、上传失败回滚、Android 9 及以下存储权限引导均已处理。
            """.trimIndent()
        )
    )
}
