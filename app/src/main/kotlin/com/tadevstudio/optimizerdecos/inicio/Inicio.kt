// Copyright (c) 2027 TADevStudio. Todos los derechos reservados.
package com.tadevstudio.optimizerdecos.inicio

import com.tadevstudio.optimizerdecos.adb.AdbConnector
import com.tadevstudio.optimizerdecos.adb.AdbSession
import com.tadevstudio.optimizerdecos.adb.ConexionError
import com.tadevstudio.optimizerdecos.core.descubrimiento.DecoEncontrado
import com.tadevstudio.optimizerdecos.core.descubrimiento.Descubridor
import com.tadevstudio.optimizerdecos.core.descubrimiento.RespuestaAdb
import com.tadevstudio.optimizerdecos.core.descubrimiento.Subred
import com.tadevstudio.optimizerdecos.core.diagnostico.Diagnostico
import com.tadevstudio.optimizerdecos.core.diagnostico.FichaDeco
import com.tadevstudio.optimizerdecos.core.respaldo.Respaldo
import com.tadevstudio.optimizerdecos.core.respaldo.RespaldoStore
import com.tadevstudio.optimizerdecos.core.respaldo.Respaldos
import com.tadevstudio.optimizerdecos.core.shell.ShellException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.coroutines.CoroutineContext

data class EstadoBusqueda(
    val buscando: Boolean = false,
    val red: String? = null,
    val decos: List<DecoEncontrado> = emptyList(),
    val aviso: String? = null,
)

/** El deco con la sesión abierta. */
data class DecoConectado(
    val host: String,
    val puerto: Int,
    val modelo: String,
    val fabricante: String,
)

