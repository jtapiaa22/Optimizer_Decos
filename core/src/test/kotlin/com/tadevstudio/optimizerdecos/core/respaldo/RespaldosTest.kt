// Copyright (c) 2027 TADevStudio. Todos los derechos reservados.
package com.tadevstudio.optimizerdecos.core.respaldo

import com.tadevstudio.optimizerdecos.core.diagnostico.FichaDeco
import com.tadevstudio.optimizerdecos.core.fixtures.Fixtures
import com.tadevstudio.optimizerdecos.core.shell.FakeShell
import com.tadevstudio.optimizerdecos.core.shell.ShellException
import com.tadevstudio.optimizerdecos.core.shell.ShellResult
import kotlinx.coroutines.runBlocking
import java.time.Instant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

class RespaldosTest {
    private val ficha =
        FichaDeco(
            modelo = "TB009KA",
            fabricante = "Hivendor",
            fingerprint = "google/walley/eros-p1:10/PPR1.180610.011/psqiu08120954:userdebug/test-keys",
            sdkReal = 28,
            versionDeclarada = "12.1",
            versionDeclaradaFalsa = true,
            ramRealMb = 1024,
            ramDeclaradaMb = 1024,
            ramFalsa = false,
            abi = "armeabi-v7a",
            resolucion = "1920x1080",
            densidad = 320,
            adbSeguro = false,
            launchersHome = emptyList(),
        )
    private val ahora = Instant.parse("2027-01-01T13:32:00Z")

    /** Los `settings` no se guardan en fixtures (datos de la casa): acá van unos inventados. */
    private fun shell(serie: String = "ABC123"): FakeShell {
        val getprop = Fixtures.texto("tb009ka-hisilicon", "getprop.txt").replace("[ro.serialno]: [REDACTADO]", "[ro.serialno]: [$serie]")
        return FakeShell(
            mapOf(
                "pm list packages -f" to FakeShell.ok(Fixtures.texto("tb009ka-hisilicon", "packages-f.txt")),
                "pm list packages -d" to FakeShell.ok(Fixtures.texto("tb009ka-hisilicon", "packages-disabled.txt")),
                "pm list packages -3" to FakeShell.ok(Fixtures.texto("tb009ka-hisilicon", "packages-3.txt")),
                "getprop" to FakeShell.ok(getprop),
                "getprop ro.serialno" to FakeShell.ok("$serie\n"),
                "settings list system" to FakeShell.ok("screen_brightness=102\n"),
                "settings list secure" to FakeShell.ok("default_input_method=com.android.inputmethod.latin/.LatinIME\n"),
                "settings list global" to FakeShell.ok("adb_enabled=1\n"),
            ),
        )
    }

    private class AlmacenEnMemoria : RespaldoStore {
        val guardados = mutableListOf<Respaldo>()

        override fun guardar(r: Respaldo) {
            guardados += r
        }

        override fun ultimo(
            fingerprint: String,
            serie: String,
        ) = guardados.filter { it.fingerprint == fingerprint && it.serie == serie }.maxByOrNull { it.fecha }
    }

    @Test
    fun `HU-03 CA2 el respaldo tiene los paquetes, getprop y los settings, con fecha y fingerprint`() {
        val r = runBlocking { Respaldos.crear(shell(), ficha, ahora) }
        assertEquals(
            listOf(
                "packages-f.txt",
                "packages-disabled.txt",
                "packages-3.txt",
                "getprop.txt",
                "settings-system.txt",
                "settings-secure.txt",
                "settings-global.txt",
            ),
            r.archivos.keys.toList(),
        )
        assertEquals(Fixtures.texto("tb009ka-hisilicon", "packages-f.txt"), r.archivos["packages-f.txt"])
        assertEquals("adb_enabled=1\n", r.archivos["settings-global.txt"])
        assertEquals(ahora, r.fecha)
        assertEquals(ficha.fingerprint, r.fingerprint)
        assertEquals(Respaldos.serieLocal("ABC123"), r.serie)
        assertTrue(r.id.startsWith("20270101-133200-"))
    }

