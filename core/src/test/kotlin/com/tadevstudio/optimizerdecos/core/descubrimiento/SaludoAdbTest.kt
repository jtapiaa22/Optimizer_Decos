// Copyright (c) 2027 TADevStudio. Todos los derechos reservados.
package com.tadevstudio.optimizerdecos.core.descubrimiento

import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertNull

class SaludoAdbTest {
    /** Lo que contestó la TB009KA en el 3222 (captura del 2027-01-01, ver D-12). */
    private val bannerTb009ka =
        "device::ro.product.name=TB009KA;ro.product.model=TB009KA;ro.product.device=TB009KA;features=stat_v2,cmd,shell_v2"

    private fun paquete(
        comando: String,
        datos: String = "",
        magicValido: Boolean = true,
    ): ByteArray {
        val d = datos.toByteArray(Charsets.ISO_8859_1)
        val cmd = ByteBuffer.wrap(comando.toByteArray(Charsets.ISO_8859_1)).order(ByteOrder.LITTLE_ENDIAN).int
        return ByteBuffer
            .allocate(24 + d.size)
            .order(ByteOrder.LITTLE_ENDIAN)
            .putInt(cmd)
            .putInt(0x01000000)
            .putInt(4096)
            .putInt(d.size)
            .putInt(0)
            .putInt(if (magicValido) cmd xor -1 else 0)
            .put(d)
            .array()
    }

    @Test
    fun `HU-20 el saludo CNXN tiene la cabecera del protocolo`() {
        val p = ByteBuffer.wrap(SaludoAdb.paqueteCnxn()).order(ByteOrder.LITTLE_ENDIAN)
        assertEquals("CNXN", String(SaludoAdb.paqueteCnxn(), 0, 4, Charsets.US_ASCII))
        assertEquals(0x01000001, p.getInt(4))
        assertEquals(256 * 1024, p.getInt(8))
        assertEquals(7, p.getInt(12))
        assertEquals("host::\u0000".sumOf { it.code }, p.getInt(16))
        assertEquals(p.getInt(0) xor -1, p.getInt(20))
        assertContentEquals("host::\u0000".toByteArray(), SaludoAdb.paqueteCnxn().copyOfRange(24, 31))
    }

    @Test
    fun `HU-20 CA1 la respuesta CNXN de la TB009KA da el nombre del modelo`() {
        val r = paquete("CNXN", bannerTb009ka)
        assertEquals(RespuestaAdb.CNXN, SaludoAdb.respuesta(r))
        assertEquals(bannerTb009ka.length, SaludoAdb.largoDatos(r))
        assertEquals("TB009KA", SaludoAdb.nombreDesdeBanner(bannerTb009ka))
    }

    @Test
    fun `HU-20 CA2 la respuesta AUTH se reconoce y STLS tambien`() {
        assertEquals(RespuestaAdb.AUTH, SaludoAdb.respuesta(paquete("AUTH", "x".repeat(20))))
        assertEquals(RespuestaAdb.STLS, SaludoAdb.respuesta(paquete("STLS")))
    }

    @Test
    fun `HU-20 CA3 lo que no es un adbd no se toma como respuesta`() {
        val http = "HTTP/1.1 400 Bad Request\r\nContent-Length: 0\r\n\r\n".toByteArray()
        val ssh = "SSH-2.0-OpenSSH_8.4p1 Debian-5\r\n".toByteArray()
        assertNull(SaludoAdb.respuesta(http))
        assertNull(SaludoAdb.respuesta(ssh))
        assertNull(SaludoAdb.respuesta(paquete("CNXN", magicValido = false)))
        assertNull(SaludoAdb.respuesta(paquete("CNXN").copyOf(20)))
        assertNull(SaludoAdb.respuesta(paquete("OKAY")))
    }

    @Test
    fun `HU-20 el nombre sale de model, despues name, despues device`() {
        assertEquals("Fire TV", SaludoAdb.nombreDesdeBanner("device::ro.product.name=x;ro.product.model=Fire_TV;"))
        assertEquals("mbox", SaludoAdb.nombreDesdeBanner("device::ro.product.name=mbox;ro.product.model=;"))
        assertEquals("p1", SaludoAdb.nombreDesdeBanner("device::ro.product.device=p1\u0000"))
        assertNull(SaludoAdb.nombreDesdeBanner("device::features=shell_v2"))
    }
}
