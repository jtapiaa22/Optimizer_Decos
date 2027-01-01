// Copyright (c) 2027 TADevStudio. Todos los derechos reservados.
package com.tadevstudio.optimizerdecos.inicio

import com.tadevstudio.optimizerdecos.adb.AdbConnector
import com.tadevstudio.optimizerdecos.adb.ConexionError
import com.tadevstudio.optimizerdecos.core.descubrimiento.DecoEncontrado
import com.tadevstudio.optimizerdecos.core.descubrimiento.Descubridor
import com.tadevstudio.optimizerdecos.core.descubrimiento.RespuestaAdb
import com.tadevstudio.optimizerdecos.core.descubrimiento.Subred
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class EstadoBusqueda(
    val buscando: Boolean = false,
    val red: String? = null,
    val decos: List<DecoEncontrado> = emptyList(),
    val aviso: String? = null,
)

data class EstadoConexion(
    val ocupado: Boolean = false,
    val texto: String = "",
)

/** ADB con TLS (depuración inalámbrica de Android 11+) necesita emparejar, y eso es Could: se muestra pero no se toca. */
fun sePuedeTocar(d: DecoEncontrado): Boolean = d.respuesta != RespuestaAdb.STLS

/** Cómo se ve cada deco encontrado en la lista (HU-20 CA1-CA3). */
fun etiqueta(d: DecoEncontrado): String {
    val direccion = "${d.ip}:${d.puerto}"
    return when {
        !d.verificado -> "$direccion · sin verificar"
        d.respuesta == RespuestaAdb.AUTH -> "$direccion · pide autorización (aceptá en la tele al conectar)"
        d.respuesta == RespuestaAdb.STLS -> "$direccion · usa ADB con TLS (depuración inalámbrica): todavía no compatible"
        else -> "${d.nombre ?: "Deco"} · $direccion · listo"
    }
}

/**
 * Estado de la pantalla de inicio, sin Android: buscar decos (HU-20) y conectar (spike de T-02; HU-01 lo completa).
 * El ViewModel le pasa su scope; los tests, el de runBlocking.
 */
class Inicio(
    private val descubridor: Descubridor,
    private val connector: AdbConnector,
    private val scope: CoroutineScope,
) {
    private val busqueda = MutableStateFlow(EstadoBusqueda())
    val estadoBusqueda: StateFlow<EstadoBusqueda> = busqueda.asStateFlow()
    private val conexion = MutableStateFlow(EstadoConexion())
    val estadoConexion: StateFlow<EstadoConexion> = conexion.asStateFlow()
    private var trabajoBusqueda: Job? = null

    fun buscar(subred: Subred?): Job? {
        if (busqueda.value.buscando) return null
        if (subred == null) {
            busqueda.value = EstadoBusqueda(aviso = SIN_WIFI)
            return null
        }
        busqueda.value = EstadoBusqueda(buscando = true, red = subred.cidr)
        return scope
            .launch {
                try {
                    descubridor.buscar(subred).collect { d ->
                        // Un IP:puerto que vuelve a llegar (p. ej. verificado en el repaso) reemplaza al anterior.
                        busqueda.update { e -> e.copy(decos = e.decos.filterNot { it.ip == d.ip && it.puerto == d.puerto } + d) }
                    }
                    busqueda.update { it.copy(buscando = false, aviso = if (it.decos.isEmpty()) NINGUNO else null) }
                } catch (e: CancellationException) {
                    throw e // la canceló cambioDeRed(), que ya dejó el estado limpio
                } catch (e: Exception) {
                    busqueda.update { it.copy(buscando = false, aviso = "La búsqueda se cortó: ${e.message}") }
                }
            }.also { trabajoBusqueda = it }
    }

    /**
     * HU-20 CA6: se perdió el Wi‑Fi o se pasó a otro. Se corta la búsqueda en curso (lo que falta no debe salir por otra red) y
     * se borran los decos encontrados, que eran de la red anterior.
     */
    fun cambioDeRed() {
        trabajoBusqueda?.cancel()
        trabajoBusqueda = null
        busqueda.value = EstadoBusqueda()
    }

    /** HU-20 CA4: tocar un deco encontrado conecta con su IP y puerto. Con ADB por TLS no: todavía no se puede. */
    fun tocar(deco: DecoEncontrado): Job? = if (sePuedeTocar(deco)) conectar(deco.ip, deco.puerto) else null

    fun conectar(
        host: String,
        puerto: Int,
    ): Job? {
        if (conexion.value.ocupado) return null
        conexion.value = EstadoConexion(ocupado = true, texto = "Conectando a $host:$puerto… (si la tele pide autorización, aceptala)")
        return scope.launch {
            val inicio = System.currentTimeMillis()
            val texto =
                connector.connect(host, puerto).fold(
                    onSuccess = { s ->
                        s.use {
                            val props =
                                PROPIEDADES.map { p -> "$p = ${it.exec("getprop $p").stdout.trim()}" }.joinToString("\n")
                            "Conectado a $host:$puerto en ${System.currentTimeMillis() - inicio} ms\n\n$props"
                        }
                    },
                    onFailure = { e ->
                        when (e) {
                            ConexionError.PuertoCerrado -> "Puerto cerrado: activá la depuración ADB o probá otro puerto (5555 / 3222)"
                            ConexionError.Timeout -> "Sin respuesta del deco"
                            ConexionError.NoAutorizado -> "Aceptá la autorización en la tele y volvé a intentar"
                            else -> "Error: ${e.message}"
                        }
                    },
                )
            conexion.value = EstadoConexion(ocupado = false, texto = texto)
        }
    }

    companion object {
        const val SIN_WIFI = "Conectate a un Wi‑Fi para buscar decos: sin Wi‑Fi no hay red local donde buscar."
        const val NINGUNO = "No se encontraron decos. Revisá que tengan la depuración ADB activada o ingresá IP y puerto a mano."
        private val PROPIEDADES =
            listOf(
                "ro.product.model",
                "ro.product.manufacturer",
                "ro.build.version.sdk",
                "ro.build.version.release",
                "ro.build.fingerprint",
                "ro.adb.secure",
            )
    }
}
