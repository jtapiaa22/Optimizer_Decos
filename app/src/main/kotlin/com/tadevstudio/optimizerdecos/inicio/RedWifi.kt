// Copyright (c) 2027 TADevStudio. Todos los derechos reservados.
package com.tadevstudio.optimizerdecos.inicio

import android.content.Context
import android.net.ConnectivityManager
import android.net.LinkProperties
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import com.tadevstudio.optimizerdecos.core.descubrimiento.Subred
import com.tadevstudio.optimizerdecos.core.descubrimiento.subred
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.net.Inet4Address

/**
 * La red Wi‑Fi del celular (HU-20 CA6, D-17). Solo Wi‑Fi: sin Wi‑Fi no se busca ni se conecta.
 * Con Wi‑Fi, la app manda **todo** por ahí (`bindProcessToNetwork`), aunque ese Wi‑Fi no tenga internet y Android deje los datos
 * móviles como red activa. Al perder el Wi‑Fi el proceso **sigue atado a esa red ya caída**: los sockets fallan en vez de salir
 * por los datos, aunque quede una búsqueda a mitad. Se desata solo al cerrar la app ([terminar]).
 */
class RedWifi(
    context: Context,
) {
    private val cm = context.getSystemService(ConnectivityManager::class.java)
    private val actual = MutableStateFlow<Subred?>(null)

    /** La subred del Wi‑Fi, o null si el celular no está en un Wi‑Fi con IP privada. */
    val subred: StateFlow<Subred?> = actual.asStateFlow()
    private var red: Network? = null

    private val callback =
        object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                red = network
                cm.bindProcessToNetwork(network)
                actual.value = cm.getLinkProperties(network)?.let(::subredDe)
            }

            override fun onLinkPropertiesChanged(
                network: Network,
                linkProperties: LinkProperties,
            ) {
                if (network == red) actual.value = subredDe(linkProperties)
            }

            override fun onLost(network: Network) {
                if (network != red) return
                red = null
                actual.value = null // a propósito, sin bindProcessToNetwork(null): ver la nota de la clase
            }
        }

    fun empezar() {
        val pedido = NetworkRequest.Builder().addTransportType(NetworkCapabilities.TRANSPORT_WIFI).build()
        cm.registerNetworkCallback(pedido, callback)
    }

    fun terminar() {
        cm.unregisterNetworkCallback(callback)
        cm.bindProcessToNetwork(null)
    }

    private fun subredDe(lp: LinkProperties): Subred? {
        val direccion = lp.linkAddresses.firstOrNull { it.address is Inet4Address } ?: return null
        return subred(direccion.address.hostAddress ?: return null, direccion.prefixLength)
    }
}
