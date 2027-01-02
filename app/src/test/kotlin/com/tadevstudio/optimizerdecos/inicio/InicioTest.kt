// Copyright (c) 2027 TADevStudio. Todos los derechos reservados.
package com.tadevstudio.optimizerdecos.inicio

import com.tadevstudio.optimizerdecos.adb.ConexionError
import com.tadevstudio.optimizerdecos.core.descubrimiento.DecoEncontrado
import com.tadevstudio.optimizerdecos.core.descubrimiento.Descubridor
import com.tadevstudio.optimizerdecos.core.descubrimiento.RespuestaAdb
import com.tadevstudio.optimizerdecos.core.descubrimiento.Subred
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class InicioTest {
    private val tb009ka = DecoEncontrado("192.168.0.10", 3222, RespuestaAdb.CNXN, "TB009KA", verificado = true)
    private val conAutorizacion = DecoEncontrado("192.168.0.30", 5555, RespuestaAdb.AUTH, null, verificado = true)

    private fun CoroutineScope.inicio(
        connector: ConnectorGuionado,
        decos: List<DecoEncontrado> = listOf(tb009ka),
        almacen: AlmacenEnMemoria = AlmacenEnMemoria(),
        esperaAutorizacionMs: Long = 30_000,
        descubridor: Descubridor = DescubridorFijo(decos),
        respaldos: RespaldosEnMemoria = RespaldosEnMemoria(),
    ) = Inicio(
        descubridor,
        connector,
        this,
        Recientes(almacen),
        respaldos,
        esperaAutorizacionMs,
        pausaEntreIntentosMs = 10,
        io = coroutineContext,
    )

    @Test
    fun `HU-20 CA1 CA2 CA3 como se ve cada deco encontrado`() {
        assertEquals("TB009KA · 192.168.0.10:3222 · listo", etiqueta(tb009ka))
        assertEquals("192.168.0.30:5555 · pide autorización (aceptá en la tele al conectar)", etiqueta(conAutorizacion))
        assertEquals("192.168.0.31:5555 · sin verificar", etiqueta(DecoEncontrado("192.168.0.31", 5555, null, null, verificado = false)))
    }

    @Test
    fun `HU-20 la busqueda junta los decos y avisa si no hay red o no encontro nada`() =
        runBlocking {
            val red = Subred("192.168.0.0/24", listOf("192.168.0.10"))
            val conDecos = inicio(ConnectorGuionado())
            conDecos.buscar(red)!!.join()
            assertEquals(listOf(tb009ka), conDecos.estadoBusqueda.value.decos)
            assertEquals(false, conDecos.estadoBusqueda.value.buscando)

            val vacio = inicio(ConnectorGuionado(), decos = emptyList())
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
            val i = inicio(ConnectorGuionado(), descubridor = espia)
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
            val i = inicio(ConnectorGuionado(), descubridor = lento)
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
    fun `HU-20 CA6 al perder el Wi-Fi con un deco conectado se cierra la sesion`() =
        runBlocking {
            val connector = ConnectorGuionado()
            val i = inicio(connector)
            i.tocar(tb009ka)!!.join()
            i.cambioDeRed()
            assertTrue(connector.sesiones.single().cerrada)
            assertNull(i.estadoConexion.value.conectado)
        }

    @Test
    fun `HU-20 un resultado repetido del mismo IP y puerto reemplaza al anterior`() =
        runBlocking {
            val sinVerificar = DecoEncontrado("192.168.0.10", 5555, null, null, verificado = false)
            val verificado = DecoEncontrado("192.168.0.10", 5555, RespuestaAdb.CNXN, "TB009KA", verificado = true)
            val i = inicio(ConnectorGuionado(), decos = listOf(sinVerificar, verificado))
            i.buscar(Subred("192.168.0.0/24", listOf("192.168.0.10")))!!.join()
            assertEquals(listOf(verificado), i.estadoBusqueda.value.decos)
        }

    @Test
    fun `HU-20 un deco con ADB por TLS se muestra pero no se toca`() =
        runBlocking {
            val connector = ConnectorGuionado()
            val tls = DecoEncontrado("192.168.0.40", 37_000, RespuestaAdb.STLS, null, verificado = true)
            assertNull(inicio(connector, decos = listOf(tls)).tocar(tls))
            assertTrue(connector.llamadas.isEmpty())
            assertFalse(sePuedeTocar(tls))
        }

    @Test
    fun `HU-20 CA4 tocar un deco encontrado conecta con su IP y puerto`() =
        runBlocking {
            val connector = ConnectorGuionado()
            inicio(connector).tocar(tb009ka)!!.join()
            assertEquals(listOf("192.168.0.10" to 3222), connector.llamadas)
        }

    @Test
    fun `HU-01 CA1 al conectar muestra Conectado con el modelo y deja la sesion abierta`() =
        runBlocking {
            val connector = ConnectorGuionado()
            val i = inicio(connector)
            i.conectar("192.168.0.10", 3222)!!.join()
            val e = i.estadoConexion.value
            assertEquals(DecoConectado("192.168.0.10", 3222, "TB009KA", "Hivendor"), e.conectado)
            assertEquals("Conectado · TB009KA (Hivendor) · 192.168.0.10:3222", e.texto)
            assertEquals(false, connector.sesiones.single().cerrada)

            i.desconectar()
            assertTrue(connector.sesiones.single().cerrada)
            assertNull(i.estadoConexion.value.conectado)
        }

    @Test
    fun `HU-02 al conectar se lee la ficha real del deco`() =
        runBlocking {
            val i = inicio(ConnectorGuionado())
            i.tocar(tb009ka)!!.join()
            val ficha = i.estadoConexion.value.ficha!!
            assertEquals(28, ficha.sdkReal)
            assertTrue(ficha.versionDeclaradaFalsa)
        }

    @Test
    fun `HU-02 si el deco no devuelve getprop se avisa que no hay ficha`() =
        runBlocking {
            val i = inicio(ConnectorGuionado().apply { sinGetprop = true })
            i.tocar(tb009ka)!!.join()
            assertEquals(null, i.estadoConexion.value.ficha)
            assertEquals(Inicio.SIN_FICHA, i.estadoConexion.value.avisoFicha)
            assertTrue(i.estadoConexion.value.conectado != null, "sigue conectado: solo falta la ficha")
        }

    @Test
    fun `HU-02 si se desconecta mientras se lee la ficha, la ficha se descarta`() =
        runBlocking {
            val connector = ConnectorGuionado().apply { getpropLento = CompletableDeferred() }
            val i = inicio(connector)
            val conexion = i.tocar(tb009ka)!!
            while (i.estadoConexion.value.conectado == null) delay(5)
            i.desconectar()
            connector.getpropLento!!.complete(Unit)
            conexion.join()
            assertEquals(null, i.estadoConexion.value.ficha)
            assertEquals("Desconectado.", i.estadoConexion.value.texto)
        }

    @Test
    fun `HU-03 CA1 al conectar a un deco sin respaldo se respalda antes de cualquier accion`() =
        runBlocking {
            val respaldos = RespaldosEnMemoria()
            val i = inicio(ConnectorGuionado(), respaldos = respaldos)
            i.tocar(tb009ka)!!.join()
            val e = i.estadoConexion.value
            assertEquals(listOf(e.respaldo), respaldos.guardados, "guardado en el celular antes de mostrarlo")
            assertFalse(e.respaldoReutilizado)
            assertEquals(7, e.respaldo!!.archivos.size)
        }

    @Test
    fun `HU-03 CA3 al volver a conectar al mismo deco se reutiliza el respaldo`() =
        runBlocking {
            val respaldos = RespaldosEnMemoria()
            val connector = ConnectorGuionado()
            val i = inicio(connector, respaldos = respaldos)
            i.tocar(tb009ka)!!.join()
            val primero = i.estadoConexion.value.respaldo
            i.desconectar()
            i.tocar(tb009ka)!!.join()
            assertEquals(primero, i.estadoConexion.value.respaldo)
            assertTrue(i.estadoConexion.value.respaldoReutilizado)
            assertEquals(1, respaldos.guardados.size)
            assertTrue("pm list packages -f" !in connector.sesiones.last().ejecutados, "no vuelve a respaldar")
        }

    @Test
    fun `HU-03 CA3 otro deco del mismo modelo no usa el respaldo del primero`() =
        runBlocking {
            val respaldos = RespaldosEnMemoria()
            val connector = ConnectorGuionado()
            val i = inicio(connector, respaldos = respaldos)
            i.tocar(tb009ka)!!.join()
            i.desconectar()
            connector.serie = "SERIE-OTRA"
            i.tocar(tb009ka)!!.join()
            assertFalse(i.estadoConexion.value.respaldoReutilizado)
            assertEquals(2, respaldos.guardados.size)
        }

    @Test
    fun `HU-03 si no se puede respaldar se avisa y no queda respaldo`() =
        runBlocking {
            val respaldos = RespaldosEnMemoria()
            val i = inicio(ConnectorGuionado().apply { sinRespaldo = true }, respaldos = respaldos)
            i.tocar(tb009ka)!!.join()
            assertNull(i.estadoConexion.value.respaldo)
            assertEquals(Inicio.SIN_RESPALDO, i.estadoConexion.value.avisoRespaldo)
            assertTrue(respaldos.guardados.isEmpty())
        }

    @Test
    fun `HU-03 sin ficha no se respalda`() =
        runBlocking {
            val respaldos = RespaldosEnMemoria()
            val i = inicio(ConnectorGuionado().apply { sinGetprop = true }, respaldos = respaldos)
            i.tocar(tb009ka)!!.join()
            assertNull(i.estadoConexion.value.respaldo)
            assertNull(i.estadoConexion.value.avisoRespaldo, "el aviso es el de la ficha")
            assertTrue(respaldos.guardados.isEmpty())
        }

    @Test
    fun `HU-01 CA2 puerto cerrado muestra como seguir`() =
        runBlocking {
            val i = inicio(ConnectorGuionado(ConexionError.PuertoCerrado), decos = emptyList())
            i.conectar("192.168.0.10", 5555)!!.join()
            assertEquals("Puerto cerrado: activá la depuración ADB o probá otro puerto (5555 / 3222)", i.estadoConexion.value.texto)
            assertNull(i.estadoConexion.value.conectado)
        }

    @Test
    fun `HU-01 CA3 si pide autorizacion avisa y reintenta solo hasta que se acepta`() =
        runBlocking {
            val connector = ConnectorGuionado(ConexionError.NoAutorizado, ConexionError.NoAutorizado, null)
            val i = inicio(connector, decos = listOf(conAutorizacion))
            val vistos = mutableListOf<String>()
            val mirar = launch { i.estadoConexion.collect { vistos += it.texto } }
            i.conectar("192.168.0.30", 5555)!!.join()
            mirar.cancel()
            assertTrue(vistos.any { it.contains("Aceptá la autorización en la tele") }, vistos.toString())
            assertEquals(3, connector.llamadas.size)
            assertEquals(
                "192.168.0.30",
                i.estadoConexion.value.conectado
                    ?.host,
            )
        }

    @Test
    fun `HU-01 CA3 si nunca se acepta se rinde al pasar el tiempo`() =
        runBlocking {
            val connector = ConnectorGuionado(ConexionError.NoAutorizado)
            val i = inicio(connector, decos = listOf(conAutorizacion), esperaAutorizacionMs = 200)
            val inicioMs = System.currentTimeMillis()
            i.conectar("192.168.0.30", 5555)!!.join()
            assertTrue(System.currentTimeMillis() - inicioMs in 200..2_000)
            assertTrue(connector.llamadas.size > 1)
            assertEquals("No se aceptó la autorización en la tele. Volvé a conectar y aceptala.", i.estadoConexion.value.texto)
        }

    @Test
    fun `HU-01 CA4 al conectar queda en recientes y tocarlo reconecta`() =
        runBlocking {
            val almacen = AlmacenEnMemoria()
            val connector = ConnectorGuionado()
            inicio(connector, almacen = almacen).conectar("192.168.0.10", 3222)!!.join()

            // La app se vuelve a abrir: los recientes salen de lo guardado.
            val deNuevo = inicio(connector, almacen = almacen)
            val r =
                deNuevo.recientes.estado.value
                    .single()
            assertEquals(Reciente("192.168.0.10", 3222, "TB009KA"), r)
            deNuevo.tocar(r)!!.join()
            assertEquals(2, connector.llamadas.size)
            assertEquals(
                "TB009KA",
                deNuevo.estadoConexion.value.conectado
                    ?.modelo,
            )
        }
}
