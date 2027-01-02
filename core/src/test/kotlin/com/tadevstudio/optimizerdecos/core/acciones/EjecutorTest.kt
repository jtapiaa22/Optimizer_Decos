// Copyright (c) 2027 TADevStudio. Todos los derechos reservados.
package com.tadevstudio.optimizerdecos.core.acciones

import com.tadevstudio.optimizerdecos.core.catalogo.AccionSugerida
import com.tadevstudio.optimizerdecos.core.catalogo.AppClasificada
import com.tadevstudio.optimizerdecos.core.catalogo.Catalogo
import com.tadevstudio.optimizerdecos.core.catalogo.Categoria
import com.tadevstudio.optimizerdecos.core.catalogo.PaqueteInstalado
import com.tadevstudio.optimizerdecos.core.diagnostico.FichaDeco
import com.tadevstudio.optimizerdecos.core.fixtures.Fixtures
import com.tadevstudio.optimizerdecos.core.respaldo.Respaldo
import com.tadevstudio.optimizerdecos.core.respaldo.RespaldoStore
import com.tadevstudio.optimizerdecos.core.respaldo.Respaldos
import com.tadevstudio.optimizerdecos.core.shell.DeviceShell
import com.tadevstudio.optimizerdecos.core.shell.ShellException
import com.tadevstudio.optimizerdecos.core.shell.ShellResult
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import java.io.File
import java.time.Instant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue

class EjecutorTest {
    private val catalogo = Catalogo.desdeJson(File(Fixtures.raiz.parentFile, "catalogo/catalogo.json").readText())
    private val ficha =
        FichaDeco(
            "TB009KA",
            "Hivendor",
            "hivendor/tb009ka:9/x",
            28,
            "12.1",
            true,
            1024,
            1024,
            false,
            "armeabi-v7a",
            null,
            null,
            false,
            emptyList(),
        )
    private val serie = "SERIE1"

    private class JournalEnMemoria : Journal {
        val lineas = mutableListOf<String>()
        private var siguiente = 1L

        /** Lo que había en el journal cada vez que se ejecutó un comando en el deco. */
        val alEjecutar = mutableListOf<Pair<String, List<EntradaJournal>>>()

        override fun registrar(e: EntradaJournal): Long {
            val id = siguiente++
            lineas += FormatoJournal.registro(e.copy(id = id))
            return id
        }

        override fun actualizar(
            id: Long,
            estado: EstadoAccion,
            salida: String,
        ) {
            lineas += FormatoJournal.cambio(id, estado, salida)
        }

        override fun deDeco(fingerprint: String) = FormatoJournal.reconstruir(lineas.asSequence()).filter { it.fingerprint == fingerprint }
    }

    private inner class ConRespaldo : RespaldoStore {
        override fun guardar(r: Respaldo) = Unit

        override fun ultimo(
            fingerprint: String,
            serie: String,
        ) = if (fingerprint == ficha.fingerprint && serie == Respaldos.serieLocal(this@EjecutorTest.serie)) {
            Respaldo("r1", Instant.EPOCH, fingerprint, serie, emptyMap())
        } else {
            null
        }
    }

    /** Deco que contesta como un Android real; [respuestas] pisa comandos puntuales. [cortarEn] simula perder la conexión. */
    private inner class Deco(
        val journal: JournalEnMemoria,
        val respuestas: Map<String, ShellResult> = emptyMap(),
        val cortarEn: String? = null,
    ) : DeviceShell {
        val ejecutados = mutableListOf<String>()

        override suspend fun exec(
            cmd: String,
            timeoutMs: Long,
        ): ShellResult {
            if (cmd == "getprop ro.serialno") return ShellResult(0, "$serie\n", "")
            if (cmd == cortarEn) throw ShellException("se cortó")
            ejecutados += cmd
            journal.alEjecutar += cmd to journal.deDeco(ficha.fingerprint)
            respuestas[cmd]?.let { return it }
            val p = cmd.substringAfterLast(' ').takeUnless { "appops" in cmd } ?: cmd.split(' ')[3]
            return when {
                cmd.startsWith("pm disable-user") -> ShellResult(0, "Package $p new state: disabled-user\n", "")
                cmd.startsWith("pm enable") -> ShellResult(0, "Package $p new state: enabled\n", "")
                cmd.startsWith("pm uninstall") -> ShellResult(0, "Success\n", "")
                cmd.startsWith("cmd package install-existing") -> ShellResult(0, "Package $p installed for user: 0\n", "")
                cmd.startsWith("pm suspend") -> ShellResult(0, "Package $p new suspended state: true\n", "")
                cmd.startsWith("pm unsuspend") -> ShellResult(0, "Package $p new suspended state: false\n", "")
                cmd.startsWith("cmd appops set") -> ShellResult(0, "", "")
                else -> ShellResult(1, "", "no esperado: $cmd")
            }
        }
    }

    private fun aplicar(
        deco: Deco,
        acciones: List<Accion>,
        store: RespaldoStore = ConRespaldo(),
    ) = runBlocking { Ejecutor(catalogo, deco.journal, store).aplicar(deco, ficha, acciones).toList() }

