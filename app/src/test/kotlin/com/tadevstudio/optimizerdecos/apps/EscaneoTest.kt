// Copyright (c) 2027 TADevStudio. Todos los derechos reservados.
package com.tadevstudio.optimizerdecos.apps

import com.tadevstudio.optimizerdecos.core.catalogo.AccionSugerida
import com.tadevstudio.optimizerdecos.core.catalogo.Catalogo
import com.tadevstudio.optimizerdecos.core.catalogo.Categoria
import com.tadevstudio.optimizerdecos.core.catalogo.EntradaCatalogo
import com.tadevstudio.optimizerdecos.core.catalogo.PaqueteInstalado
import com.tadevstudio.optimizerdecos.core.shell.DeviceShell
import com.tadevstudio.optimizerdecos.core.shell.ShellResult
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class EscaneoTest {
    private val catalogo =
        Catalogo(
            2,
            listOf(
                EntradaCatalogo("com.core.rss", Categoria.MALICIOSO, AccionSugerida.DESINSTALAR_USUARIO0, "Proxy TCP", "f"),
                EntradaCatalogo("com.android.systemui", Categoria.CRITICO, AccionSugerida.NINGUNA, "Interfaz", "f"),
                EntradaCatalogo("com.google.android.feedback", Categoria.BLOAT, AccionSugerida.DESACTIVAR, "Comentarios", "f"),
            ),
        )

    /** Un deco con 5 apps: una de cada caso de HU-04. */
    private class Deco(
        val pausa: CompletableDeferred<Unit>? = null,
        val sinLista: Boolean = false,
    ) : DeviceShell {
        override suspend fun exec(
            cmd: String,
            timeoutMs: Long,
        ): ShellResult {
            if (cmd == "pm list packages -f") {
                pausa?.await()
                if (sinLista) return ShellResult(1, "", "no")
                return ShellResult(
                    0,
                    """
                    package:/system/priv-app/SystemUI/SystemUI.apk=com.android.systemui
                    package:/data/app/com.core.rss-1/base.apk=com.core.rss
                    package:/system/app/Feedback/Feedback.apk=com.google.android.feedback
                    package:/system/app/Raro/Raro.apk=com.fabricante.raro
                    package:/data/app/com.usuario.raro-1/base.apk=com.usuario.raro
                    """.trimIndent(),
                    "",
                )
            }
            if (cmd == "pm list packages -s") {
                return ShellResult(
                    0,
                    "package:com.android.systemui\npackage:com.google.android.feedback\npackage:com.fabricante.raro\n",
                    "",
                )
            }
            return ShellResult(1, "", "no")
        }
    }

    private fun CoroutineScope.escaneo() = Escaneo(this, catalogo = { catalogo })

    @Test
    fun `HU-04 CA1 el malicioso va primero y el critico al final`() =
        runBlocking {
            val e = escaneo()
            e.escanear(Deco())!!.join()
            val apps = e.estadoEscaneo.value.apps
            assertEquals("com.core.rss", apps.first().paquete.paquete)
            assertEquals(Categoria.MALICIOSO, apps.first().categoria)
            assertEquals("Proxy TCP", apps.first().motivo)
            assertEquals(Categoria.CRITICO, apps.last().categoria)
            assertEquals(5, apps.size)
        }

    @Test
    fun `HU-04 CA2 CA5 CA6 que se puede marcar y que no`() =
        runBlocking {
            val e = escaneo()
            e.escanear(Deco())!!.join()
            for (p in listOf("com.android.systemui", "com.fabricante.raro", "com.usuario.raro", "com.core.rss")) e.alternar(p)
            assertEquals(setOf("com.usuario.raro", "com.core.rss"), e.estadoEscaneo.value.marcados)

            e.modoAvanzado(true)
            e.alternar("com.fabricante.raro")
            e.alternar("com.android.systemui")
            assertEquals(setOf("com.usuario.raro", "com.core.rss", "com.fabricante.raro"), e.estadoEscaneo.value.marcados)

            e.modoAvanzado(false)
            assertEquals(setOf("com.usuario.raro", "com.core.rss"), e.estadoEscaneo.value.marcados, "al apagarlo se desmarca")
        }

    @Test
    fun `HU-04 RF-20 el modo avanzado viene apagado y se apaga al desconectar`() =
        runBlocking {
            val e = escaneo()
            assertFalse(e.estadoEscaneo.value.modoAvanzado)
            e.escanear(Deco())!!.join()
            e.modoAvanzado(true)
            e.limpiar()
            assertFalse(e.estadoEscaneo.value.modoAvanzado)
            assertTrue(
                e.estadoEscaneo.value.apps
                    .isEmpty(),
            )
        }

    @Test
    fun `HU-04 si se desconecta mientras escanea no aparece la lista del deco anterior`() =
        runBlocking {
            val pausa = CompletableDeferred<Unit>()
            val e = escaneo()
            val j = e.escanear(Deco(pausa))!!
            e.limpiar()
            pausa.complete(Unit)
            j.join()
            assertTrue(
                e.estadoEscaneo.value.apps
                    .isEmpty(),
            )
            assertFalse(e.estadoEscaneo.value.escaneando)
        }

    @Test
    fun `HU-04 si el deco no da la lista se avisa`() =
        runBlocking {
            val e = escaneo()
            e.escanear(Deco(sinLista = true))!!.join()
            assertEquals(Escaneo.SIN_LISTA, e.estadoEscaneo.value.aviso)
            assertFalse(e.estadoEscaneo.value.escaneando)
        }

    @Test
    fun `HU-04 CA4 se muestra cuanto tardo`() =
        runBlocking {
            var t = 0L
            val e = Escaneo(this, catalogo = { catalogo }, reloj = { t.also { t += 4_200 } })
            e.escanear(Deco())!!.join()
            assertEquals(4_200, e.estadoEscaneo.value.duracionMs)
            assertEquals("5 apps en 4,2 s", resumenEscaneo(5, 4_200))
        }

    @Test
    fun `HU-04 CA3 los datos de cada app`() {
        val p = PaqueteInstalado("com.x", 1, "/data/app/x", false, true, "3.2", "com.android.vending", null, null, false, emptySet(), false)
        assertEquals("usuario · versión 3.2 · instalado por com.android.vending", lineaDatos(p))
        assertEquals(
            "sistema · versión ? · desactivada",
            lineaDatos(p.copy(esSistema = true, versionName = null, instaladoPor = null, habilitado = false)),
        )
        assertEquals(
            "sistema (actualizada) · versión 3.2 · instalado por com.android.vending",
            lineaDatos(p.copy(esSistema = true, actualizadoEnData = true)),
        )
    }
}
