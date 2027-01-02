// Copyright (c) 2027 TADevStudio. Todos los derechos reservados.
package com.tadevstudio.optimizerdecos.core.diagnostico

import com.tadevstudio.optimizerdecos.core.fixtures.Fixtures
import com.tadevstudio.optimizerdecos.core.shell.DeviceShell
import com.tadevstudio.optimizerdecos.core.shell.FakeShell
import com.tadevstudio.optimizerdecos.core.shell.ShellException
import com.tadevstudio.optimizerdecos.core.shell.ShellResult
import kotlinx.coroutines.runBlocking
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class FichaTest {
    /** Cada comando de la ficha contesta con su archivo del fixture; si la caja no lo tiene, falla (exit 1). */
    private fun shellDe(caja: String): FakeShell {
        val archivos =
            mapOf(
                "getprop" to "getprop.txt",
                "cat /proc/zoneinfo" to "zoneinfo.txt",
                "cat /proc/meminfo" to "meminfo.txt",
                "wm size" to "wm-size.txt",
                "wm density" to "wm-density.txt",
                "cmd package query-activities -a android.intent.action.MAIN -c android.intent.category.HOME" to "home.txt",
            )
        return FakeShell(
            archivos.mapValues { (_, archivo) ->
                val f = File(File(Fixtures.raiz, caja), archivo)
                if (f.isFile) FakeShell.ok(f.readText()) else ShellResult(1, "", "no está en el fixture")
            },
        )
    }

    private fun ficha(caja: String) = runBlocking { Diagnostico.leerFicha(shellDe(caja)) }

    @Test
    fun `HU-02 CA1 un deco que dice Android 14 con SDK 25 es un 7-1 y la version declarada es falsa`() {
        val f = ficha("sintetico-mbox-rk322x")
        assertEquals(25, f.sdkReal)
        assertEquals("7.1", versionPorSdk(f.sdkReal))
        assertEquals("14.0", f.versionDeclarada)
        assertTrue(f.versionDeclaradaFalsa)
    }

    @Test
    fun `HU-02 CA1 la TB009KA dice 12-1 con SDK 28 y el Flow dice la verdad`() {
        assertTrue(ficha("tb009ka-hisilicon").versionDeclaradaFalsa)
        val flow = ficha("flowbox-f1-amlogic")
        assertEquals(31, flow.sdkReal)
        assertFalse(flow.versionDeclaradaFalsa)
    }

    @Test
    fun `HU-02 CA2 con MemTotal de 8 GB y zoneinfo de 1 GB la RAM real es 1 GB y la declarada es falsa`() {
        val f = ficha("sintetico-mbox-rk322x")
        assertEquals(1024, f.ramRealMb)
        assertEquals(7983, f.ramDeclaradaMb)
        assertTrue(f.ramFalsa)
    }

    @Test
    fun `HU-02 CA2 en decos honestos la RAM declarada no se marca falsa`() {
        val tb = ficha("tb009ka-hisilicon")
        assertEquals(1024, tb.ramRealMb)
        assertFalse(tb.ramFalsa)
        val flow = ficha("flowbox-f1-amlogic")
        assertEquals(2048, flow.ramRealMb)
        assertEquals(1937, flow.ramDeclaradaMb)
        assertFalse(flow.ramFalsa)
    }

    @Test
    fun `HU-02 CA3 adb seguro solo con ro-adb-secure igual a 1`() {
        assertFalse(ficha("sintetico-mbox-rk322x").adbSeguro, "ro.adb.secure=0")
        assertFalse(ficha("tb009ka-hisilicon").adbSeguro, "ro.adb.secure vacío")
        assertTrue(ficha("flowbox-f1-amlogic").adbSeguro)
    }

    @Test
    fun `HU-02 CA4 la ficha trae los launchers que responden a HOME`() {
        assertEquals(
            listOf("com.jgx.launcher/com.jgx.launcher.Launcher", "com.android.tv.settings/com.android.tv.settings.system.FallbackHome"),
            ficha("flowbox-f1-amlogic").launchersHome,
        )
        assertTrue(ficha("tb009ka-hisilicon").launchersHome.contains("com.jgx.launcher/com.jgx.launcher.Launcher"))
        assertEquals(emptyList(), ficha("sintetico-mbox-rk322x").launchersHome, "sin cmd package (o falla): lista vacía")
    }

    @Test
    fun `HU-02 la ficha lee modelo, ABI y pantalla`() {
        val f = ficha("flowbox-f1-amlogic")
        assertEquals("FlowBox-F1", f.modelo)
        assertEquals("SkyworthDigital", f.fabricante)
        assertEquals("armeabi-v7a", f.abi)
        assertEquals("1920x1080", f.resolucion)
        assertEquals(320, f.densidad)
        assertTrue(f.fingerprint.startsWith("FLOW/HP40A/"))
        val mbox = ficha("sintetico-mbox-rk322x")
        assertEquals("1280x720", mbox.resolucion)
        assertEquals(160, mbox.densidad)
    }

    @Test
    fun `HU-02 versiones por SDK y lo que no es falso`() {
        assertEquals("9", versionPorSdk(28))
        assertEquals("12L", versionPorSdk(32))
        assertEquals("SDK 99", versionPorSdk(99))
        assertFalse(versionDeclaradaFalsa(25, "7.1.2"))
        assertFalse(versionDeclaradaFalsa(32, "12"))
        assertTrue(versionDeclaradaFalsa(28, "9x"))
        assertTrue(versionDeclaradaFalsa(25, "7.0"))
        assertFalse(versionDeclaradaFalsa(24, "7"), "forma corta del 7.0")
        assertFalse(versionDeclaradaFalsa(32, "12L"))
        assertFalse(versionDeclaradaFalsa(24, "7.0"))
        assertEquals("1280x720", resolucionDesdeWm("Physical size: 1920x1080\nOverride size: 1280x720"))
    }

    @Test
    fun `HU-02 sin getprop no hay ficha, en vez de un ADB abierto y un SDK 0 inventados`() {
        val shell = FakeShell(mapOf("getprop" to ShellResult(1, "", "inaccesible")))
        assertFailsWith<ShellException> { runBlocking { Diagnostico.leerFicha(shell) } }
        assertEquals(listOf("getprop"), shell.ejecutados, "ni siquiera sigue con los demás comandos")
    }

    @Test
    fun `HU-02 si falla zoneinfo la RAM real queda sin leer y no se marca falsa`() {
        val base = shellDe("flowbox-f1-amlogic")
        val sinZoneinfo =
            object : DeviceShell {
                override suspend fun exec(
                    cmd: String,
                    timeoutMs: Long,
                ) = if (cmd == "cat /proc/zoneinfo") ShellResult(1, "", "no") else base.exec(cmd, timeoutMs)
            }
        val f = runBlocking { Diagnostico.leerFicha(sinZoneinfo) }
        assertEquals(0, f.ramRealMb)
        assertFalse(f.ramFalsa)
        assertTrue(f.adbSeguro, "lo demás se lee igual")
    }

    @Test
    fun `HU-02 la ficha usa un comando de solo lectura por llamada`() {
        val shell = shellDe("tb009ka-hisilicon")
        runBlocking { Diagnostico.leerFicha(shell) }
        assertTrue(shell.ejecutados.none { ';' in it || "&&" in it || '|' in it })
        assertTrue(
            shell.ejecutados.all {
                it.startsWith("getprop") ||
                    it.startsWith("cat /proc/") ||
                    it.startsWith("wm ") ||
                    it.startsWith("cmd package query")
            },
        )
    }
}