    @Test
    fun `HU-03 CA2 un comando de solo lectura por llamada`() {
        val s = shell()
        runBlocking { Respaldos.crear(s, ficha, ahora) }
        assertEquals(Respaldos.COMANDOS.values.toList(), s.ejecutados)
        assertTrue(s.ejecutados.none { ';' in it || "&&" in it || '|' in it })
    }

    @Test
    fun `HU-03 CA1 sin respaldo del deco se crea y se guarda antes de seguir`() {
        val store = AlmacenEnMemoria()
        val a = runBlocking { Respaldos.asegurar(shell(), ficha, store, ahora) }
        assertEquals(false, a.reutilizado)
        assertEquals(listOf(a.respaldo), store.guardados)
    }

    @Test
    fun `HU-03 CA1 si un comando falla no queda un respaldo a medias`() {
        val store = AlmacenEnMemoria()
        val base = shell()
        val fallaSettings =
            object : com.tadevstudio.optimizerdecos.core.shell.DeviceShell {
                override suspend fun exec(
                    cmd: String,
                    timeoutMs: Long,
                ) = if (cmd == "settings list secure") ShellResult(255, "", "no") else base.exec(cmd, timeoutMs)
            }
        assertFailsWith<ShellException> { runBlocking { Respaldos.asegurar(fallaSettings, ficha, store, ahora) } }
        assertTrue(store.guardados.isEmpty())
    }

    @Test
    fun `HU-03 CA3 al reconectar al mismo deco se reutiliza el respaldo`() {
        val store = AlmacenEnMemoria()
        val primero = runBlocking { Respaldos.asegurar(shell(), ficha, store, ahora) }.respaldo
        val s = shell()
        val segundo = runBlocking { Respaldos.asegurar(s, ficha, store, ahora.plusSeconds(3600)) }
        assertEquals(true, segundo.reutilizado)
        assertEquals(primero, segundo.respaldo)
        assertEquals(listOf("getprop ro.serialno"), s.ejecutados, "no vuelve a respaldar")
    }

    @Test
    fun `HU-03 CA3 otro deco del mismo modelo y firmware tiene su propio respaldo`() {
        val store = AlmacenEnMemoria()
        val uno = runBlocking { Respaldos.asegurar(shell("ABC123"), ficha, store, ahora) }.respaldo
        val otro = runBlocking { Respaldos.asegurar(shell("XYZ789"), ficha, store, ahora) }
        assertEquals(false, otro.reutilizado)
        assertNotEquals(uno.serie, otro.respaldo.serie)
        assertEquals(2, store.guardados.size)
    }

    @Test
    fun `HU-03 CA3 se encuentra al reconectar aunque getprop completo no traiga la serie`() {
        val store = AlmacenEnMemoria()
        val base = shell()
        val sinSerieEnGetprop =
            object : com.tadevstudio.optimizerdecos.core.shell.DeviceShell {
                override suspend fun exec(
                    cmd: String,
                    timeoutMs: Long,
                ) = if (cmd == "getprop") FakeShell.ok("[ro.product.model]: [TB009KA]\n") else base.exec(cmd, timeoutMs)
            }
        runBlocking { Respaldos.asegurar(sinSerieEnGetprop, ficha, store, ahora) }
        assertEquals(true, runBlocking { Respaldos.asegurar(sinSerieEnGetprop, ficha, store, ahora) }.reutilizado)
    }

    @Test
    fun `HU-03 la serie se guarda como hash, nunca en claro en el indice`() {
        val h = Respaldos.serieLocal("ABC123")
        assertEquals(64, h.length)
        assertTrue("ABC123" !in h)
        assertEquals(h, Respaldos.serieLocal(" ABC123\n"))
    }
}
