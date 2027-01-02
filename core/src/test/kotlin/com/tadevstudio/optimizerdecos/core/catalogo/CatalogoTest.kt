// Copyright (c) 2027 TADevStudio. Todos los derechos reservados.
package com.tadevstudio.optimizerdecos.core.catalogo

import com.tadevstudio.optimizerdecos.core.fixtures.Fixtures
import com.tadevstudio.optimizerdecos.core.shell.FakeShell
import com.tadevstudio.optimizerdecos.core.shell.ShellException
import com.tadevstudio.optimizerdecos.core.shell.ShellResult
import kotlinx.coroutines.runBlocking
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class CatalogoTest {
    private val catalogo = Catalogo.desdeJson(File(Fixtures.raiz.parentFile, "catalogo/catalogo.json").readText())

    private fun paquete(
        nombre: String,
        sistema: Boolean = true,
    ) = PaqueteInstalado(
        nombre,
        10000,
        if (sistema) "/system/app/X/X.apk" else "/data/app/$nombre-1/base.apk",
        sistema,
        true,
        "1.0",
        null,
        null,
        null,
        false,
        emptySet(),
        false,
    )

    /** La TB009KA real, con los 7 comandos del inventario. */
    private fun tb009ka(extra: Map<String, ShellResult> = emptyMap()): FakeShell {
        val c = "tb009ka-hisilicon"
        return FakeShell(
            mapOf(
                "pm list packages -f" to FakeShell.ok(Fixtures.texto(c, "packages-f.txt")),
                "pm list packages -U" to FakeShell.ok(Fixtures.texto(c, "packages-U.txt")),
                "pm list packages -i" to FakeShell.ok(Fixtures.texto(c, "packages-i.txt")),
                "pm list packages -d" to FakeShell.ok(Fixtures.texto(c, "packages-disabled.txt")),
                "pm list packages -s" to FakeShell.ok(Fixtures.texto(c, "packages-s.txt")),
                "dumpsys package packages" to FakeShell.ok(Fixtures.texto(c, "dumpsys-packages.txt")),
                "settings get secure enabled_accessibility_services" to FakeShell.ok(Fixtures.texto(c, "accesibilidad.txt")),
            ) + extra,
        )
    }

    private fun escanear(shell: FakeShell) = runBlocking { Inventario.leer(shell) }.map(catalogo::clasificar)

    @Test
    fun `HU-04 el catalogo del repo se lee con el parser real`() {
        assertTrue(catalogo.version >= 2)
        assertTrue(catalogo.entradas.size >= 100)
    }

    @Test
    fun `HU-04 un catalogo con otro formato o un critico con accion es invalido`() {
        assertFailsWith<CatalogoInvalido> { Catalogo.desdeJson("{}") }
        assertFailsWith<CatalogoInvalido> { Catalogo.desdeJson("no es json") }
        val base = """{"version":1,"entradas":[{"paquete":"%s","categoria":"%s","accion":"%s","motivo":"m","fuente":"f"}]}"""
        assertFailsWith<CatalogoInvalido> { Catalogo.desdeJson(base.format("android", "CRITICO", "DESACTIVAR")) }
        assertFailsWith<CatalogoInvalido> { Catalogo.desdeJson(base.format("com.x;rm", "BLOAT", "DESACTIVAR")) }
        assertFailsWith<CatalogoInvalido> { Catalogo.desdeJson(base.format("com.x", "RARO", "DESACTIVAR")) }
        assertEquals(1, Catalogo.desdeJson(base.format("com.x.*", "BLOAT", "DESACTIVAR")).entradas.size)
    }

    @Test
    fun `HU-04 exacto gana sobre prefijo y entre prefijos el mas largo`() {
        val c =
            Catalogo(
                1,
                listOf(
                    EntradaCatalogo("com.sdt.*", Categoria.CRITICO, AccionSugerida.NINGUNA, "corto", "f"),
                    EntradaCatalogo("com.sdt.ota.*", Categoria.PREGUNTAR, AccionSugerida.PREGUNTAR, "largo", "f"),
                    EntradaCatalogo("com.sdt.ota.x", Categoria.BLOAT, AccionSugerida.DESACTIVAR, "exacto", "f"),
                ),
            )
        assertEquals("exacto", c.clasificar(paquete("com.sdt.ota.x")).motivo)
        assertEquals("largo", c.clasificar(paquete("com.sdt.ota.y")).motivo)
        assertEquals("corto", c.clasificar(paquete("com.sdt.z")).motivo)
        assertEquals(Categoria.DESCONOCIDO, c.clasificar(paquete("com.sdtx")).categoria, "el prefijo es hasta el punto")
    }

    @Test
    fun `HU-04 CA1 com core rss es Malicioso, va arriba y tiene su motivo`() {
        val conRss =
            tb009ka(
                mapOf(
                    "pm list packages -f" to
                        FakeShell.ok(
                            Fixtures.texto("tb009ka-hisilicon", "packages-f.txt") +
                                "package:/data/app/com.core.rss-1/base.apk=com.core.rss\n",
                        ),
                ),
            )
        val lista = ordenParaMostrar(escanear(conRss))
        val rss = lista.first { it.paquete.paquete == "com.core.rss" }
        assertEquals(Categoria.MALICIOSO, rss.categoria)
        assertTrue(rss.motivo!!.isNotBlank())
        assertTrue(lista.takeWhile { it.categoria == Categoria.MALICIOSO }.any { it.paquete.paquete == "com.core.rss" })
        assertEquals(Categoria.MALICIOSO, lista.first().categoria)
        assertEquals(Categoria.CRITICO, lista.last().categoria)
    }

    @Test
    fun `HU-04 CA2 systemui es critico y no seleccionable`() {
        val systemui = escanear(tb009ka()).first { it.paquete.paquete == "com.android.systemui" }
        assertEquals(Categoria.CRITICO, systemui.categoria)
        assertFalse(seleccionable(systemui, modoAvanzado = false))
        assertFalse(seleccionable(systemui, modoAvanzado = true), "ni con el modo avanzado")
        assertEquals(NO_CRITICO, motivoNoSeleccionable(systemui, true))
    }

    @Test
    fun `HU-04 ningun critico del catalogo es seleccionable`() {
        for (e in catalogo.entradas.filter { it.categoria == Categoria.CRITICO }) {
            val app = catalogo.clasificar(paquete(e.paquete.removeSuffix("*") + if (e.paquete.endsWith("*")) "x" else ""))
            assertFalse(seleccionable(app, modoAvanzado = true), e.paquete)
        }
    }

    @Test
    fun `HU-04 CA3 un paquete fuera del catalogo es Desconocido con sus datos`() {
        val c = "tb009ka-hisilicon"
        val shell =
            tb009ka(
                mapOf(
                    "pm list packages -f" to
                        FakeShell.ok(Fixtures.texto(c, "packages-f.txt") + "package:/data/app/com.raro.app-1/base.apk=com.raro.app\n"),
                    "pm list packages -i" to
                        FakeShell.ok(Fixtures.texto(c, "packages-i.txt") + "package:com.raro.app  installer=com.android.vending\n"),
                    "dumpsys package packages" to
                        FakeShell.ok(
                            Fixtures.texto(c, "dumpsys-packages.txt") +
                                "  Package [com.raro.app] (abc):\n    userId=10099\n    versionName=3.2 beta\n" +
                                "    firstInstallTime=2026-12-01 10:00:00\n    lastUpdateTime=2026-12-02 11:00:00\n" +
                                "    install permissions:\n      android.permission.INTERNET: granted=true\n" +
                                "      android.permission.CAMERA: granted=false\n",
                        ),
                ),
            )
        val raro = escanear(shell).first { it.paquete.paquete == "com.raro.app" }
        assertEquals(Categoria.DESCONOCIDO, raro.categoria)
        assertNull(raro.motivo)
        with(raro.paquete) {
            assertFalse(esSistema)
            assertEquals("3.2 beta", versionName)
            assertEquals("com.android.vending", instaladoPor)
            assertEquals("2026-12-01 10:00:00", primeraInstalacion)
            assertEquals(10099, uid)
            assertEquals(setOf("android.permission.INTERNET"), permisosConcedidos)
        }
    }

    @Test
    fun `HU-04 CA3 datos reales de la TB009KA`() {
        val apps = escanear(tb009ka()).associateBy { it.paquete.paquete }
        assertEquals(55, apps.size)
        with(apps.getValue("com.android.systemui").paquete) {
            assertTrue(esSistema)
            assertEquals("9", versionName)
            assertEquals("/system/priv-app/SystemUI/SystemUI.apk", codePath)
        }
        with(apps.getValue("com.jgx.launcher").paquete) {
            assertFalse(esSistema)
            assertNull(versionName, "el dumpsys dice versionName=null")
            assertEquals("2026-11-23 13:39:55", primeraInstalacion)
            assertTrue("android.permission.REQUEST_DELETE_PACKAGES" in permisosConcedidos)
        }
        assertFalse(apps.getValue("com.lz.sysplugin").paquete.habilitado, "está en pm list packages -d")
        assertTrue(apps.getValue("com.hivendor.android.hiRMService").paquete.accesibilidadActiva)
    }

    @Test
    fun `HU-04 CA5 un Desconocido de system solo se marca con el modo avanzado`() {
        val app = catalogo.clasificar(paquete("com.fabricante.raro", sistema = true))
        assertEquals(Categoria.DESCONOCIDO, app.categoria)
        assertFalse(seleccionable(app, modoAvanzado = false))
        assertEquals(ACTIVA_MODO_AVANZADO, motivoNoSeleccionable(app, false))
        assertTrue(seleccionable(app, modoAvanzado = true))
    }

    @Test
    fun `HU-04 CA6 un Desconocido instalado por el usuario se marca siempre`() {
        val app = catalogo.clasificar(paquete("com.usuario.raro", sistema = false))
        assertTrue(seleccionable(app, modoAvanzado = false))
        assertTrue(seleccionable(app, modoAvanzado = true))
    }

    @Test
    fun `HU-04 una app de sistema actualizada cuenta como sistema y no como del usuario`() {
        val c = "tb009ka-hisilicon"
        val shell =
            tb009ka(
                mapOf(
                    "pm list packages -f" to
                        FakeShell.ok(Fixtures.texto(c, "packages-f.txt") + "package:/data/app/com.fab.x-1/base.apk=com.fab.x\n"),
                    "pm list packages -s" to FakeShell.ok(Fixtures.texto(c, "packages-s.txt") + "package:com.fab.x\n"),
                ),
            )
        val x = escanear(shell).first { it.paquete.paquete == "com.fab.x" }
        assertTrue(x.paquete.esSistema)
        assertTrue(x.paquete.actualizadoEnData)
        assertFalse(seleccionable(x, modoAvanzado = false), "sigue siendo un Desconocido de sistema")
    }

    @Test
    fun `HU-04 sin la lista de paquetes no hay escaneo, y sin dumpsys salen igual`() {
        assertFailsWith<ShellException> { escanear(tb009ka(mapOf("pm list packages -f" to ShellResult(1, "", "no")))) }
        val sinDumpsys = escanear(tb009ka(mapOf("dumpsys package packages" to ShellResult(1, "", "no"))))
        assertEquals(55, sinDumpsys.size)
        assertTrue(sinDumpsys.all { it.paquete.versionName == null })
    }

    @Test
    fun `HU-04 el escaneo corre un comando de lectura por llamada`() {
        val s = tb009ka()
        escanear(s)
        assertEquals(7, s.ejecutados.size)
        assertTrue(s.ejecutados.none { ';' in it || "&&" in it || '|' in it })
        assertTrue(
            s.ejecutados.all { it.startsWith("pm list packages") || it.startsWith("dumpsys package") || it.startsWith("settings get") },
        )
    }

    @Test
    fun `HU-04 CA4 300 paquetes se clasifican muy por debajo de 30 s`() {
        val nombres = (1..300).map { "com.prueba.app$it" }
        val f = nombres.joinToString("\n") { "package:/system/app/$it/$it.apk=$it" }
        val dumpsys = "Packages:\n" + nombres.joinToString("") { "  Package [$it] (1):\n    userId=10001\n    versionName=1.$it\n" }
        val shell =
            tb009ka(
                mapOf(
                    "pm list packages -f" to FakeShell.ok(f),
                    "pm list packages -s" to FakeShell.ok(nombres.joinToString("\n") { "package:$it" }),
                    "dumpsys package packages" to FakeShell.ok(dumpsys),
                ),
            )
        val inicio = System.nanoTime()
        val apps = escanear(shell)
        val ms = (System.nanoTime() - inicio) / 1_000_000
        assertEquals(300, apps.size)
        assertTrue(ms < 3_000, "el trabajo del celular tiene que ser chico: el resto del límite es la red ($ms ms)")
    }
}
