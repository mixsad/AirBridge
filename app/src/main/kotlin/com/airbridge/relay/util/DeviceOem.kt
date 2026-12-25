package com.airbridge.relay.util

import android.os.Build

/** 机型 ROM 判断：华为 / 荣耀（EMUI / HarmonyOS / MagicOS）后台管控较激进。 */
object DeviceOem {

    val isHuaweiLike: Boolean by lazy {
        val name = "${Build.MANUFACTURER} ${Build.BRAND}".lowercase()
        name.contains("huawei") || name.contains("honor")
    }

    /** OPPO / 一加 / realme：ColorOS 对第三方直接发 MMI 限制较严。 */
    val isColorOs: Boolean by lazy {
        val name = "${Build.MANUFACTURER} ${Build.BRAND}".lowercase()
        name.contains("oppo") || name.contains("oneplus") || name.contains("realme")
    }
}
