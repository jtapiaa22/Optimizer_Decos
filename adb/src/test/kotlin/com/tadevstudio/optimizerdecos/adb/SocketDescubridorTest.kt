// Copyright (c) 2027 TADevStudio. Todos los derechos reservados.
package com.tadevstudio.optimizerdecos.adb

import com.tadevstudio.optimizerdecos.core.descubrimiento.DecoEncontrado
import com.tadevstudio.optimizerdecos.core.descubrimiento.RespuestaAdb
import com.tadevstudio.optimizerdecos.core.descubrimiento.Subred
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import java.net.ServerSocket
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.concurrent.thread
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Servidores falsos en 127.0.0.1 que contestan como un adbd, un servidor web o nada. */
class SocketDescubridorTest {
    private val servidores = mutableListOf<ServerSocket>()
    private val local = Subred("127.0.0.1/32", listOf("127.0.0.1"))

    @AfterTest
    fun cerrar() = servidores.forEach { it.close() }

    private fun paqueteAdb(
        comando: String,
        datos: String = "",
    ): ByteArray {
        val d = datos.toByteArray(Charsets.ISO_8859_1)
        val cmd = ByteBuffer.wrap(comando.toByteArray()).order(ByteOrder.LITTLE_ENDIAN).int
        return ByteBuffer
            .allocate(24 + d.size)
            .order(ByteOrder.LITTLE_ENDIAN)
            .putInt(cmd)
            .putInt(0x01000000)
            .putInt(4096)
            .putInt(d.size)
            .putInt(0)
            .putInt(cmd xor -1)
            .put(d)
            .array()
    }

    /** Servidor que, al recibir algo, contesta [respuesta] (partida en dos para probar lecturas parciales). Null = callado. */
    private fun servidor(respuesta: ByteArray?): Int {
        val s = ServerSocket(0)
        servidores += s
        thread(isDaemon = true) {
            while (!s.isClosed) {
                val c =
                    try {
                        s.accept()
                    } catch (e: Exception) {
                        return@thread
                    }
                thread(isDaemon = true) {
                    c.use {
                        it.getInputStream().read(ByteArray(64))
                        if (respuesta == null) {
                            Thread.sleep(3_000)
                        } else {
                            val mitad = respuesta.size / 2
                            it.getOutputStream().write(respuesta, 0, mitad)
                            it.getOutputStream().flush()
                            Thread.sleep(50)
                            it.getOutputStream().write(respuesta, mitad, respuesta.size - mitad)
                        }
                    }
                }
            }
        }
        return s.localPort
    }

    /** Acepta y cierra enseguida, sin contestar. */
    private fun servidorQueCorta(): Int {
        val s = ServerSocket(0)
        servidores += s
        thread(isDaemon = true) {
            while (!s.isClosed) {
                try {
                    s.accept().close()
                } catch (e: Exception) {
                    return@thread
                }
            }
        }
        return s.localPort
    }

    /** Manda un byte cada 950 ms sin llegar nunca a una cabecera de 24: cada lectura sola no agota el límite. */
    private fun servidorGoteo(): Int {
        val s = ServerSocket(0)
        servidores += s
        thread(isDaemon = true) {
            val c =
                try {
                    s.accept()
                } catch (e: Exception) {
                    return@thread
                }
            c.use {
                repeat(5) { _ ->
                    it.getOutputStream().write('x'.code)
                    it.getOutputStream().flush()
                    Thread.sleep(950)
                }
            }
        }
        return s.localPort
    }

    /** La primera conexión queda callada; las siguientes contestan [respuesta] (un deco que "despierta" tras el ARP). */
    private fun servidorQueDespierta(respuesta: ByteArray): Int {
        val s = ServerSocket(0)
        servidores += s
        thread(isDaemon = true) {
            var primera = true
            while (!s.isClosed) {
                val c =
                    try {
                        s.accept()
                    } catch (e: Exception) {
                        return@thread
                    }
                val callada = primera
                primera = false
                thread(isDaemon = true) {
                    c.use {
                        it.getInputStream().read(ByteArray(64))
                        if (callada) Thread.sleep(3_000) else it.getOutputStream().write(respuesta)
                    }
                }
            }
        }
        return s.localPort
    }

