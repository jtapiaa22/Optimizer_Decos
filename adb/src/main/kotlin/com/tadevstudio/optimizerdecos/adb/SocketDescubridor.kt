// Copyright (c) 2027 TADevStudio. Todos los derechos reservados.
package com.tadevstudio.optimizerdecos.adb

import com.tadevstudio.optimizerdecos.core.descubrimiento.DecoEncontrado
import com.tadevstudio.optimizerdecos.core.descubrimiento.Descubridor
import com.tadevstudio.optimizerdecos.core.descubrimiento.PUERTOS_ADB_REPASO
import com.tadevstudio.optimizerdecos.core.descubrimiento.RespuestaAdb
import com.tadevstudio.optimizerdecos.core.descubrimiento.SaludoAdb
import com.tadevstudio.optimizerdecos.core.descubrimiento.Subred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket
import java.net.SocketTimeoutException
import java.util.concurrent.ConcurrentHashMap

/**
 * §10 con `java.net.Socket` (técnica de ScrcspyJGX, D-12). Prueba cada puerto en todos los equipos, el 5555 primero (D-16), y al
 * final repasa los puertos de [puertosRepaso] (D-18): con la tabla ARP del celular vacía (Wi‑Fi recién conectado), cada puerto
 * manda una ráfaga de ~250 pedidos ARP por las IPs vacías y en esa ráfaga se pierde el del deco. Al terminar la primera vuelta el
 * deco ya está en la tabla ARP y el repaso le habla directo. Cada IP:puerto se informa una vez (un "sin verificar" que en el repaso contesta bien se informa de nuevo, verificado).
 */
class SocketDescubridor(
    private val timeoutConexionMs: Int = 600,
    private val timeoutSaludoMs: Int = 2_000,
    /** 256 y no 128: con 128 un /24 con 15 puertos tarda 18 s y RNF-18 pide ≤ 15 s (D-16). */
    private val maxSockets: Int = 256,
    /** El 5555 abierto y callado se informa "sin verificar" (HU-20 CA3). */
    private val puertoSinVerificar: Int = 5555,
    private val puertosRepaso: List<Int> = PUERTOS_ADB_REPASO,
    /** Calentar el ARP (D-18): un UDP a cada IP, espaciados, y una espera para las respuestas. 0 = no calentar (tests). */
    private val espacioArpMs: Long = 4,
    private val esperaArpMs: Long = 500,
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
            // Un verificado se informa una vez; un "sin verificar" también, salvo que después (en el repaso) conteste bien.
            val verificados = ConcurrentHashMap.newKeySet<Pair<String, Int>>()
            val sinVerificar = ConcurrentHashMap.newKeySet<Pair<String, Int>>()

            suspend fun probar(
                ip: String,
                puerto: Int,
            ) {
                val d = sondear(ip, puerto) ?: return
                val clave = ip to puerto
                val nuevo = if (d.verificado) verificados.add(clave) else clave !in verificados && sinVerificar.add(clave)
                if (nuevo) send(d)
            }
            if (espacioArpMs > 0) withContext(io) { calentarArp(subred.hosts) }
            for (vuelta in listOf(puertos, puertosRepaso.filter { it in puertos })) {
                coroutineScope {
                    for (puerto in vuelta) {
                        for (ip in subred.hosts) launch(io) { probar(ip, puerto) }
                    }
                }
            }
        }

    /**
     * D-18: con la tabla ARP vacía, la primera vuelta manda ~250 pedidos ARP a la vez y se pierde el del deco. Un datagrama a cada
     * IP, de a uno cada [espacioArpMs], hace que el celular pregunte por ARP sin ráfaga; el deco contesta aunque no escuche en
     * ese puerto, y después se le habla directo. Puerto 9 (discard): si hay alguien, lo descarta.
     */
    private suspend fun calentarArp(hosts: List<String>) {
        try {
            DatagramSocket().use { s ->
                val vacio = ByteArray(1)
                for (ip in hosts) {
                    try {
                        s.send(DatagramPacket(vacio, vacio.size, InetAddress.getByName(ip), 9))
                    } catch (e: IOException) {
                        // sin ruta a esa IP: la búsqueda igual la prueba
                    }
                    delay(espacioArpMs)
                }
            }
        } catch (e: IOException) {
            return // sin red: la búsqueda va a fallar sola
        }
        delay(esperaArpMs)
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

    /** Lo que llegó tras el saludo. [callado] = no llegó nada y la conexión siguió abierta hasta el límite. */
    private class Lectura(
        val bytes: ByteArray,
        val callado: Boolean,
    )

    private fun saludar(
        socket: Socket,
        ip: String,
        puerto: Int,
    ): DecoEncontrado? {
        val lectura =
            try {
                leerRespuesta(socket)
            } catch (e: IOException) {
                Lectura(ByteArray(0), callado = false) // se cortó: no es "abierto sin respuesta"
            }
        val buf = lectura.bytes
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
            // HU-20 CA3: solo el 5555 abierto y callado (un adbd viejo con otro cliente). Si contesta otra cosa o corta, no es un deco.
            puerto == puertoSinVerificar && lectura.callado -> DecoEncontrado(ip, puerto, null, null, verificado = false)
            else -> null
        }
    }

    /**
     * Manda el CNXN y lee hasta tener la cabecera (y, si es CNXN, el banner). El límite del saludo es total, no por lectura:
     * cada lectura espera solo lo que queda.
     */
    private fun leerRespuesta(socket: Socket): Lectura {
        socket.getOutputStream().apply {
            write(SaludoAdb.paqueteCnxn())
            flush()
        }
        val entrada = socket.getInputStream()
        val leido = ByteArrayOutputStream()
        val trozo = ByteArray(4096)
        val limite = System.nanoTime() + timeoutSaludoMs * 1_000_000L
        while (true) {
            val quedaMs = (limite - System.nanoTime()) / 1_000_000L
            if (quedaMs <= 0) return Lectura(leido.toByteArray(), callado = leido.size() == 0)
            socket.soTimeout = quedaMs.toInt().coerceAtLeast(1)
            val n =
                try {
                    entrada.read(trozo)
                } catch (e: SocketTimeoutException) {
                    return Lectura(leido.toByteArray(), callado = leido.size() == 0)
                }
            if (n < 0) return Lectura(leido.toByteArray(), callado = false) // el otro lado cerró
            leido.write(trozo, 0, n)
            val b = leido.toByteArray()
            if (b.size < SaludoAdb.LARGO_CABECERA) continue
            val r = SaludoAdb.respuesta(b)
            val total = SaludoAdb.LARGO_CABECERA + SaludoAdb.largoDatos(b).coerceAtMost(MAX_BANNER)
            if (r != RespuestaAdb.CNXN || b.size >= total) return Lectura(b, callado = false)
        }
    }

    private companion object {
        const val MAX_BANNER = 64 * 1024
    }
}