    private fun finales(emitidas: List<EntradaJournal>) = emitidas.filter { it.estado != EstadoAccion.PENDIENTE }

    @Test
    fun `HU-05 RNF-02 sin respaldo no se ejecuta ningun tipo de accion`() {
        val tipos =
            listOf(
                Accion.Desactivar("com.x"),
                Accion.Reactivar("com.x"),
                Accion.DesinstalarUsuario0("com.x"),
                Accion.Reinstalar("com.x"),
                Accion.Suspender("com.x"),
                Accion.Dessuspender("com.x"),
            )
        for (a in tipos) {
            val deco = Deco(JournalEnMemoria())
            val sinRespaldo =
                object : RespaldoStore {
                    override fun guardar(r: Respaldo) = Unit

                    override fun ultimo(
                        fingerprint: String,
                        serie: String,
                    ): Respaldo? = null
                }
            assertFailsWith<SinRespaldo>(a.toString()) { aplicar(deco, listOf(a), sinRespaldo) }
            assertTrue(deco.ejecutados.isEmpty(), "$a: no se tocó el deco")
            assertTrue(deco.journal.lineas.isEmpty(), "$a: ni se registró")
        }
    }

    @Test
    fun `HU-05 RNF-01 cada accion queda registrada con su inversa antes de ejecutarse`() {
        val deco = Deco(JournalEnMemoria())
        aplicar(deco, listOf(Accion.Desactivar("com.android.htmlviewer"), Accion.DesinstalarUsuario0("com.core.rss")))
        for ((cmd, journal) in deco.journal.alEjecutar) {
            val p = cmd.substringAfterLast(' ')
            val e = journal.last { it.accion.paquete == p }
            assertEquals(EstadoAccion.PENDIENTE, e.estado, "$cmd: estaba PENDIENTE al ejecutarse")
            assertEquals(e.accion.inversa(), e.inversa)
        }
        assertEquals(
            listOf(
                Accion.Reactivar("com.android.htmlviewer"),
                Accion.Reinstalar("com.core.rss"),
            ),
            deco.journal.deDeco(ficha.fingerprint).map {
                it.inversa
            },
        )
    }

    @Test
    fun `HU-05 CA2 desactivar queda OK con la salida del deco`() {
        val deco = Deco(JournalEnMemoria())
        val e = finales(aplicar(deco, listOf(Accion.Desactivar("com.android.htmlviewer")))).single()
        assertEquals(EstadoAccion.OK, e.estado)
        assertEquals("Package com.android.htmlviewer new state: disabled-user", e.salida)
        assertEquals(listOf("pm disable-user --user 0 com.android.htmlviewer"), deco.ejecutados)
    }

    @Test
    fun `HU-05 CA3 si el deco responde whitelist se suspende y se informa`() {
        val whitelist = ShellResult(0, "Info: com.sdt.ota is in whitelist, there is no permission to excute.\n", "")
        val deco = Deco(JournalEnMemoria(), mapOf("pm disable-user --user 0 com.sdt.ota" to whitelist))
        val f = finales(aplicar(deco, listOf(Accion.Desactivar("com.sdt.ota"))))
        assertEquals(listOf(EstadoAccion.REEMPLAZADA_POR_SUSPENDER, EstadoAccion.OK), f.map { it.estado })
        assertEquals(Accion.Suspender("com.sdt.ota"), f[1].accion)
        assertEquals(
            listOf(
                "pm disable-user --user 0 com.sdt.ota",
                "pm suspend com.sdt.ota",
                "cmd appops set com.sdt.ota RUN_ANY_IN_BACKGROUND ignore",
            ),
            deco.ejecutados,
        )
        assertEquals(
            Accion.Dessuspender("com.sdt.ota"),
            deco.journal
                .deDeco(ficha.fingerprint)
                .last()
                .inversa,
        )
    }

    @Test
    fun `HU-05 CA4 de a una, y un error del deco no frena el resto`() {
        val falla = ShellResult(0, "Error: java.lang.IllegalArgumentException: Unknown package: com.no.esta\n", "")
        val deco = Deco(JournalEnMemoria(), mapOf("pm disable-user --user 0 com.no.esta" to falla))
        val emitidas =
            aplicar(
                deco,
                listOf(
                    Accion.Desactivar("com.android.htmlviewer"),
                    Accion.Desactivar("com.no.esta"),
                    Accion.DesinstalarUsuario0("com.core.rss"),
                ),
            )
        assertEquals(
            listOf(
                EstadoAccion.PENDIENTE,
                EstadoAccion.OK,
                EstadoAccion.PENDIENTE,
                EstadoAccion.FALLO,
                EstadoAccion.PENDIENTE,
                EstadoAccion.OK,
            ),
            emitidas.map { it.estado },
            "cada una empieza y termina antes de la siguiente",
        )
        assertTrue("Unknown package" in emitidas[3].salida, "se ve el error del deco")
    }

