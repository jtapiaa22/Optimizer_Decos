// Copyright (c) 2027 TADevStudio. Todos los derechos reservados.
package com.tadevstudio.optimizerdecos.adb

import com.tadevstudio.optimizerdecos.core.descubrimiento.DecoEncontrado
import com.tadevstudio.optimizerdecos.core.descubrimiento.Descubridor
import com.tadevstudio.optimizerdecos.core.descubrimiento.RespuestaAdb
import com.tadevstudio.optimizerdecos.core.descubrimiento.SaludoAdb
import com.tadevstudio.optimizerdecos.core.descubrimiento.Subred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.launch
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.InetSocketAddress
import java.net.Socket
import java.net.SocketTimeoutException

/**
 * §10 con `java.net.Socket` (técnica de ScrcspyJGX, D-12). Prueba cada puerto en todos los equipos, empezando por el 5555.
 * No se puede saltear un equipo que no contestó el 5555: hay decos que descartan en silencio los puertos cerrados (la TB009KA
 * solo contesta en el 3222), así que "no contestó" no quiere decir "no hay nadie" (D-16).
 */
class SocketDescubridor(
    private val timeoutConexionMs: Int = 600,
    private val timeoutSaludoMs: Int = 2_000,
    /** 256 y no 128: con 128 un /24 con 15 puertos tarda 18 s y RNF-18 pide ≤ 15 s (D-16). */
    private val maxSockets: Int = 256,
    /** El 5555 abierto y callado se informa "sin verificar" (HU-20 CA3). */
    private val puertoSinVerificar: Int = 5555,
) : Descubridor {
    @OptIn(ExperimentalCoroutinesApi::class)
    override fun buscar(
        subred: Subred,
        puertos: List<Int>,
    ): Flow<DecoEncontrado> =
        channelFlow {
            if (puertos.isEmpty()) return@channelFlow
            // Los sockets bloquean el hilo: hasta maxSockets a la vez, aparte del límite de 64 de Dispatchers.IO.
            val io = Dispatchers.IO.limitedParallelism(maxSockets)
            coroutineScope {
                for (puerto in puertos) {
                    for (ip in subred.hosts) {
                        launch(io) { sondear(ip, puerto)?.let { send(it) } }
                    }
                }
            }
        }

    /** Null si el puerto no está abierto (rechazado, timeout o sin ruta) o si lo que contesta no es un deco. */
    private fun sondear(
        ip: String,
        puerto: Int,
    ): DecoEncontrado? {
        val socket = Socket()
        try {
            socket.connect(InetSocketAddress(ip, puerto), timeoutConexionMs)
        } catch (e: IOException) {
            socket.close()
            return null
        }
        return socket.use { saludar(it, ip, puerto) }
    }

    private fun saludar(
        socket: Socket,
        ip: String,
        puerto: Int,
    ): DecoEncontrado? {
        val buf =
            try {
                leerRespuesta(socket)
            } catch (e: IOException) {
                ByteArray(0)
            }
        val respuesta = SaludoAdb.respuesta(buf)
        return when {
            respuesta != null -> {
                val nombre =
                    if (respuesta == RespuestaAdb.CNXN) {
                        val largo = minOf(SaludoAdb.largoDatos(buf), buf.size - SaludoAdb.LARGO_CABECERA)
                        SaludoAdb.nombreDesdeBanner(String(buf, SaludoAdb.LARGO_CABECERA, largo, Charsets.ISO_8859_1))
                    } else {
                        null
                    }
                DecoEncontrado(ip, puerto, respuesta, nombre, verificado = true)
            }
            puerto == puertoSinVerificar -> DecoEncontrado(ip, puerto, null, null, verificado = false)
            else -> null
        }
    }

    /** Manda el CNXN y lee hasta tener la cabecera (y, si es CNXN, el banner), o hasta que pase el tiempo del saludo. */
    private fun leerRespuesta(socket: Socket): ByteArray {
        socket.soTimeout = timeoutSaludoMs
        socket.getOutputStream().apply {
            write(SaludoAdb.paqueteCnxn())
            flush()
        }
        val entrada = socket.getInputStream()
        val leido = ByteArrayOutputStream()
        val trozo = ByteArray(4096)
        val limite = System.nanoTime() + timeoutSaludoMs * 1_000_000L
        while (System.nanoTime() < limite) {
            val n =
                try {
                    entrada.read(trozo)
                } catch (e: SocketTimeoutException) {
                    break
                }
            if (n < 0) break
            leido.write(trozo, 0, n)
            val b = leido.toByteArray()
            if (b.size < SaludoAdb.LARGO_CABECERA) continue
            val r = SaludoAdb.respuesta(b)
            val total = SaludoAdb.LARGO_CABECERA + SaludoAdb.largoDatos(b).coerceAtMost(MAX_BANNER)
            if (r != RespuestaAdb.CNXN || b.size >= total) return b
        }
        return leido.toByteArray()
    }

    private companion object {
        const val MAX_BANNER = 64 * 1024
    }
}
