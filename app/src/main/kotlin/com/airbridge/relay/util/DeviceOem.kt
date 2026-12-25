package com.airbridge.relay.util

import android.os.Build

/** 手机品牌分组，用来给出对应的后台保活引导。 */
enum class Vendor {
    XIAOMI, HUAWEI, COLOROS, VIVO, SAMSUNG, MEIZU, PIXEL, OTHER
}

/** 机型 ROM 判断。 */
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
}
