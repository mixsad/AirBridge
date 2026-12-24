package com.airbridge.relay.send

import android.content.Context
import com.airbridge.relay.core.RelayEvent
import com.airbridge.relay.data.ChannelConfig

/** 参数输入时的额外防呆过滤。 */
enum class ParamInput {
    /** ntfy 主题名：只允许字母、数字、下划线和连字符。 */
    TOPIC
}

/** 通道配置的一个参数项，界面据此自动生成表单。 */
data class ParamSpec(
    val key: String,
    val label: String,
    val hint: String = "",
    val required: Boolean = true,
    val secret: Boolean = false,
    val input: ParamInput? = null
)

/** 配置教学里的一步：一步一句话，可以带一个可点的链接。 */
data class GuideStep(
    val text: String,
    val linkLabel: String? = null,
    val link: String? = null
)

sealed interface SendResult {
    data object Ok : SendResult
    data class Err(val message: String) : SendResult
}

interface Sender {
    val id: String
    val displayName: String
    val description: String

    fun params(): List<ParamSpec>

    /** 手把手的配置步骤，显示在配置弹层里，不让用户对着空表单发呆。 */
    fun guide(): List<GuideStep> = emptyList()

    /** 容易踩的坑。 */
    fun tip(): String? = null

    /**
     * 用户粘贴进来的值可能带多余内容（比如整条推送地址），这里清洗成真正要存的值。
     * 返回值和输入不同时，界面会提示"已自动取出"。
     */
    fun normalize(paramKey: String, value: String): String = value.trim()

    fun isConfigured(config: ChannelConfig): Boolean =
        params().filter { it.required }.all { !config.params[it.key].isNullOrBlank() }

    suspend fun send(context: Context, event: RelayEvent, config: ChannelConfig): SendResult
}
