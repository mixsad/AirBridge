package com.airbridge.relay.util

import android.content.Context

/**
 * 离线号码归属地查询：内置号段数据，不联网、不上传号码。
 *
 * 只覆盖中国大陆 11 位手机号的 7 位号段，返回「省 市 运营商」；查不到返回 null。
 */
object PhoneArea {

    private const val ASSET = "phone_area.bin"
    private const val MAGIC = "ABPA"
    private val lock = Any()

    private class Table(
        val regions: Array<String>,
        val prefixes: IntArray,
        val regionIndex: ShortArray,
        val carriers: ByteArray
    )

    @Volatile
    private var table: Table? = null

    /** 查询号码归属地，如「广东 深圳 移动」；非大陆手机号或号段未知时返回 null。 */
    fun lookup(context: Context, number: String?): String? {
        val prefix = mobilePrefix(number ?: return null) ?: return null
        val data = ensure(context) ?: return null
        val index = java.util.Arrays.binarySearch(data.prefixes, prefix)
        if (index < 0) return null
        val region = data.regions.getOrNull(data.regionIndex[index].toInt() and 0xFFFF) ?: return null
        val carrier = carrierName(data.carriers[index].toInt()) ?: return region
        return "$region · $carrier"
    }

    /** 是否像大陆手机号（11 位、1 开头）；用于判断未知号段要不要显示「归属地：未知」。 */
    fun looksLikeMobile(number: String?): Boolean {
        if (number == null) return false
        return mobilePrefix(number) != null
    }

    /** 清洗 +86 / 0086 / 空格 / 横线后取 7 位号段；不是大陆手机号返回 null。 */
    internal fun mobilePrefix(number: String): Int? {
        var digits = number.filter(Char::isDigit)
        if (digits.startsWith("0086")) {
            digits = digits.substring(4)
        } else if (digits.startsWith("86") && digits.length >= 13) {
            digits = digits.substring(2)
        }
        if (digits.length < 11 || digits[0] != '1') return null
        return digits.substring(0, 7).toIntOrNull()
    }

    private fun carrierName(type: Int): String? = when (type) {
        1 -> "移动"
        2 -> "联通"
        3 -> "电信"
        4 -> "电信虚拟运营商"
        5 -> "联通虚拟运营商"
        6 -> "移动虚拟运营商"
        else -> null
    }

    private fun ensure(context: Context): Table? {
        table?.let { return it }
        synchronized(lock) {
            table?.let { return it }
            val loaded = runCatching { load(context.applicationContext) }.getOrNull() ?: return null
            table = loaded
            return loaded
        }
    }

    private fun load(context: Context): Table {
        val raw = context.assets.open(ASSET).use { it.readBytes() }
        require(raw.size >= 9 && String(raw, 0, 4, Charsets.US_ASCII) == MAGIC && raw[4].toInt() == 1)

        var pos = 5
        fun u8(): Int = raw[pos++].toInt() and 0xFF
        fun u16(): Int = (u8() shl 8) or u8()
        fun u32(): Long {
            var value = 0L
            repeat(4) { value = (value shl 8) or u8().toLong() }
            return value
        }

        val regionCount = u16()
        val regions = Array(regionCount) {
            val length = u16()
            val label = String(raw, pos, length, Charsets.UTF_8)
            pos += length
            label
        }

        val count = u32().toInt()
        val prefixes = IntArray(count)
        val regionIndex = ShortArray(count)
        val carriers = ByteArray(count)
        var previous = 0
        for (i in 0 until count) {
            var shift = 0
            var delta = 0
            while (true) {
                val b = u8()
                delta = delta or ((b and 0x7F) shl shift)
                if (b and 0x80 == 0) break
                shift += 7
            }
            previous += delta
            prefixes[i] = previous
            regionIndex[i] = u16().toShort()
            carriers[i] = u8().toByte()
        }
        return Table(regions, prefixes, regionIndex, carriers)
    }
}
