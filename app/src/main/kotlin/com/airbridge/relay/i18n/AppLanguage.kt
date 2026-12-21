package com.airbridge.relay.i18n

import android.content.Context
import android.content.res.Configuration
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.util.Locale

/** 设置页「语言」里的一个选项。 */
data class LangOption(
    val code: String,
    val nativeName: String
)

/**
 * 应用内多语言：界面文字不依赖 Android 资源，而是在渲染时按当前语言查表替换。
 * 这样不用改动大量页面代码，也能在切换语言后立即生效；默认中文不做任何替换。
 */
object AppLanguage {

    const val ZH = "zh"
    const val DEFAULT = ZH

    val options: List<LangOption> = listOf(
        LangOption(ZH, "简体中文"),
        LangOption("en", "English"),
        LangOption("ja", "日本語"),
        LangOption("ko", "한국어"),
        LangOption("es", "Español"),
        LangOption("fr", "Français"),
        LangOption("de", "Deutsch"),
        LangOption("ru", "Русский"),
        LangOption("pt", "Português")
    )

    private val supported = options.map { it.code }.toSet()

    var current: String by mutableStateOf(ZH)
        private set

    private var appContext: Context? = null
    private val tables = HashMap<String, LangTable>()

    @Serializable
    private data class RawTable(
        val exact: Map<String, String> = emptyMap(),
        val patterns: List<List<String>> = emptyList()
    )

    private class LangTable(
        val exact: Map<String, String>,
        val patterns: List<Pair<Regex, String>>
    )

    private val json = Json { ignoreUnknownKeys = true }

    fun normalize(code: String?): String {
        val clean = code.orEmpty().trim().lowercase(Locale.ROOT).substringBefore('-')
        return if (clean in supported) clean else DEFAULT
    }

    fun displayName(code: String): String =
        options.firstOrNull { it.code == normalize(code) }?.nativeName ?: options.first().nativeName

    /** 读取设置里的语言并应用到全局；由 Application 启动时调用。 */
    fun init(context: Context, code: String) {
        appContext = context.applicationContext
        apply(normalize(code), persistLocale = false)
    }

    /** 切换语言：更新全局状态，界面文字立即重绘，下次启动沿用。 */
    fun set(context: Context, code: String) {
        appContext = context.applicationContext
        apply(normalize(code), persistLocale = true)
        val locale = Locale.forLanguageTag(tagOf(current))
        runCatching {
            val config = Configuration(context.resources.configuration)
            config.setLocale(locale)
            context.resources.updateConfiguration(config, context.resources.displayMetrics)
        }
    }

    private fun apply(code: String, persistLocale: Boolean) {
        val next = normalize(code)
        current = next
        if (next != ZH) ensureTable(next)
        if (persistLocale) {
            val locale = Locale.forLanguageTag(tagOf(next))
            Locale.setDefault(locale)
            appContext?.let { ctx ->
                runCatching {
                    val config = Configuration(ctx.resources.configuration)
                    config.setLocale(locale)
                    ctx.resources.updateConfiguration(config, ctx.resources.displayMetrics)
                }
            }
        }
    }

    private fun tagOf(code: String): String = when (code) {
        "zh" -> "zh-CN"
        "pt" -> "pt"
        else -> code
    }

    /** 启动时把已保存的语言套到 Context 上，让系统对话框等也跟随应用语言。 */
    fun wrap(base: Context): Context {
        val code = runCatching {
            base.getSharedPreferences("airbridge", Context.MODE_PRIVATE).getString("language", ZH)
        }.getOrNull().orEmpty().ifBlank { ZH }
        val clean = normalize(code)
        val locale = Locale.forLanguageTag(tagOf(clean))
        Locale.setDefault(locale)
        val config = Configuration(base.resources.configuration)
        config.setLocale(locale)
        return base.createConfigurationContext(config)
    }

    private fun ensureTable(code: String) {
        if (tables.containsKey(code)) return
        val ctx = appContext ?: return
        val raw = runCatching {
            ctx.assets.open("i18n/$code.json").bufferedReader(Charsets.UTF_8).use { it.readText() }
        }.getOrNull() ?: return
        val parsed = runCatching { json.decodeFromString<RawTable>(raw) }.getOrNull() ?: return
        val patterns = parsed.patterns
            .mapNotNull { entry ->
                if (entry.size < 2) return@mapNotNull null
                val regex = runCatching { Regex(entry[0]) }.getOrNull() ?: return@mapNotNull null
                regex to entry[1]
            }
            .sortedByDescending { it.first.pattern.length }
        tables[code] = LangTable(parsed.exact, patterns)
    }

    private fun hasChinese(text: String): Boolean {
        for (ch in text) {
            if (ch in '\u4e00'..'\u9fff') return true
        }
        return false
    }

    /** 翻译界面源文案；没有对应词条时原样返回。 */
    fun translate(text: String): String {
        val code = current
        if (code == ZH || text.isEmpty() || !hasChinese(text)) return text
        val table = tables[code] ?: return text
        table.exact[text]?.let { return it }
        for ((regex, template) in table.patterns) {
            val match = regex.matchEntire(text) ?: continue
            if (!template.contains('{')) return template
            val groups = match.groupValues
            return Regex("\\{(\\d+)\\}").replace(template) { m ->
                val index = m.groupValues[1].toIntOrNull() ?: -1
                if (index in 1 until groups.size) groups[index] else m.value
            }
        }
        return text
    }
}