data class EstadoConexion(
    val ocupado: Boolean = false,
    val texto: String = "",
    val conectado: DecoConectado? = null,
    /** HU-02: se lee después de conectar; null mientras tanto o si no se pudo leer ([avisoFicha]). */
    val ficha: FichaDeco? = null,
    val avisoFicha: String? = null,
    /** HU-03: se asegura después de la ficha; null mientras tanto o si no se pudo ([avisoRespaldo]). */
    val respaldo: Respaldo? = null,
    val respaldoReutilizado: Boolean = false,
    val avisoRespaldo: String? = null,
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
    val recientes: Recientes,
    private val respaldos: RespaldoStore,
    /** HU-01 CA3: cuánto se espera a que el técnico acepte la autorización en la tele. */
    private val esperaAutorizacionMs: Long = 30_000,
    private val pausaEntreIntentosMs: Long = 1_000,
    /** Dónde se escriben los archivos del respaldo (no en el hilo de la UI). */
    private val io: CoroutineContext = Dispatchers.IO,
) {
    private val busqueda = MutableStateFlow(EstadoBusqueda())
    val estadoBusqueda: StateFlow<EstadoBusqueda> = busqueda.asStateFlow()
    private val conexion = MutableStateFlow(EstadoConexion())
    val estadoConexion: StateFlow<EstadoConexion> = conexion.asStateFlow()
    private var trabajoBusqueda: Job? = null
    private var sesion: AdbSession? = null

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
        if (sesion != null) {
            cerrarSesion()
            conexion.value = EstadoConexion(texto = "Se perdió el Wi‑Fi: el deco quedó desconectado.")
        }
    }

    /** HU-20 CA4: tocar un deco encontrado conecta con su IP y puerto. Con ADB por TLS no: todavía no se puede. */
    fun tocar(deco: DecoEncontrado): Job? = if (sePuedeTocar(deco)) conectar(deco.ip, deco.puerto) else null

    /** HU-01 CA4: tocar un reciente reconecta. */
    fun tocar(reciente: Reciente): Job? = conectar(reciente.ip, reciente.puerto)

    fun conectar(
        host: String,
        puerto: Int,
    ): Job? {
        if (conexion.value.ocupado) return null
        cerrarSesion()
        conexion.value = EstadoConexion(ocupado = true, texto = "Conectando a $host:$puerto…")
        return scope.launch {
            // El saludo de HU-20 dice si el deco va a pedir autorización (ro.adb.secure=1) antes de que dadb quede esperando.
            val saludo = descubridor.buscar(Subred("$host/32", listOf(host)), listOf(puerto)).firstOrNull()
            var limite = if (saludo?.respuesta == RespuestaAdb.AUTH) avisarAutorizacion(host, puerto) else null
            var resultado: Result<AdbSession>
            while (true) {
                resultado = connector.connect(host, puerto)
                if (resultado.exceptionOrNull() != ConexionError.NoAutorizado) break
                val hasta = limite ?: avisarAutorizacion(host, puerto).also { limite = it }
                if (System.currentTimeMillis() >= hasta) break
                delay(pausaEntreIntentosMs)
            }
            conexion.value =
                resultado.fold(
                    onSuccess = { abrir(it, host, puerto) },
                    onFailure = { EstadoConexion(texto = mensajeDeError(it, host, puerto)) },
                )
            leerFicha()
            asegurarRespaldo()
        }
    }

    private fun avisarAutorizacion(
        host: String,
        puerto: Int,
    ): Long {
        conexion.value = EstadoConexion(ocupado = true, texto = "$host:$puerto · $AUTORIZAR")
        return System.currentTimeMillis() + esperaAutorizacionMs
    }

    private suspend fun abrir(
        s: AdbSession,
        host: String,
        puerto: Int,
    ): EstadoConexion =
        try {
            val id = Diagnostico.leerIdentidad(s)
            sesion = s
            recientes.agregar(Reciente(host, puerto, id.modelo))
            val deco = DecoConectado(host, puerto, id.modelo, id.fabricante)
            EstadoConexion(texto = textoConectado(deco), conectado = deco)
        } catch (e: ShellException) {
            s.close()
            EstadoConexion(texto = "Se cortó la conexión con $host:$puerto apenas conectó. Volvé a intentar.")
        }

    /** HU-02: la ficha real, con la sesión recién abierta. Si en el medio se desconectó o cambió el deco, se descarta. */
    private suspend fun leerFicha() {
        val s = sesion ?: return
        val leida =
            try {
                Diagnostico.leerFicha(s)
            } catch (e: ShellException) {
                null
            }
        if (sesion !== s) return
        conexion.update { if (leida != null) it.copy(ficha = leida) else it.copy(avisoFicha = SIN_FICHA) }
    }

    /**
     * HU-03 CA1 y CA3 (D-22): apenas hay ficha se asegura el respaldo, antes de cualquier acción. Si falla, no hay respaldo, y
     * sin respaldo no se va a poder confirmar ninguna acción (RF-04).
     */
    private suspend fun asegurarRespaldo() {
        val s = sesion ?: return
        val ficha = conexion.value.ficha ?: return
        val asegurado =
            try {
                withContext(io) { Respaldos.asegurar(s, ficha, respaldos) }
            } catch (e: ShellException) {
                null
            } catch (e: java.io.IOException) {
                null
            }
        if (sesion !== s) return
        conexion.update {
            if (asegurado != null) {
                it.copy(respaldo = asegurado.respaldo, respaldoReutilizado = asegurado.reutilizado)
            } else {
                it.copy(avisoRespaldo = SIN_RESPALDO)
            }
        }
    }

    /** HU-04: la sesión del deco conectado, para escanear. null si no hay deco conectado. */
    fun sesionAbierta(): com.tadevstudio.optimizerdecos.core.shell.DeviceShell? = sesion

    fun desconectar() {
        cerrarSesion()
        conexion.value = EstadoConexion(texto = "Desconectado.")
    }

    /** Lo llama el ViewModel al cerrarse la app. */
    fun cerrar() = cerrarSesion()

    private fun cerrarSesion() {
        sesion?.close()
        sesion = null
    }

    companion object {
        const val SIN_FICHA = "No se pudo leer la ficha del deco (el deco no respondió a getprop o se cortó la conexión)."
        const val SIN_RESPALDO =
            "No se pudo respaldar el deco: sin respaldo no se va a poder aplicar ninguna acción. Desconectá y volvé a conectar."
        const val SIN_WIFI = "Conectate a un Wi‑Fi para buscar decos: sin Wi‑Fi no hay red local donde buscar."
        const val NINGUNO = "No se encontraron decos. Revisá que tengan la depuración ADB activada o ingresá IP y puerto a mano."
        const val AUTORIZAR =
            "Aceptá la autorización en la tele (\"¿Permitir depuración?\", marcá \"Permitir siempre\"). Esperando hasta 30 s…"
        const val PUERTO_CERRADO = "Puerto cerrado: activá la depuración ADB o probá otro puerto (5555 / 3222)"

        fun textoConectado(d: DecoConectado): String =
            "Conectado · ${d.modelo}${if (d.fabricante.isNotEmpty()) " (${d.fabricante})" else ""} · ${d.host}:${d.puerto}"

        fun mensajeDeError(
            e: Throwable,
            host: String,
            puerto: Int,
        ): String =
            when (e) {
                ConexionError.PuertoCerrado -> PUERTO_CERRADO
                ConexionError.Timeout ->
                    "Sin respuesta en $host:$puerto: revisá la IP, que la depuración ADB esté activa o probá otro puerto (5555 / 3222)"
                ConexionError.NoAutorizado -> "No se aceptó la autorización en la tele. Volvé a conectar y aceptala."
                else -> "No se pudo conectar a $host:$puerto: ${e.message}"
            }
    }
}
