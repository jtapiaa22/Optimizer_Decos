// Copyright (c) 2027 TADevStudio. Todos los derechos reservados.
package com.tadevstudio.optimizerdecos.apps

import com.tadevstudio.optimizerdecos.core.acciones.Accion
import com.tadevstudio.optimizerdecos.core.acciones.Ejecutor
import com.tadevstudio.optimizerdecos.core.acciones.EntradaJournal
import com.tadevstudio.optimizerdecos.core.acciones.SinRespaldo
import com.tadevstudio.optimizerdecos.core.acciones.accionPara
import com.tadevstudio.optimizerdecos.core.catalogo.AppClasificada
import com.tadevstudio.optimizerdecos.core.diagnostico.FichaDeco
import com.tadevstudio.optimizerdecos.core.shell.DeviceShell
import com.tadevstudio.optimizerdecos.core.shell.ShellException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class EstadoLimpieza(
    /** HU-05 CA1: el resumen que espera confirmación; null si no hay. */
    val plan: List<Accion>? = null,
    val ejecutando: Boolean = false,
    /** CA4: una entrada por acción, con su último estado, en el orden en que se ejecutaron. */
    val resultados: List<EntradaJournal> = emptyList(),
    val aviso: String? = null,
)

/** HU-05: resumen, confirmación y ejecución de la limpieza. Sin Android: se prueba en JVM. */
class Limpieza(
    private val scope: CoroutineScope,
    private val ejecutor: suspend () -> Ejecutor,
) {
    private val estado = MutableStateFlow(EstadoLimpieza())
    val estadoLimpieza: StateFlow<EstadoLimpieza> = estado.asStateFlow()
    private var trabajo: Job? = null

    /** CA1: arma el resumen. No ejecuta nada. */
    fun preparar(marcadas: List<AppClasificada>) {
        if (estado.value.ejecutando) return
        val plan = marcadas.mapNotNull(::accionPara)
        estado.update { it.copy(plan = plan.takeIf { p -> p.isNotEmpty() }, aviso = null) }
    }

    fun cancelar() = estado.update { it.copy(plan = null) }

    /** El técnico confirmó el resumen: recién ahora se ejecuta (RNF-02). [alTerminar] se llama si el lote terminó entero. */
    fun confirmar(
        shell: DeviceShell,
        ficha: FichaDeco,
        alTerminar: () -> Unit,
    ): Job? {
        val plan = estado.value.plan ?: return null
        if (estado.value.ejecutando) return null
        estado.value = EstadoLimpieza(ejecutando = true)
        return scope
            .launch {
                val aviso =
                    try {
                        ejecutor().aplicar(shell, ficha, plan).collect { e ->
                            estado.update { s -> s.copy(resultados = s.resultados.filterNot { it.id == e.id } + e) }
                        }
                        null
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: SinRespaldo) {
                        SIN_RESPALDO
                    } catch (e: ShellException) {
                        CORTE
                    }
                estado.update { it.copy(ejecutando = false, aviso = aviso) }
                if (aviso == null) alTerminar()
            }.also { trabajo = it }
    }

    /** Se desconectó: lo que se muestra era de ese deco. El journal ya quedó escrito. */
    fun limpiar() {
        trabajo?.cancel()
        trabajo = null
        estado.value = EstadoLimpieza()
    }

    companion object {
        const val SIN_RESPALDO = "No hay respaldo de este deco: no se aplicó nada. Desconectá y volvé a conectar para respaldarlo."
        const val CORTE =
            "Se cortó la conexión con el deco. Lo que figura OK quedó aplicado; la acción que estaba en curso quedó sin confirmar."
    }
}
