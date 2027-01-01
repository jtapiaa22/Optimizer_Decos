// Copyright (c) 2027 TADevStudio. Todos los derechos reservados.
package com.tadevstudio.optimizerdecos.core.catalogo

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** T-04: el catálogo semilla cumple el formato del contrato §5 (el parser real llega con HU-04). */
class CatalogoJsonTest {
    private val archivo =
        generateSequence(File("").absoluteFile) { it.parentFile }
            .map { File(it, "catalogo/catalogo.json") }
            .first { it.isFile }
    private val raiz = Json.parseToJsonElement(archivo.readText()).jsonObject
    private val entradas = raiz.getValue("entradas").jsonArray.map { it.jsonObject }

    private fun JsonObject.txt(k: String) = getValue(k).jsonPrimitive.content

    @Test
    fun `T-04 tiene version y entradas`() {
        assertTrue(raiz.getValue("version").jsonPrimitive.int >= 1)
        assertTrue(entradas.size >= 50)
    }

    @Test
    fun `T-04 cada entrada tiene los campos del contrato y valores validos`() {
        val paquete = Regex("""^[a-zA-Z][a-zA-Z0-9_]*(\.[a-zA-Z0-9_]+)*(\.\*)?$""")
        val categorias = setOf("CRITICO", "MALICIOSO", "BLOAT", "PREGUNTAR")
        val acciones = setOf("NINGUNA", "DESACTIVAR", "DESINSTALAR_USUARIO0", "PREGUNTAR")
        for (e in entradas) {
            val p = e.txt("paquete")
            assertTrue(paquete.matches(p), "paquete inválido: $p")
            assertTrue(e.txt("categoria") in categorias, "$p: categoría ${e.txt("categoria")}")
            assertTrue(e.txt("accion") in acciones, "$p: acción ${e.txt("accion")}")
            assertTrue(e.txt("motivo").isNotBlank() && e.txt("fuente").isNotBlank(), "$p: falta motivo o fuente")
            if (e.txt("categoria") == "CRITICO") assertEquals("NINGUNA", e.txt("accion"), "$p: un crítico no lleva acción")
        }
    }

    @Test
    fun `T-04 el catalogo solo tiene las claves del contrato`() {
        assertEquals(setOf("version", "entradas"), raiz.keys)
        for (e in entradas) assertEquals(setOf("paquete", "categoria", "accion", "motivo", "fuente"), e.keys, e.txt("paquete"))
    }

    @Test
    fun `T-04 ningun paquete de sistema de los fixtures queda desconocido`() {
        val exactos = entradas.map { it.txt("paquete") }.filterNot { it.endsWith("*") }.toSet()
        val prefijos = entradas.map { it.txt("paquete") }.filter { it.endsWith("*") }.map { it.dropLast(1) }
        val linea = Regex("""^package:(/system/\S+)=(\S+)$""")
        val faltan =
            generateSequence(archivo.parentFile.parentFile) { null }
                .map { File(it, "fixtures") }
                .first()
                .walkTopDown()
                .filter { it.name == "packages-f.txt" }
                .flatMap { f -> f.readLines().mapNotNull { linea.find(it.trim())?.groupValues?.get(2) } }
                .filterNot { p -> p in exactos || prefijos.any(p::startsWith) }
                .toSortedSet()
        assertTrue(faltan.isEmpty(), "Paquetes de /system sin clasificar en el catálogo: $faltan")
    }

    @Test
    fun `T-04 no hay paquetes repetidos`() {
        val ps = entradas.map { it.txt("paquete") }
        assertEquals(ps.size, ps.toSet().size, "repetidos: ${ps.groupBy { it }.filter { it.value.size > 1 }.keys}")
    }

    @Test
    fun `T-04 estan los criticos imprescindibles`() {
        val criticos = entradas.filter { it.txt("categoria") == "CRITICO" }.map { it.txt("paquete") }.toSet()
        val imprescindibles =
            setOf(
                "android",
                "com.android.systemui",
                "com.android.settings",
                "com.android.tv.settings",
                "com.android.shell",
                "com.google.android.packageinstaller",
                "com.android.providers.*",
                "com.android.inputmethod.*",
                "com.google.android.leanback.ime",
                "com.android.bluetooth",
                "com.android.inputdevices",
                "com.android.vending",
                "com.google.android.gms",
                "com.google.android.gsf",
                "com.jgx.launcher",
                "com.jgx.downloader",
            )
        assertTrue(criticos.containsAll(imprescindibles), "faltan: ${imprescindibles - criticos}")
    }
}
