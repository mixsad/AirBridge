package com.airbridge.relay.send

/** ntfy 主题名只允许字母、数字、下划线和连字符，输入与保存统一走这里。 */
object NtfyTopic {

    /** 输入时直接丢掉非法字符，避免把 ¥ 之类的符号带进主题名。 */
    fun filterInput(raw: String): String = buildString {
        raw.forEach { ch ->
            if (ch in 'A'..'Z' || ch in 'a'..'z' || ch in '0'..'9' || ch == '_' || ch == '-') append(ch)
        }
    }

    /** 粘贴或历史配置里的非法片段合并成 -，与接收端的清洗规则保持一致。 */
    fun normalize(raw: String): String =
        raw.trim().replace(Regex("[^A-Za-z0-9_-]+"), "-").trim('-')
}