    private fun puertoCerrado(): Int = ServerSocket(0).use { it.localPort }

    private fun buscar(
        vararg puertos: Int,
        sinVerificar: Int = -1,
        repaso: List<Int> = emptyList(),
    ): List<DecoEncontrado> =
        runBlocking {
            SocketDescubridor(
                timeoutSaludoMs = 500,
                puertoSinVerificar = sinVerificar,
                puertosRepaso = repaso,
                espacioArpMs = 0,
            ).buscar(local, puertos.toList()).toList()
        }

    @Test
    fun `HU-20 CA1 un deco que contesta CNXN aparece con su modelo`() {
        val banner = "device::ro.product.name=TB009KA;ro.product.model=TB009KA;ro.product.device=TB009KA;features=stat_v2,cmd,shell_v2"
        val p = servidor(paqueteAdb("CNXN", banner))
        // El 5555 (primero) cerrado no corta la búsqueda en ese equipo.
        val r = buscar(puertoCerrado(), p)
        assertEquals(listOf(DecoEncontrado("127.0.0.1", p, RespuestaAdb.CNXN, "TB009KA", verificado = true)), r)
    }

    @Test
    fun `HU-20 el repaso vuelve a probar pero el deco aparece una sola vez`() {
        val p = servidor(paqueteAdb("CNXN", "device::ro.product.model=TB009KA;"))
        assertEquals(1, buscar(puertoCerrado(), p, repaso = listOf(p)).size)
    }

    @Test
    fun `HU-20 un 5555 sin verificar que en el repaso contesta bien se informa verificado`() {
        val p = servidorQueDespierta(paqueteAdb("CNXN", "device::ro.product.model=TB009KA;"))
        val r = buscar(p, sinVerificar = p, repaso = listOf(p))
        assertEquals(listOf(false, true), r.map { it.verificado })
        assertEquals("TB009KA", r.last().nombre)
    }

    @Test
    fun `HU-20 CA2 un deco que pide autorizacion aparece sin nombre`() {
        val p = servidor(paqueteAdb("AUTH", "t".repeat(20)))
        assertEquals(listOf(DecoEncontrado("127.0.0.1", p, RespuestaAdb.AUTH, null, verificado = true)), buscar(p))
    }

    @Test
    fun `HU-20 CA3 un servidor web o uno callado no aparecen`() {
        val web = servidor("HTTP/1.1 400 Bad Request\r\nContent-Length: 0\r\n\r\n".toByteArray())
        val callado = servidor(null)
        assertTrue(buscar(web, callado).isEmpty())
    }

    @Test
    fun `HU-20 CA3 un 5555 que contesta otra cosa o corta no aparece`() {
        val web = servidor("HTTP/1.1 400 Bad Request\r\nContent-Length: 0\r\n\r\n".toByteArray())
        assertTrue(buscar(web, sinVerificar = web).isEmpty(), "HTTP en el 5555")
        val corta = servidorQueCorta()
        assertTrue(buscar(corta, sinVerificar = corta).isEmpty(), "conexión cortada en el 5555")
    }

    @Test
    fun `HU-20 el saludo no espera mas que su limite aunque lleguen bytes de a poco`() {
        val goteo = servidorGoteo()
        val inicio = System.nanoTime()
        val r = runBlocking { SocketDescubridor(timeoutSaludoMs = 1_000, espacioArpMs = 0).buscar(local, listOf(goteo)).toList() }
        val ms = (System.nanoTime() - inicio) / 1_000_000
        assertTrue(r.isEmpty())
        // El código anterior esperaba 1 s por lectura: ~1,9 s. Con el límite total: ~1 s.
        assertTrue(ms < 1_500, "tardó $ms ms con un límite de 1000 ms")
    }

    @Test
    fun `HU-20 CA3 el 5555 abierto sin respuesta aparece sin verificar`() {
        val callado = servidor(null)
        assertEquals(
            listOf(DecoEncontrado("127.0.0.1", callado, null, null, verificado = false)),
            buscar(callado, sinVerificar = callado),
        )
    }
}
