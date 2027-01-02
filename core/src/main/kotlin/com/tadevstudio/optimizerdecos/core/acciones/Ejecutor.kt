// Copyright (c) 2027 TADevStudio. Todos los derechos reservados.
package com.tadevstudio.optimizerdecos.core.acciones

import com.tadevstudio.optimizerdecos.core.catalogo.Catalogo
import com.tadevstudio.optimizerdecos.core.catalogo.Categoria
import com.tadevstudio.optimizerdecos.core.catalogo.NOMBRE_VALIDO
import com.tadevstudio.optimizerdecos.core.catalogo.PaqueteInstalado
import com.tadevstudio.optimizerdecos.core.diagnostico.FichaDeco
import com.tadevstudio.optimizerdecos.core.respaldo.RespaldoStore
import com.tadevstudio.optimizerdecos.core.respaldo.Respaldos
import com.tadevstudio.optimizerdecos.core.shell.DeviceShell
import com.tadevstudio.optimizerdecos.core.shell.ShellResult
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.FlowCollector
import kotlinx.coroutines.flow.flow
import java.time.Instant

class SinRespaldo : Exception("No hay respaldo de este deco")

/** Contrato §7 (HU-05). */
class Ejecutor(
    private val catalogo: Catalogo,
    private val journal: Journal,
    private val respaldos: RespaldoStore,
    private val reloj: () -> Instant = Instant::now,
) {
    /**
     * De a una acción (CA4): rechaza Críticos y nombres inválidos (CA5), registra PENDIENTE con su inversa ANTES de ejecutar
     * (RNF-01), y si el deco responde "is in whitelist" la marca REEMPLAZADA_POR_SUSPENDER y suspende (CA3).
     * Emite cada entrada dos veces: PENDIENTE al empezar y con su estado final al terminar.
     * Sin respaldo de este deco lanza [SinRespaldo] sin tocar nada (RNF-02). Si se corta la conexión, la acción en curso queda
     * PENDIENTE (el deco no confirmó) y el flujo termina con la [com.tadevstudio.optimizerdecos.core.shell.ShellException].
     */
    fun aplicar(
        shell: DeviceShell,
        ficha: FichaDeco,
        acciones: List<Accion>,
    ): Flow<EntradaJournal> =
        flow {
            val serie = Respaldos.serieLocal(shell.exec("getprop ro.serialno").stdout.trim())
            respaldos.ultimo(ficha.fingerprint, serie) ?: throw SinRespaldo()
            for (a in acciones) {
                if (protegido(a.paquete)) {
                    val e = entrada(ficha, a, EstadoAccion.RECHAZADA_PROTEGIDO, PROTEGIDO)
                    emit(e.copy(id = journal.registrar(e)))
                    continue
                }
                val resultado = ejecutar(shell, ficha, a)
                if (resultado.estado == EstadoAccion.REEMPLAZADA_POR_SUSPENDER) {
                    ejecutar(shell, ficha, Accion.Suspender(a.paquete))
                }
            }
        }

    private suspend fun FlowCollector<EntradaJournal>.ejecutar(
        shell: DeviceShell,
        ficha: FichaDeco,
        a: Accion,
    ): EntradaJournal {
        val pendiente = entrada(ficha, a, EstadoAccion.PENDIENTE, "")
        val id = journal.registrar(pendiente)
        emit(pendiente.copy(id = id))
        val salidas = mutableListOf<String>()
        var estado = EstadoAccion.OK
        for (cmd in a.comandos()) {
            val r = shell.exec(cmd)
            salidas += r.texto()
            estado = evaluar(r)
            if (estado != EstadoAccion.OK) break
        }
        // Suspender es el reemplazo: si también lo frena la whitelist, no hay a qué pasar.
        if (estado == EstadoAccion.REEMPLAZADA_POR_SUSPENDER && !reemplazable(a)) estado = EstadoAccion.FALLO
        val salida = salidas.joinToString("\n").trim()
        journal.actualizar(id, estado, salida)
        return pendiente.copy(id = id, estado = estado, salida = salida).also { emit(it) }
    }

    private fun reemplazable(a: Accion) = a is Accion.Desactivar || a is Accion.DesinstalarUsuario0

    /** RF-07: lo que el catálogo dice Crítico (exacto o por prefijo) no se toca, venga de donde venga. */
    private fun protegido(paquete: String): Boolean {
        if (!NOMBRE_VALIDO.matches(paquete)) return true
        val p = PaqueteInstalado(paquete, null, null, true, true, null, null, null, null, false, emptySet(), false)
        return catalogo.clasificar(p).categoria == Categoria.CRITICO
    }

    private fun entrada(
        ficha: FichaDeco,
        a: Accion,
        estado: EstadoAccion,
        salida: String,
    ) = EntradaJournal(0, ficha.fingerprint, a, a.inversa(), estado, salida, reloj())

    companion object {
        const val PROTEGIDO = "Paquete protegido"

        private fun ShellResult.texto() = (stdout + "\n" + stderr).trim()

        /**
         * D-24: `pm` a veces sale con 0 aunque falle, así que también se mira el texto. "is in whitelist" es la protección
         * del firmware del Flow (devices/flowbox-f1).
         */
        internal fun evaluar(r: ShellResult): EstadoAccion {
            val t = r.texto()
            return when {
                "is in whitelist" in t -> EstadoAccion.REEMPLAZADA_POR_SUSPENDER
                !r.ok -> EstadoAccion.FALLO
                FALLAS.any { it.containsMatchIn(t) } -> EstadoAccion.FALLO
                else -> EstadoAccion.OK
            }
        }

        private val FALLAS =
            listOf(
                Regex("""^Error""", RegexOption.MULTILINE),
                Regex("""^Failure""", RegexOption.MULTILINE),
                Regex("""Exception"""),
                Regex("""Unknown package""", RegexOption.IGNORE_CASE),
                Regex("""not installed""", RegexOption.IGNORE_CASE),
            )
    }
}
