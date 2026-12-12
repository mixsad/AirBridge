package com.airbridge.relay.send

import android.content.Context
import com.airbridge.relay.core.EventType
import com.airbridge.relay.core.RelayEvent
import com.airbridge.relay.data.ChannelConfig

/** ntfy（官方服务或自建）。 */
class NtfySender : Sender {

    override val id = "ntfy"
    override val displayName = "ntfy"
    override val description = "ntfy.sh 或自建 ntfy 服务"

    override fun params() = listOf(
        ParamSpec("server", "服务器地址", "默认 https://ntfy.sh"),
        ParamSpec("topic", "Topic", "订阅的主题名"),
        ParamSpec("token", "Access Token", "私有主题才需要，可留空", required = false, secret = true)
    )

    override fun guide() = listOf(
        GuideStep("在 iPhone 的 App Store 装 ntfy。", "官方文档", "https://docs.ntfy.sh/"),
        GuideStep("想一个别人猜不到的主题名，填到「Topic」，比如 my-airbridge-7x9k2。"),
        GuideStep("在 iPhone 的 ntfy 里点添加订阅，填同一个主题名。"),
        GuideStep("官方服务器是 https://ntfy.sh；自己搭的话在「服务器地址」填你的地址。")
    )

    override fun tip() = "主题名相当于密码，别用常见词，否则别人订阅同一个主题就能收到你的短信。"

    override suspend fun send(context: Context, event: RelayEvent, config: ChannelConfig): SendResult {
        val server = config.params["server"].orEmpty().ifBlank { "https://ntfy.sh" }.trimEnd('/')
        val topic = config.params["topic"].orEmpty()
        val token = config.params["token"].orEmpty()
        val urgent = event.code != null || event.type == EventType.CALL || event.type == EventType.MISSED_CALL

        val headers = buildMap {
            put("Title", event.title)
            put("Priority", if (urgent) "4" else "3")
            put("Tags", if (urgent) "rotating_light" else "iphone")
            if (token.isNotBlank()) put("Authorization", "Bearer $token")
        }

        val result = Http.postText("$server/$topic", event.body, headers)
        return if (result.ok) SendResult.Ok else SendResult.Err(result.describe())
    }
}
