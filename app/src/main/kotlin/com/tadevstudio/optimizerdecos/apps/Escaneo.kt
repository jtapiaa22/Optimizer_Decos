// Copyright (c) 2027 TADevStudio. Todos los derechos reservados.
package com.tadevstudio.optimizerdecos.apps

import com.tadevstudio.optimizerdecos.core.catalogo.AppClasificada
import com.tadevstudio.optimizerdecos.core.catalogo.Catalogo
import com.tadevstudio.optimizerdecos.core.catalogo.Inventario
import com.tadevstudio.optimizerdecos.core.catalogo.ordenParaMostrar
import com.tadevstudio.optimizerdecos.core.catalogo.seleccionable
import com.tadevstudio.optimizerdecos.core.shell.DeviceShell
import com.tadevstudio.optimizerdecos.core.shell.ShellException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class EstadoEscaneo(
    val escaneando: Boolean = false,
    /** Ya ordenadas para mostrar (HU-04 CA1). */
    val apps: List<AppClasificada> = emptyList(),
    val aviso: String? = null,
    val duracionMs: Long? = null,
    /** RF-20: apagado por defecto; se apaga al desconectar (D-23). */
    val modoAvanzado: Boolean = false,
    /** Paquetes marcados; las acciones sobre ellos llegan con HU-05. */
    val marcados: Set<String> = emptySet(),
)

/** HU-04: escanear las apps del deco conectado y marcar las que se pueden tocar. Sin Android: se prueba en JVM. */
class Escaneo(
    private val scope: CoroutineScope,
    private val catalogo: suspend () -> Catalogo,
    private val reloj: () -> Long = System::currentTimeMillis,
) {
    private val estado = MutableStateFlow(EstadoEscaneo())
    val estadoEscaneo: StateFlow<EstadoEscaneo> = estado.asStateFlow()
    private var trabajo: Job? = null

    fun escanear(shell: DeviceShell): Job? {
        if (estado.value.escaneando) return null
        estado.update { it.copy(escaneando = true, aviso = null, apps = emptyList(), marcados = emptySet(), duracionMs = null) }
        val inicio = reloj()
        return scope
            .launch {
                val resultado =
                    try {
                        val c = catalogo()
                        Result.success(ordenParaMostrar(Inventario.leer(shell).map(c::clasificar)))
                    } catch (e: ShellException) {
                        Result.failure(e)
                    } catch (e: com.tadevstudio.optimizerdecos.core.catalogo.CatalogoInvalido) {
                        Result.failure(e)
                    }
                estado.update { e ->
                    resultado.fold(
                        onSuccess = { e.copy(escaneando = false, apps = it, duracionMs = reloj() - inicio) },
                        onFailure = { e.copy(escaneando = false, aviso = if (it is ShellException) SIN_LISTA else SIN_CATALOGO) },
                    )
                }
            }.also { trabajo = it }
    }

    /** Marca o desmarca, solo si se puede (HU-04 CA2, CA5, CA6). */
    fun alternar(paquete: String) {
        estado.update { e ->
            val app = e.apps.firstOrNull { it.paquete.paquete == paquete } ?: return@update e
            when {
                paquete in e.marcados -> e.copy(marcados = e.marcados - paquete)
                seleccionable(app, e.modoAvanzado) -> e.copy(marcados = e.marcados + paquete)
                else -> e
            }
        }
    }

    /** RF-20: la UI pide confirmación antes de llamar con true. Al apagarlo se desmarca lo que ya no se puede marcar. */
    fun modoAvanzado(activo: Boolean) {
        estado.update { e ->
            val quedan = e.marcados.filterTo(mutableSetOf()) { p -> e.apps.any { it.paquete.paquete == p && seleccionable(it, activo) } }
            e.copy(modoAvanzado = activo, marcados = quedan)
        }
    }

    /** Se desconectó el deco: el escaneo era de ese deco, y el modo avanzado no sobrevive a la conexión. */
    fun limpiar() {
        trabajo?.cancel()
        trabajo = null
        estado.value = EstadoEscaneo()
    }

    companion object {
        const val SIN_LISTA = "No se pudo leer la lista de apps del deco. Revisá la conexión y volvé a escanear."
        const val SIN_CATALOGO = "El catálogo de la app está dañado: reinstalá la app."
    }
}
