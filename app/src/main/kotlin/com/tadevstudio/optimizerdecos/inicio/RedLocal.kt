// Copyright (c) 2027 TADevStudio. Todos los derechos reservados.
package com.tadevstudio.optimizerdecos.inicio

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import com.tadevstudio.optimizerdecos.core.descubrimiento.Subred
import com.tadevstudio.optimizerdecos.core.descubrimiento.subred
import java.net.Inet4Address

/**
 * La red Wi‑Fi (o Ethernet) del celular, para buscar decos (§10). Nunca la de datos móviles: esa red es de la operadora.
 * Null si el celular no está en una red local privada.
 */
fun subredDelCelular(context: Context): Subred? {
    val cm = context.getSystemService(ConnectivityManager::class.java) ?: return null
    val esLocal = { n: Network ->
        cm.getNetworkCapabilities(n)?.let {
            it.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) || it.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)
        } == true
    }

    @Suppress("DEPRECATION") // allNetworks: la única forma de ver el Wi‑Fi cuando la red activa son los datos móviles
    val red = (listOfNotNull(cm.activeNetwork) + cm.allNetworks).firstOrNull(esLocal) ?: return null
    val direccion = cm.getLinkProperties(red)?.linkAddresses?.firstOrNull { it.address is Inet4Address } ?: return null
    return subred(direccion.address.hostAddress ?: return null, direccion.prefixLength)
}
