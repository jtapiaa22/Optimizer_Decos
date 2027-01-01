// Copyright (c) 2027 TADevStudio. Todos los derechos reservados.
package com.tadevstudio.optimizerdecos.inicio

import com.tadevstudio.optimizerdecos.adb.AdbConnector
import com.tadevstudio.optimizerdecos.adb.AdbSession
import com.tadevstudio.optimizerdecos.adb.ConexionError
import com.tadevstudio.optimizerdecos.core.descubrimiento.DecoEncontrado
import com.tadevstudio.optimizerdecos.core.descubrimiento.Descubridor
import com.tadevstudio.optimizerdecos.core.descubrimiento.RespuestaAdb
import com.tadevstudio.optimizerdecos.core.descubrimiento.Subred
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class InicioTest {
    private val tb009ka = DecoEncontrado("192.168.0.10", 3222, RespuestaAdb.CNXN, "TB009KA", verificado = true)

    private class DescubridorFijo(
        val decos: List<DecoEncontrado>,
    ) : Descubridor {
        override fun buscar(
            subred: Subred,
            puertos: List<Int>,
        ): Flow<DecoEncontrado> = flowOf(*decos.toTypedArray())
    }

    private class ConnectorQueAnota : AdbConnector {
        val llamadas = mutableListOf<Pair<String, Int>>()

        override suspend fun connect(
            host: String,
            port: Int,
            timeoutMs: Long,
        ): Result<AdbSession> {
            llamadas += host to port
            return Result.failure(ConexionError.PuertoCerrado)
        }
    }

    @Test
    fun `HU-20 CA1 CA2 CA3 como se ve cada deco encontrado`() {
        assertEquals("TB009KA · 192.168.0.10:3222 · listo", etiqueta(tb009ka))
        assertEquals(
            "192.168.0.30:5555 · pide autorización (aceptá en la tele al conectar)",
            etiqueta(DecoEncontrado("192.168.0.30", 5555, RespuestaAdb.AUTH, null, verificado = true)),
        )
        assertEquals("192.168.0.31:5555 · sin verificar", etiqueta(DecoEncontrado("192.168.0.31", 5555, null, null, verificado = false)))
    }

    @Test
    fun `HU-20 la busqueda junta los decos y avisa si no hay red o no encontro nada`() =
        runBlocking {
            val red = Subred("192.168.0.0/24", listOf("192.168.0.10"))
            val conDecos = Inicio(DescubridorFijo(listOf(tb009ka)), ConnectorQueAnota(), this)
            conDecos.buscar(red)!!.join()
            assertEquals(listOf(tb009ka), conDecos.estadoBusqueda.value.decos)
            assertEquals(false, conDecos.estadoBusqueda.value.buscando)

            val vacio = Inicio(DescubridorFijo(emptyList()), ConnectorQueAnota(), this)
            vacio.buscar(red)!!.join()
            assertEquals(Inicio.NINGUNO, vacio.estadoBusqueda.value.aviso)
            vacio.buscar(null)
            assertEquals(Inicio.SIN_WIFI, vacio.estadoBusqueda.value.aviso)
        }

    @Test
    fun `HU-20 CA6 sin Wi-Fi no se busca`() =
        runBlocking {
            var busco = false
            val espia =
                object : Descubridor {
                    override fun buscar(
                        subred: Subred,
                        puertos: List<Int>,
                    ): Flow<DecoEncontrado> {
                        busco = true
                        return flowOf()
                    }
                }
            val i = Inicio(espia, ConnectorQueAnota(), this)
            assertNull(i.buscar(null))
            assertEquals(Inicio.SIN_WIFI, i.estadoBusqueda.value.aviso)
            assertFalse(busco)
        }

    @Test
    fun `HU-20 CA6 al perder el Wi-Fi con la busqueda a mitad se corta y no vuelve nada`() =
        runBlocking {
            val tarde = DecoEncontrado("192.168.0.20", 5555, RespuestaAdb.CNXN, "Otro", verificado = true)
            val lento =
                object : Descubridor {
                    override fun buscar(
                        subred: Subred,
                        puertos: List<Int>,
                    ): Flow<DecoEncontrado> =
                        flow {
                            emit(tb009ka)
                            delay(200)
                            emit(tarde)
                        }
                }
            val i = Inicio(lento, ConnectorQueAnota(), this)
            val busqueda = i.buscar(Subred("192.168.0.0/24", listOf("192.168.0.10", "192.168.0.20")))!!
            while (i.estadoBusqueda.value.decos
                    .isEmpty()
            ) {
                delay(5)
            }
            i.cambioDeRed()
            assertTrue(busqueda.isCancelled)
            delay(400)
            assertEquals(EstadoBusqueda(), i.estadoBusqueda.value, "ni el deco de antes ni el que llegaba tarde")
            assertTrue(i.buscar(Subred("192.168.1.0/24", listOf("192.168.1.5"))) != null, "se puede buscar en la red nueva")
        }

    @Test
    fun `HU-20 un resultado repetido del mismo IP y puerto reemplaza al anterior`() =
        runBlocking {
            val sinVerificar = DecoEncontrado("192.168.0.10", 5555, null, null, verificado = false)
            val verificado = DecoEncontrado("192.168.0.10", 5555, RespuestaAdb.CNXN, "TB009KA", verificado = true)
            val i = Inicio(DescubridorFijo(listOf(sinVerificar, verificado)), ConnectorQueAnota(), this)
            i.buscar(Subred("192.168.0.0/24", listOf("192.168.0.10")))!!.join()
            assertEquals(listOf(verificado), i.estadoBusqueda.value.decos)
        }

    @Test
    fun `HU-20 un deco con ADB por TLS se muestra pero no se toca`() =
        runBlocking {
            val connector = ConnectorQueAnota()
            val tls = DecoEncontrado("192.168.0.40", 37_000, RespuestaAdb.STLS, null, verificado = true)
            assertNull(Inicio(DescubridorFijo(listOf(tls)), connector, this).tocar(tls))
            assertTrue(connector.llamadas.isEmpty())
            assertFalse(sePuedeTocar(tls))
        }

    @Test
    fun `HU-20 CA4 tocar un deco encontrado conecta con su IP y puerto`() =
        runBlocking {
            val connector = ConnectorQueAnota()
            val inicio = Inicio(DescubridorFijo(listOf(tb009ka)), connector, this)
            inicio.tocar(tb009ka)!!.join()
            assertEquals(listOf("192.168.0.10" to 3222), connector.llamadas)
            assertTrue(
                inicio.estadoConexion.value.texto
                    .startsWith("Puerto cerrado"),
            )
        }
}