    @Test
    fun `HU-05 CA5 un Critico se rechaza venga de donde venga`() {
        val deco = Deco(JournalEnMemoria())
        val f =
            finales(
                aplicar(
                    deco,
                    listOf(Accion.Desactivar("com.android.systemui"), Accion.DesinstalarUsuario0("com.android.providers.settings")),
                ),
            )
        assertTrue(f.all { it.estado == EstadoAccion.RECHAZADA_PROTEGIDO && it.salida == Ejecutor.PROTEGIDO })
        assertTrue(deco.ejecutados.isEmpty(), "no se mandó nada al deco")
    }

    @Test
    fun `HU-05 un nombre de paquete raro no llega a armar un comando`() {
        val deco = Deco(JournalEnMemoria())
        val f = finales(aplicar(deco, listOf(Accion.Desactivar("com.x;reboot"))))
        assertEquals(EstadoAccion.RECHAZADA_PROTEGIDO, f.single().estado)
        assertTrue(deco.ejecutados.isEmpty())
        assertFailsWith<IllegalArgumentException> { Accion.Desactivar("com.x && reboot").comandos() }
    }

    @Test
    fun `HU-05 RNF-07 si se corta a mitad del lote el journal dice exactamente lo confirmado`() {
        val journal = JournalEnMemoria()
        val deco = Deco(journal, cortarEn = "pm disable-user --user 0 com.android.bookmarkprovider")
        val lote =
            listOf(
                Accion.Desactivar("com.android.htmlviewer"),
                Accion.Desactivar("com.android.bookmarkprovider"),
                Accion.Desactivar("com.google.android.feedback"),
            )
        assertFailsWith<ShellException> { aplicar(deco, lote) }
        val estado = journal.deDeco(ficha.fingerprint).associate { it.accion.paquete to it.estado }
        assertEquals(
            mapOf("com.android.htmlviewer" to EstadoAccion.OK, "com.android.bookmarkprovider" to EstadoAccion.PENDIENTE),
            estado,
            "la que se cortó queda sin confirmar y la que no empezó no aparece",
        )
    }

    @Test
    fun `HU-05 cada tipo de accion tiene sus comandos y su inversa`() {
        val p = "com.x"
        assertEquals(listOf("pm disable-user --user 0 com.x"), Accion.Desactivar(p).comandos())
        assertEquals(listOf("pm enable com.x"), Accion.Reactivar(p).comandos())
        assertEquals(listOf("pm uninstall --user 0 com.x"), Accion.DesinstalarUsuario0(p).comandos())
        assertEquals(listOf("cmd package install-existing com.x"), Accion.Reinstalar(p).comandos())
        assertEquals(listOf("pm suspend com.x", "cmd appops set com.x RUN_ANY_IN_BACKGROUND ignore"), Accion.Suspender(p).comandos())
        assertEquals(listOf("pm unsuspend com.x", "cmd appops set com.x RUN_ANY_IN_BACKGROUND allow"), Accion.Dessuspender(p).comandos())
        for (a in listOf(Accion.Desactivar(p), Accion.DesinstalarUsuario0(p), Accion.Suspender(p))) assertEquals(a, a.inversa().inversa())
    }

    @Test
    fun `HU-05 accion que le toca a cada app`() {
        fun app(
            c: Categoria,
            a: AccionSugerida,
        ) = AppClasificada(PaqueteInstalado("com.x", null, null, true, true, null, null, null, null, false, emptySet(), false), c, a, null)
        assertEquals(Accion.DesinstalarUsuario0("com.x"), accionPara(app(Categoria.MALICIOSO, AccionSugerida.DESINSTALAR_USUARIO0)))
        assertEquals(Accion.Desactivar("com.x"), accionPara(app(Categoria.BLOAT, AccionSugerida.DESACTIVAR)))
        assertEquals(Accion.Desactivar("com.x"), accionPara(app(Categoria.PREGUNTAR, AccionSugerida.PREGUNTAR)))
        assertEquals(Accion.Desactivar("com.x"), accionPara(app(Categoria.DESCONOCIDO, AccionSugerida.NINGUNA)))
        assertNull(accionPara(app(Categoria.CRITICO, AccionSugerida.NINGUNA)))
    }

    @Test
    fun `HU-05 el journal se reconstruye y saltea una linea cortada`() {
        val e =
            EntradaJournal(
                7,
                "fp",
                Accion.Suspender("com.x"),
                Accion.Dessuspender("com.x"),
                EstadoAccion.PENDIENTE,
                "",
                Instant.parse("2027-01-01T10:00:00Z"),
            )
        val lineas =
            sequenceOf(FormatoJournal.registro(e), FormatoJournal.cambio(7, EstadoAccion.OK, "hecho \"ok\"\nlínea 2"), """{"tipo":"camb""")
        assertEquals(listOf(e.copy(estado = EstadoAccion.OK, salida = "hecho \"ok\"\nlínea 2")), FormatoJournal.reconstruir(lineas))
    }
}
