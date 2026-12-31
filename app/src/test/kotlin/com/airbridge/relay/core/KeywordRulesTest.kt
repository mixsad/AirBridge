package com.airbridge.relay.core

import com.airbridge.relay.data.Rules
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class KeywordRulesTest {

    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    private fun sms(body: String, code: String? = null) =
        RelayEvent(EventType.SMS, "10086", "10086", body, code)

    private fun notification(title: String, body: String, pkg: String = "com.tencent.mm") =
        RelayEvent(EventType.NOTIFICATION, pkg, title, body)

    private fun call() =
        RelayEvent(EventType.CALL, "call", "来电", "10086")

    @Test fun legacyKeywordsBecomeSmsOnlyAndDoNotFilterNotifications() {
        val old = json.decodeFromString<Rules>(
            """{"notificationEnabled":true,"keywordInclude":["验证码"],"keywordExclude":["广告"]}"""
        )
        assertEquals(listOf("验证码"), old.smsKeywordInclude)
        assertEquals(listOf("广告"), old.smsKeywordExclude)
        assertFalse(old.notificationKeywordEnabled)
        assertTrue(old.notificationKeywordInclude.isEmpty())

        assertNotNull(RuleEngine.evaluate(sms("您的验证码是 123456"), old))
        assertNull(RuleEngine.evaluate(sms("您的快递已签收"), old))
        assertNull(RuleEngine.evaluate(sms("限时广告 验证码"), old))
        // 应用通知不受旧短信关键词影响
        assertNotNull(RuleEngine.evaluate(notification("微信", "晚上一起吃饭"), old))
        assertNotNull(RuleEngine.evaluate(notification("提醒", "这是一条广告"), old))
    }

    @Test fun smsKeywordsDoNotAffectNotificationsOrCalls() {
        val rules = Rules(
            notificationEnabled = true,
            smsKeywordInclude = listOf("银行"),
            smsKeywordExclude = listOf("退订")
        )
        assertNotNull(RuleEngine.evaluate(sms("招商银行入账 100 元"), rules))
        assertNull(RuleEngine.evaluate(sms("今晚一起吃饭"), rules))
        assertNull(RuleEngine.evaluate(sms("招商银行 退订回T"), rules))

        assertNotNull(RuleEngine.evaluate(notification("微信", "晚上一起吃饭"), rules))
        assertNotNull(RuleEngine.evaluate(notification("短信提醒", "退订"), rules))
        assertNotNull(RuleEngine.evaluate(call(), rules))
    }

    @Test fun notificationKeywordsOnlyApplyWhenEnabled() {
        val off = Rules(
            notificationEnabled = true,
            notificationKeywordEnabled = false,
            notificationKeywordInclude = listOf("验证码"),
            notificationKeywordExclude = listOf("广告")
        )
        assertNotNull(RuleEngine.evaluate(notification("微信", "晚上一起吃饭"), off))
        assertNotNull(RuleEngine.evaluate(notification("提醒", "这是一条广告"), off))

        val on = off.copy(notificationKeywordEnabled = true)
        assertNotNull(RuleEngine.evaluate(notification("银行", "入账 100 元 验证码"), on))
        assertNull(RuleEngine.evaluate(notification("微信", "晚上一起吃饭"), on))
        assertNull(RuleEngine.evaluate(notification("银行", "广告 验证码"), on))
        // 应用通知关键词不影响短信
        assertNotNull(RuleEngine.evaluate(sms("晚上一起吃饭"), on))
        assertNotNull(RuleEngine.evaluate(sms("这是一条广告"), on))
    }

    @Test fun notificationExcludeWorksWithoutInclude() {
        val rules = Rules(
            notificationEnabled = true,
            notificationKeywordEnabled = true,
            notificationKeywordExclude = listOf("撤回了一条消息")
        )
        assertNotNull(RuleEngine.evaluate(notification("微信", "在吗"), rules))
        assertNull(RuleEngine.evaluate(notification("微信", "对方撤回了一条消息"), rules))
    }

    @Test fun smsOnlyVerificationKeepsCodesAndExtraKeywordsButHonoursExclude() {
        val rules = Rules(
            smsOnlyVerification = true,
            smsKeywordInclude = listOf("银行"),
            smsKeywordExclude = listOf("退订")
        )
        assertNotNull(RuleEngine.evaluate(sms("【某应用】验证码 123456，5 分钟内有效", code = "123456"), rules))
        assertNull(RuleEngine.evaluate(sms("今晚一起吃饭"), rules))
        // 开启验证码模式后，仍可用包含词补充银行等关键短信
        assertNotNull(RuleEngine.evaluate(sms("招商银行入账 100 元"), rules))
        // 排除词优先级高于验证码与包含词
        assertNull(RuleEngine.evaluate(sms("验证码 123456 退订回T", code = "123456"), rules))
        assertNull(RuleEngine.evaluate(sms("招商银行 退订回T"), rules))
    }

    @Test fun smsOnlyVerificationWithEmptyIncludeDropsNonCodeSms() {
        val rules = Rules(smsOnlyVerification = true)
        assertNotNull(RuleEngine.evaluate(sms("验证码 123456", code = "123456"), rules))
        assertNull(RuleEngine.evaluate(sms("招商银行入账 100 元"), rules))
    }

    @Test fun newRulesRoundTripAndKeepLegacyStorageKeys() {
        val rules = Rules(
            notificationEnabled = true,
            smsKeywordInclude = listOf("验证码"),
            smsKeywordExclude = listOf("广告"),
            smsOnlyVerification = true,
            notificationKeywordEnabled = true,
            notificationKeywordInclude = listOf("验证码"),
            notificationKeywordExclude = listOf("撤回")
        )
        val encoded = json.encodeToString(rules)
        assertTrue(encoded.contains("\"keywordInclude\""))
        assertTrue(encoded.contains("\"keywordExclude\""))
        assertEquals(rules, json.decodeFromString<Rules>(encoded))
    }
}
