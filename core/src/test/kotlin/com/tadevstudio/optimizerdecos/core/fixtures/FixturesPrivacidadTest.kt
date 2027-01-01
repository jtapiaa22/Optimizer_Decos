// Copyright (c) 2027 TADevStudio. Todos los derechos reservados.
package com.tadevstudio.optimizerdecos.core.fixtures

import kotlin.test.Test
import kotlin.test.assertTrue

/** RNF-04: los datos de prueba no pueden llevar datos privados de los decos de clientes. */
class FixturesPrivacidadTest {
    private val mac = Regex("""\b[0-9a-f]{2}(?::[0-9a-f]{2}){5}\b""", RegexOption.IGNORE_CASE)
    private val ipPrivada = Regex("""\b(?:10|192\.168|172\.(?:1[6-9]|2\d|3[01]))(?:\.\d{1,3}){2,3}\b""")
    private val claveSerie = Regex("""^\[[^\]]*serialno\]: \[(.*)]$""")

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
    fun `T-03 los numeros de serie estan tachados`() {
        for (f in Fixtures.todos().filter { it.name == "getprop.txt" }) {
            f.readLines().mapNotNull { claveSerie.find(it)?.groupValues?.get(1) }.forEach { valor ->
                assertTrue(valor == "REDACTADO" || valor.isEmpty(), "${f.parentFile.name}: serie sin tachar")
            }
        }
    }
}
