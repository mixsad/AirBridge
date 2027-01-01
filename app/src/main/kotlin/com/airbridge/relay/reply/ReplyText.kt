package com.airbridge.relay.reply

import com.airbridge.relay.i18n.AppLanguage

/** 把发送端回传的失败原因码换成接收端当前语言的提示。 */
internal fun replyErrorText(reason: String?): String = when (reason) {
    ReplyProtocol.REASON_NOT_FOUND -> AppLanguage.translate("发送手机上的原通知已消失，无法快捷回复")
    ReplyProtocol.REASON_REDACTED -> AppLanguage.translate("通知内容被系统隐藏，无法确认要回复的会话")
    ReplyProtocol.REASON_UNSUPPORTED -> AppLanguage.translate("该通知不支持快捷回复")
    ReplyProtocol.REASON_LISTENER_OFF -> AppLanguage.translate("发送手机未开启通知读取或远程回复")
    ReplyProtocol.REASON_EXPIRED -> AppLanguage.translate("该消息已过期，无法回复")
    else -> AppLanguage.translate("回复失败，请在发送手机上重试")
}
