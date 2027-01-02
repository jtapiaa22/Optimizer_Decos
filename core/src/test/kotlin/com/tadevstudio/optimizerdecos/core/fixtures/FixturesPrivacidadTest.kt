// Copyright (c) 2027 TADevStudio. Todos los derechos reservados.
package com.tadevstudio.optimizerdecos.core.fixtures

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.File
import kotlin.test.Test
import kotlin.test.assertTrue

/** RNF-04: los datos de prueba no pueden llevar datos privados de los decos de clientes. */
class FixturesPrivacidadTest {
    private val mac = Regex("""\b[0-9a-f]{2}(?::[0-9a-f]{2}){5}\b""", RegexOption.IGNORE_CASE)
    private val ipPrivada = Regex("""\b(?:10|192\.168|172\.(?:1[6-9]|2\d|3[01]))(?:\.\d{1,3}){2,3}\b""")
    private val claveSerie = Regex("""^\[[^\]]*(?:serialno|chipid|cpuid|deviceid)\]: \[(.*)]$""")

    @Test
    fun `T-03 hay fixtures`() {
        assertTrue(Fixtures.todos().size >= 10, "No se encontraron fixtures en ${Fixtures.raiz}")
    }

    @Test
    fun `T-03 ningun fixture tiene MAC reales`() {
        for (f in Fixtures.todos()) {
            val fugas =
                mac
                    .findAll(f.readText())
                    .map { it.value }
                    .filter { it != "00:00:00:00:00:00" }
                    .toList()
            assertTrue(fugas.isEmpty(), "${f.name}: MAC sin tachar $fugas")
        }
    }

    @Test
    fun `T-03 las IPs privadas quedaron en 192_168_0_x`() {
        for (f in Fixtures.todos()) {
            val fugas =
                ipPrivada
                    .findAll(f.readText())
                    .map { it.value }
                    .filterNot { it.startsWith("192.168.0.") }
                    .toList()
            assertTrue(fugas.isEmpty(), "${f.name}: IP sin tachar $fugas")
        }
    }

    @Test
    fun `T-03 las IPv4 en hex de proc net tcp quedaron en 192_168_0_x`() {
        val ipv4Hex = Regex("""(?<![0-9A-F])([0-9A-F]{8}):[0-9A-F]{4}\b""")
        for (f in Fixtures.todos().filter { it.name.startsWith("net-tcp") }) {
            val fugas =
                (ipv4Hex.findAll(f.readText()).map { it.groupValues[1] } + ipv4Mapeadas(f.readText()))
                    .map(::ipDesdeHex)
                    .filter { esPrivada(it) && !it.startsWith("192.168.0.") }
                    .toList()
            assertTrue(fugas.isEmpty(), "${f.parentFile.name}/${f.name}: IP sin tachar $fugas")
        }
    }

    @Test
    fun `T-03 no quedan IPv6 nativas en proc net tcp6`() {
        val permitidas = setOf("0".repeat(32), "00000000000000000000000001000000", "B80D0120000000000000000001000000")
        val ipv6Hex = Regex("""(?<![0-9A-F])([0-9A-F]{32}):""")
        for (f in Fixtures.todos().filter { it.name.startsWith("net-tcp") }) {
            val fugas =
                ipv6Hex
                    .findAll(f.readText())
                    .map { it.groupValues[1] }
                    .filterNot { it in permitidas || it.startsWith("0000000000000000FFFF0000") }
                    .toList()
            assertTrue(fugas.isEmpty(), "${f.parentFile.name}/${f.name}: IPv6 nativa sin tachar $fugas")
        }
    }

    private fun ipv4Mapeadas(texto: String) = Regex("""0000000000000000FFFF0000([0-9A-F]{8})""").findAll(texto).map { it.groupValues[1] }

    /** En /proc/net/tcp la IPv4 va en hex little-endian: "0A04A8C0" = 192.168.4.10. */
    private fun ipDesdeHex(h: String) = h.chunked(2).reversed().joinToString(".") { it.toInt(16).toString() }

    private fun esPrivada(ip: String): Boolean {
        val (a, b) = ip.split(".").map(String::toInt)
        return a == 10 || (a == 172 && b in 16..31) || (a == 192 && b == 168)
    }

    @Test
    fun `T-03 los numeros de serie estan tachados`() {
        for (f in Fixtures.todos().filter { it.name == "getprop.txt" }) {
            f.readLines().mapNotNull { claveSerie.find(it)?.groupValues?.get(1) }.forEach { valor ->
                assertTrue(valor == "REDACTADO" || valor.isEmpty(), "${f.parentFile.name}: serie sin tachar")
            }
        }
    }

    /** Las apps de terceros dicen qué usa el cliente (cámaras, servicios): solo quedan las del catálogo (las que instala la optimización y los malware). */
    @Test
    fun `T-08 las apps de terceros de los fixtures estan en el catalogo`() {
        val nombres =
            Json
                .parseToJsonElement(File(Fixtures.raiz.parentFile, "catalogo/catalogo.json").readText())
                .jsonObject
                .getValue("entradas")
                .jsonArray
                .map {
                    it.jsonObject
                        .getValue("paquete")
                        .jsonPrimitive.content
                }
        val exactos = nombres.filterNot { it.endsWith("*") }.toSet()
        val prefijos = nombres.filter { it.endsWith("*") }.map { it.dropLast(1) }
        for (f in Fixtures.todos().filter { it.name == "packages-3.txt" }) {
            val fuera =
                f
                    .readLines()
                    .map { it.removePrefix("package:").trim() }
                    .filter { it.isNotEmpty() && it !in exactos && prefijos.none(it::startsWith) }
            assertTrue(fuera.isEmpty(), "${f.parentFile.name}: apps del cliente sin quitar: $fuera")
        }
    }
}
