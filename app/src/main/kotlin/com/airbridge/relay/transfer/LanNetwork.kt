package com.airbridge.relay.transfer

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.os.Build
import androidx.core.content.getSystemService
import java.net.Inet4Address
import java.net.Socket

/**
 * 局域网传输的网络选择：统一把连接绑到 Wi-Fi / 以太网。
 *
 * 手机同时开着移动数据、VPN 或代理时，系统默认网络可能不是局域网所在的 Wi-Fi，
 * 直接用 Socket 连接局域网地址会走错路由甚至超时；主动绑定后仍走局域网。
 */
internal object LanNetwork {

    private var appContext: Context? = null

    fun init(context: Context) {
        appContext = context.applicationContext
    }

    /** 当前 Wi-Fi / 以太网上的局域网 IPv4 地址，优先取系统默认网络。 */
    fun findAddress(): Inet4Address? {
        val cm = connectivity() ?: return null
        val networks = lanNetworks(cm)
        for (network in networks) {
            val props = runCatching { cm.getLinkProperties(network) }.getOrNull() ?: continue
            val address = props.linkAddresses
                .map { it.address }
                .filterIsInstance<Inet4Address>()
                .firstOrNull { !it.isLoopbackAddress && it.isSiteLocalAddress }
            if (address != null) return address
        }
        return null
    }

    /** 把新建的 Socket 绑到局域网网络，后续 connect 就只走这个网络。 */
    fun bind(socket: Socket) {
        val cm = connectivity() ?: return
        val networks = lanNetworks(cm)
        val network = networks.firstOrNull() ?: return
        runCatching { network.bindSocket(socket) }
    }

    fun localNetwork(): Network? = connectivity()?.let { lanNetworks(it).firstOrNull() }

    private fun connectivity(): ConnectivityManager? =
        appContext?.getSystemService<ConnectivityManager>()

    private fun lanNetworks(cm: ConnectivityManager): List<Network> {
        val networks = runCatching { cm.allNetworks }.getOrNull() ?: return emptyList()
        val active = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            runCatching { cm.activeNetwork }.getOrNull()
        } else null
        return networks.filter { network ->
            val caps = runCatching { cm.getNetworkCapabilities(network) }.getOrNull() ?: return@filter false
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
                caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)
        }.sortedByDescending { it == active }
    }
}
