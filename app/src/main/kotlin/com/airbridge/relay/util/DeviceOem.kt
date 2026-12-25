package com.airbridge.relay.util

import android.os.Build

/** 手机品牌分组，用来给出对应的后台保活引导。 */
enum class Vendor {
    XIAOMI, HUAWEI, COLOROS, VIVO, SAMSUNG, MEIZU, PIXEL, OTHER
}

/** 机型 ROM 判断与系统信息识别。 */
object DeviceOem {

    val vendor: Vendor by lazy {
        val name = "${Build.MANUFACTURER} ${Build.BRAND}".lowercase()
        when {
            name.contains("xiaomi") || name.contains("redmi") || name.contains("poco") -> Vendor.XIAOMI
            name.contains("huawei") || name.contains("honor") -> Vendor.HUAWEI
            name.contains("oppo") || name.contains("oneplus") || name.contains("realme") -> Vendor.COLOROS
            name.contains("vivo") || name.contains("iqoo") -> Vendor.VIVO
            name.contains("samsung") -> Vendor.SAMSUNG
            name.contains("meizu") -> Vendor.MEIZU
            name.contains("google") -> Vendor.PIXEL
            else -> Vendor.OTHER
        }
    }

    /** 华为 / 荣耀（EMUI / HarmonyOS / MagicOS）后台管控较激进。 */
    val isHuaweiLike: Boolean get() = vendor == Vendor.HUAWEI

    /** OPPO / 一加 / realme：ColorOS 对第三方直接发 MMI 限制较严。 */
    val isColorOs: Boolean get() = vendor == Vendor.COLOROS

    /** 系统 ROM 名称与版本，如 ColorOS 16.0.5、HyperOS 2.0.7、OriginOS 5。 */
    val osLabel: String by lazy { detectOsLabel() }

    val androidLabel: String by lazy {
        "Android ${Build.VERSION.RELEASE?.takeIf { it.isNotBlank() } ?: Build.VERSION.SDK_INT}"
    }

    val deviceModel: String by lazy {
        val manufacturer = Build.MANUFACTURER?.trim().orEmpty()
        val model = Build.MODEL?.trim().orEmpty()
        when {
            model.isBlank() -> manufacturer
            manufacturer.isBlank() -> model
            model.lowercase().startsWith(manufacturer.lowercase()) -> model
            else -> "$manufacturer $model"
        }
    }

    /** 给引导页展示的完整设备信息：品牌型号 · ROM 版本 · Android 版本。 */
    val deviceSummary: String by lazy {
        listOf(deviceModel, osLabel, androidLabel)
            .filter { it.isNotBlank() }
            .distinct()
            .joinToString(" · ")
    }

    private fun detectOsLabel(): String = when (vendor) {
        Vendor.COLOROS -> {
            val color = prop("ro.build.version.oplusrom").ifBlank { prop("ro.build.version.opporom") }
            val oxygen = prop("ro.build.version.oxygenos")
            when {
                color.isNotBlank() -> "ColorOS ${numberVersion(color)}".trim()
                oxygen.isNotBlank() -> "OxygenOS ${numberVersion(oxygen)}".trim()
                else -> "ColorOS"
            }
        }
        Vendor.XIAOMI -> {
            val hyper = prop("ro.mi.os.version.name")
            val miui = prop("ro.miui.ui.version.name")
            when {
                hyper.isNotBlank() -> "HyperOS ${numberVersion(hyper)}".trim()
                miui.isNotBlank() -> "MIUI ${numberVersion(miui)}".trim()
                else -> "HyperOS"
            }
        }
        Vendor.HUAWEI -> {
            val brand = "${Build.MANUFACTURER} ${Build.BRAND}".lowercase()
            val magic = prop("ro.build.version.magic")
            val harmony = prop("hw_sc.build.platform.version").ifBlank { prop("ro.build.version.harmony") }
            val emui = prop("hw.build.version.emui").ifBlank { prop("ro.build.version.emui") }
            when {
                brand.contains("honor") && magic.isNotBlank() -> "MagicOS ${numberVersion(magic)}".trim()
                brand.contains("honor") -> "MagicOS"
                harmony.isNotBlank() -> "HarmonyOS ${numberVersion(harmony)}".trim()
                emui.isNotBlank() -> "EMUI ${numberVersion(emui)}".trim()
                else -> "HarmonyOS"
            }
        }
        Vendor.VIVO -> {
            val name = prop("ro.vivo.os.name")
            val version = prop("ro.vivo.os.version")
            val label = when {
                name.contains("origin", ignoreCase = true) -> "OriginOS"
                name.isNotBlank() -> name
                else -> "OriginOS"
            }
            if (version.isNotBlank()) "$label ${numberVersion(version)}".trim() else label
        }
        Vendor.SAMSUNG -> {
            val oneUi = oneUiVersion(prop("ro.build.version.oneui"))
            if (oneUi.isNotBlank()) "One UI $oneUi" else "One UI"
        }
        Vendor.MEIZU -> {
            val flyme = prop("ro.flyme.version").ifBlank { prop("ro.build.display.id") }
            val version = numberVersion(flyme)
            if (version.isNotBlank()) "Flyme $version" else "Flyme"
        }
        Vendor.PIXEL, Vendor.OTHER -> ""
    }

    /** 从 "V16.0.5"、"OS2.0.7.0.VNCCNXM"、"Flyme 9.3" 这类字符串里取出版本号。 */
    private fun numberVersion(raw: String): String {
        val match = Regex("\\d+(?:\\.\\d+){0,2}").find(raw.trim()) ?: return ""
        return match.value
    }

    private fun oneUiVersion(raw: String): String {
        val value = raw.trim().toIntOrNull() ?: return ""
        if (value <= 0) return ""
        val major = value / 10000
        val minor = (value / 100) % 100
        val patch = value % 100
        return buildList {
            add(major.toString())
            add(minor.toString())
            if (patch != 0) add(patch.toString())
        }.joinToString(".")
    }

    /** 读取系统属性；失败时返回空串，不影响后续回退。 */
    private fun prop(name: String): String = runCatching {
        val clazz = Class.forName("android.os.SystemProperties")
        val getter = clazz.getMethod("get", String::class.java)
        (getter.invoke(null, name) as? String).orEmpty()
    }.getOrDefault("")
}
