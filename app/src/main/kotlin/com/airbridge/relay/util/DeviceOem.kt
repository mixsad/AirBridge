package com.airbridge.relay.util

import android.os.Build

/** 机型 ROM 判断：华为 / 荣耀（EMUI / HarmonyOS / MagicOS）后台管控较激进。 */
object DeviceOem {

    val isHuaweiLike: Boolean by lazy {
        val name = "${Build.MANUFACTURER} ${Build.BRAND}".lowercase()
        name.contains("huawei") || name.contains("honor")
    }
}
