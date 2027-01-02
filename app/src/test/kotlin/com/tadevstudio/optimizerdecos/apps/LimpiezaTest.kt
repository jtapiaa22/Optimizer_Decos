// Copyright (c) 2027 TADevStudio. Todos los derechos reservados.
package com.tadevstudio.optimizerdecos.apps

import com.tadevstudio.optimizerdecos.core.acciones.Accion
import com.tadevstudio.optimizerdecos.core.acciones.Ejecutor
import com.tadevstudio.optimizerdecos.core.acciones.EntradaJournal
import com.tadevstudio.optimizerdecos.core.acciones.EstadoAccion
import com.tadevstudio.optimizerdecos.core.acciones.Journal
import com.tadevstudio.optimizerdecos.core.catalogo.AccionSugerida
import com.tadevstudio.optimizerdecos.core.catalogo.AppClasificada
import com.tadevstudio.optimizerdecos.core.catalogo.Catalogo
import com.tadevstudio.optimizerdecos.core.catalogo.Categoria
import com.tadevstudio.optimizerdecos.core.catalogo.EntradaCatalogo
import com.tadevstudio.optimizerdecos.core.catalogo.PaqueteInstalado
import com.tadevstudio.optimizerdecos.core.diagnostico.FichaDeco
import com.tadevstudio.optimizerdecos.core.respaldo.Respaldo
import com.tadevstudio.optimizerdecos.core.respaldo.RespaldoStore
import com.tadevstudio.optimizerdecos.core.shell.DeviceShell
import com.tadevstudio.optimizerdecos.core.shell.ShellException
import com.tadevstudio.optimizerdecos.core.shell.ShellResult
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.runBlocking
import java.time.Instant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class LimpiezaTest {
    private val ficha =
        FichaDeco("TB009KA", "Hivendor", "fp", 28, "12.1", true, 1024, 1024, false, "armeabi-v7a", null, null, false, emptyList())
    private val catalogo =
        Catalogo(
            2,
            listOf(
                EntradaCatalogo("com.core.rss", Categoria.MALICIOSO, AccionSugerida.DESINSTALAR_USUARIO0, "Proxy", "f"),
                EntradaCatalogo("com.android.htmlviewer", Categoria.BLOAT, AccionSugerida.DESACTIVAR, "Visor", "f"),
                EntradaCatalogo("com.android.systemui", Categoria.CRITICO, AccionSugerida.NINGUNA, "UI", "f"),
            ),
        )

    private fun app(
        p: String,
        c: Categoria,
        a: AccionSugerida,
    ) = AppClasificada(PaqueteInstalado(p, null, null, true, true, null, null, null, null, false, emptySet(), false), c, a, null)

    private val tres =
        listOf(
            app("com.core.rss", Categoria.MALICIOSO, AccionSugerida.DESINSTALAR_USUARIO0),
            app("com.android.htmlviewer", Categoria.BLOAT, AccionSugerida.DESACTIVAR),
            app("com.fabricante.raro", Categoria.DESCONOCIDO, AccionSugerida.NINGUNA),
        )

    private class Memoria : Journal {
        val entradas = mutableListOf<EntradaJournal>()

        override fun registrar(e: EntradaJournal) = (entradas.size + 1L).also { entradas += e.copy(id = it) }

        override fun actualizar(
            id: Long,
            estado: EstadoAccion,
            salida: String,
        ) {
            entradas[(id - 1).toInt()] = entradas[(id - 1).toInt()].copy(estado = estado, salida = salida)
        }

        override fun deDeco(fingerprint: String) = entradas.filter { it.fingerprint == fingerprint }
    }

    private class Respaldos(
        val hay: Boolean,
    ) : RespaldoStore {
        override fun guardar(r: Respaldo) = Unit

        override fun ultimo(
            fingerprint: String,
            serie: String,
        ) = if (hay) Respaldo("r", Instant.EPOCH, fingerprint, serie, emptyMap()) else null
    }

    private class Deco(
        val cortarEn: String? = null,
    ) : DeviceShell {
        val ejecutados = mutableListOf<String>()

        override suspend fun exec(
            cmd: String,
            timeoutMs: Long,
        ): ShellResult {
            if (cmd == "getprop ro.serialno") return ShellResult(0, "S\n", "")
            if (cmd == cortarEn) throw ShellException("se cortó")
            ejecutados += cmd
            return ShellResult(0, "Success\n", "")
        }
    }

    private fun CoroutineScope.limpieza(hayRespaldo: Boolean = true) =
        Limpieza(this, ejecutor = {
            Ejecutor(catalogo, Memoria(), Respaldos(hayRespaldo))
        })

    @Test
    fun `HU-05 CA1 con 3 apps el resumen dice accion y como se revierte, y nada se ejecuta hasta confirmar`() =
        runBlocking {
            val l = limpieza()
            val deco = Deco()
            l.preparar(tres)
            val plan = l.estadoLimpieza.value.plan!!
            assertEquals(
                listOf(
                    Accion.DesinstalarUsuario0("com.core.rss"),
                    Accion.Desactivar("com.android.htmlviewer"),
                    Accion.Desactivar("com.fabricante.raro"),
                ),
                plan,
            )
            assertTrue(plan.all { queHace(it).isNotBlank() && comoSeRevierte(it).startsWith("Se revierte") })
            assertTrue(deco.ejecutados.isEmpty())

            l.cancelar()
            assertNull(l.estadoLimpieza.value.plan)
            assertNull(l.confirmar(deco, ficha) {}, "cancelado: no hay nada que confirmar")
            assertTrue(deco.ejecutados.isEmpty())
        }

    @Test
    fun `HU-05 CA4 al confirmar se ejecutan de a una y al terminar se vuelve a escanear`() =
        runBlocking {
            val l = limpieza()
            val deco = Deco()
            var reescaneo = false
            l.preparar(tres)
            l.confirmar(deco, ficha) { reescaneo = true }!!.join()
            val r = l.estadoLimpieza.value
            assertEquals(3, r.resultados.size)
            assertTrue(r.resultados.all { it.estado == EstadoAccion.OK })
            assertEquals(3, deco.ejecutados.size)
            assertFalse(r.ejecutando)
            assertNull(r.plan)
            assertTrue(reescaneo)
        }

    @Test
    fun `HU-05 CA5 un critico que llega al lote se rechaza con Paquete protegido`() =
        runBlocking {
            val l = limpieza()
            val deco = Deco()
            val critico = app("com.android.systemui", Categoria.BLOAT, AccionSugerida.DESACTIVAR) // mal etiquetado a propósito
            l.preparar(listOf(critico))
            l.confirmar(deco, ficha) {}!!.join()
            val e =
                l.estadoLimpieza.value.resultados
                    .single()
            assertEquals(EstadoAccion.RECHAZADA_PROTEGIDO, e.estado)
            assertEquals("✗ com.android.systemui: Paquete protegido, no se tocó", lineaResultado(e))
            assertTrue(deco.ejecutados.isEmpty())
        }

    @Test
    fun `HU-05 sin respaldo no se aplica nada y se avisa`() =
        runBlocking {
            val l = limpieza(hayRespaldo = false)
            val deco = Deco()
            var reescaneo = false
            l.preparar(tres)
            l.confirmar(deco, ficha) { reescaneo = true }!!.join()
            assertEquals(Limpieza.SIN_RESPALDO, l.estadoLimpieza.value.aviso)
            assertTrue(deco.ejecutados.isEmpty())
            assertFalse(reescaneo)
        }

    @Test
    fun `HU-05 RNF-07 si se corta se avisa y se ve hasta donde llego`() =
        runBlocking {
            val l = limpieza()
            l.preparar(tres)
            l.confirmar(Deco(cortarEn = "pm disable-user --user 0 com.android.htmlviewer"), ficha) {}!!.join()
            val r = l.estadoLimpieza.value
            assertEquals(Limpieza.CORTE, r.aviso)
            assertEquals(listOf(EstadoAccion.OK, EstadoAccion.PENDIENTE), r.resultados.map { it.estado })
        }

    @Test
    fun `HU-05 CA2 CA3 CA4 como se informa cada resultado`() {
        fun e(
            a: Accion,
            s: EstadoAccion,
            salida: String = "",
        ) = EntradaJournal(1, "fp", a, a, s, salida, Instant.EPOCH)
        assertEquals("✓ com.x: desactivada", lineaResultado(e(Accion.Desactivar("com.x"), EstadoAccion.OK)))
        assertEquals(
            "! com.sdt.ota: el firmware la protege (whitelist); se suspende en su lugar",
            lineaResultado(e(Accion.Desactivar("com.sdt.ota"), EstadoAccion.REEMPLAZADA_POR_SUSPENDER)),
        )
        assertEquals(
            "✓ com.sdt.ota: suspendida y sin servicios en segundo plano",
            lineaResultado(e(Accion.Suspender("com.sdt.ota"), EstadoAccion.OK)),
        )
        assertEquals(
            "✗ com.x: el deco respondió «Error: Unknown package: com.x»",
            lineaResultado(e(Accion.Desactivar("com.x"), EstadoAccion.FALLO, "\nError: Unknown package: com.x\nmás")),
        )
    }
}
