// Copyright (c) 2027 TADevStudio. Todos los derechos reservados.
package com.tadevstudio.optimizerdecos.core.descubrimiento

import java.nio.ByteBuffer
import java.nio.ByteOrder

/** Puertos donde suele estar ADB por red. El primero se prueba en todos los equipos antes que el resto (§10). */
val PUERTOS_ADB_HABITUALES = listOf(5555, 3222, 5556, 5557, 5558, 5559, 5560, 5565, 5585, 4444, 4567, 9999, 8888, 7000, 6666)

/** Se vuelven a probar al final de la búsqueda (ARP frío, D-18): donde aparecieron decos en las cajas documentadas. */
val PUERTOS_ADB_REPASO = listOf(5555, 3222)

/** Lo que contesta un adbd al saludo: CNXN = aceptó, AUTH = pide autorización, STLS = ADB con TLS. */
enum class RespuestaAdb { CNXN, AUTH, STLS }

/** Saludo del protocolo ADB (técnica de ScrcspyJGX, D-12). Puro: no abre sockets. */
object SaludoAdb {
    const val LARGO_CABECERA = 24
    private const val CNXN = 0x4e584e43
    private const val VERSION = 0x01000001
    private const val MAX_DATOS = 256 * 1024
    private val PROPIEDAD = Regex("""(ro\.product\.(?:model|name|device))=([^;\u0000]*)""")

    /** Paquete CNXN que manda el cliente: cabecera de 24 bytes little-endian + "host::\0". */
    fun paqueteCnxn(): ByteArray {
        val datos = "host::\u0000".toByteArray(Charsets.US_ASCII)
        return ByteBuffer
            .allocate(LARGO_CABECERA + datos.size)
            .order(ByteOrder.LITTLE_ENDIAN)
            .putInt(CNXN)
            .putInt(VERSION)
            .putInt(MAX_DATOS)
            .putInt(datos.size)
            .putInt(datos.sumOf { it.toInt() and 0xff }) // suma de control (la usan los adbd viejos)
            .putInt(CNXN xor -1) // "magic"
            .put(datos)
            .array()
    }

    /** Tipo de respuesta si [buf] empieza con una cabecera válida de adbd; null si no es un adbd (HTTP, SSH, basura). */
    fun respuesta(buf: ByteArray): RespuestaAdb? {
        if (buf.size < LARGO_CABECERA) return null
        val comando = String(buf, 0, 4, Charsets.ISO_8859_1)
        val r = RespuestaAdb.entries.firstOrNull { it.name == comando } ?: return null
        val b = ByteBuffer.wrap(buf).order(ByteOrder.LITTLE_ENDIAN)
        return if (b.getInt(20) == (b.getInt(0) xor -1)) r else null
    }

    /** Largo de los datos que siguen a la cabecera (uint32 LE en el byte 12); 0 si no hay cabecera. */
    fun largoDatos(buf: ByteArray): Int {
        if (buf.size < 16) return 0
        val largo =
            ByteBuffer
                .wrap(buf)
                .order(ByteOrder.LITTLE_ENDIAN)
                .getInt(12)
                .toLong() and 0xffffffffL
        return largo.coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
    }

    /** Nombre legible desde el banner ("device::ro.product.name=x;ro.product.model=y;..."): model > name > device. */
    fun nombreDesdeBanner(banner: String): String? {
        val props = PROPIEDAD.findAll(banner).associate { it.groupValues[1] to it.groupValues[2].trim() }
        val nombre =
            listOf("ro.product.model", "ro.product.name", "ro.product.device")
                .firstNotNullOfOrNull { props[it]?.takeIf(String::isNotEmpty) }
        return nombre?.replace('_', ' ')
    }
}
