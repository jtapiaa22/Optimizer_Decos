// Copyright (c) 2027 TADevStudio. Todos los derechos reservados.
package com.tadevstudio.optimizerdecos.respaldo

import com.tadevstudio.optimizerdecos.core.respaldo.Respaldo
import com.tadevstudio.optimizerdecos.core.respaldo.Respaldos
import java.io.File
import java.nio.file.Files
import java.time.Instant
import java.time.ZoneId
import java.util.zip.ZipFile
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull

class RespaldoArchivosTest {
    private val raiz: File = Files.createTempDirectory("respaldos").toFile()
    private val serie = Respaldos.serieLocal("ABC123")
    private val archivos =
        linkedMapOf(
            "packages-f.txt" to "package:/system/app/Foo.apk=com.foo\n",
            "packages-disabled.txt" to "",
            "packages-3.txt" to "package:com.jgx.launcher\n",
            "getprop.txt" to "[ro.serialno]: [ABC123]\n",
            "settings-system.txt" to "screen_brightness=102\n",
            "settings-secure.txt" to "x=1\n",
            "settings-global.txt" to "adb_enabled=1\n",
        )

    private fun respaldo(
        id: String,
        fecha: String,
        s: String = serie,
    ) = Respaldo(id, Instant.parse(fecha), "hivendor/tb009ka:9/x", s, archivos)

    @AfterTest
    fun borrar() {
        raiz.deleteRecursively()
    }

    @Test
    fun `HU-03 CA2 el respaldo queda en el celular con fecha, fingerprint y los 7 archivos`() {
        val store = RespaldoArchivos(raiz)
        val r = respaldo("20270101-133200-aaaaaaaa", "2027-01-01T13:32:00Z")
        store.guardar(r)
        assertEquals(r, store.ultimo(r.fingerprint, serie))
        assertEquals(
            (archivos.keys + "respaldo.properties").sorted(),
            File(raiz, r.id).list()!!.sorted(),
            "solo los archivos del contrato y el índice: nada de la API key ni de la app (RNF-05)",
        )
    }

    @Test
    fun `HU-03 CA3 se reutiliza el mas nuevo del mismo deco y no el de otro`() {
        val store = RespaldoArchivos(raiz)
        store.guardar(respaldo("20270101-100000-aaaaaaaa", "2027-01-01T10:00:00Z"))
        store.guardar(respaldo("20270102-100000-aaaaaaaa", "2027-01-02T10:00:00Z"))
        store.guardar(respaldo("20270103-100000-bbbbbbbb", "2027-01-03T10:00:00Z", s = Respaldos.serieLocal("OTRO")))
        assertEquals("20270102-100000-aaaaaaaa", RespaldoArchivos(raiz).ultimo("hivendor/tb009ka:9/x", serie)?.id)
        assertNull(store.ultimo("otro/fingerprint", serie))
    }

    @Test
    fun `HU-03 un respaldo que quedo a medias no se reutiliza`() {
        File(raiz, "20270101-100000-aaaaaaaa.tmp").mkdirs()
        File(raiz, "20270101-100000-aaaaaaaa.tmp/packages-f.txt").writeText("cortado")
        File(raiz, "sin-indice").mkdirs()
        assertNull(RespaldoArchivos(raiz).ultimo("hivendor/tb009ka:9/x", serie))
    }

    @Test
    fun `HU-03 no escribe fuera de la carpeta de respaldos`() {
        val store = RespaldoArchivos(raiz)
        assertFailsWith<IllegalArgumentException> { store.guardar(respaldo("../afuera", "2027-01-01T10:00:00Z")) }
        val malo = respaldo("20270101-100000-aaaaaaaa", "2027-01-01T10:00:00Z").copy(archivos = mapOf("../x.txt" to ""))
        assertFailsWith<IllegalArgumentException> { store.guardar(malo) }
    }

    @Test
    fun `HU-03 CA3 el zip para compartir tiene los 7 archivos`() {
        val store = RespaldoArchivos(raiz)
        val r = respaldo("20270101-133200-aaaaaaaa", "2027-01-01T13:32:00Z")
        val zip = store.zip(r, File(raiz, "compartir"))
        ZipFile(zip).use { z ->
            assertEquals(archivos.keys.toList(), z.entries().toList().map { it.name })
            assertEquals("adb_enabled=1\n", z.getInputStream(z.getEntry("settings-global.txt")).reader().readText())
        }
    }

    @Test
    fun `HU-03 como se muestra el respaldo`() {
        val r = respaldo("20270101-133200-aaaaaaaa", "2027-01-01T13:32:00Z")
        val arg = ZoneId.of("America/Argentina/Buenos_Aires")
        assertEquals("Respaldo del 01/01/2027 10:32", textoRespaldo(r, reutilizado = false, zona = arg))
        assertEquals("Respaldo del 01/01/2027 10:32 (de una conexión anterior)", textoRespaldo(r, reutilizado = true, zona = arg))
        assertEquals("14 B", tamano("adb_enabled=1\n"))
        assertEquals("2 KB", tamano("x".repeat(2000)))
    }
}
