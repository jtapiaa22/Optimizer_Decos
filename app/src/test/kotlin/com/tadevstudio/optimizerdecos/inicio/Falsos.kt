// Copyright (c) 2027 TADevStudio. Todos los derechos reservados.
package com.tadevstudio.optimizerdecos.inicio

import com.tadevstudio.optimizerdecos.adb.AdbConnector
import com.tadevstudio.optimizerdecos.adb.AdbSession
import com.tadevstudio.optimizerdecos.core.descubrimiento.DecoEncontrado
import com.tadevstudio.optimizerdecos.core.descubrimiento.Descubridor
import com.tadevstudio.optimizerdecos.core.descubrimiento.Subred
import com.tadevstudio.optimizerdecos.core.shell.ShellResult
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.asFlow
import java.io.File

/** Devuelve siempre los mismos decos, filtrados por los hosts y puertos que se piden. */
class DescubridorFijo(
    private val decos: List<DecoEncontrado>,
) : Descubridor {
    override fun buscar(
        subred: Subred,
        puertos: List<Int>,
    ): Flow<DecoEncontrado> = decos.filter { it.ip in subred.hosts && it.puerto in puertos }.asFlow()
}

/** Sesión con las propiedades de la TB009KA. */
class SesionFalsa(
    override val host: String,
    override val port: Int,
    private val sinGetprop: Boolean = false,
    private val getpropLento: CompletableDeferred<Unit>? = null,
) : AdbSession {
    var cerrada = false

    override suspend fun exec(
        cmd: String,
        timeoutMs: Long,
    ): ShellResult =
        when (cmd) {
            "getprop ro.product.model" -> ShellResult(0, "TB009KA\n", "")
            "getprop ro.product.manufacturer" -> ShellResult(0, "Hivendor\n", "")
            "getprop" -> {
                getpropLento?.await()
                if (sinGetprop) {
                    ShellResult(1, "", "inaccesible")
                } else {
                    ShellResult(0, "[ro.product.model]: [TB009KA]\n[ro.build.version.sdk]: [28]\n[ro.build.version.release]: [12.1]\n", "")
                }
            }
            else -> ShellResult(1, "", "no esperado: $cmd")
        }

    override suspend fun install(
        apk: File,
        reemplazar: Boolean,
    ): ShellResult = error("no se usa")

    override fun close() {
        cerrada = true
    }
}

/** Contesta con [respuestas] en orden (la última se repite) y anota cada llamada. Sin respuestas: conecta. */
class ConnectorGuionado(
    private vararg val respuestas: Throwable?,
) : AdbConnector {
    val llamadas = mutableListOf<Pair<String, Int>>()
    val sesiones = mutableListOf<SesionFalsa>()
    var sinGetprop = false
    var getpropLento: CompletableDeferred<Unit>? = null

    override suspend fun connect(
        host: String,
        port: Int,
        timeoutMs: Long,
    ): Result<AdbSession> {
        llamadas += host to port
        val e = respuestas.getOrNull(llamadas.size - 1) ?: respuestas.lastOrNull().takeIf { llamadas.size > respuestas.size }
        return if (e !=
            null
        ) {
            Result.failure(e)
        } else {
            Result.success(SesionFalsa(host, port, sinGetprop, getpropLento).also { sesiones += it })
        }
    }
}

class AlmacenEnMemoria(
    var texto: String? = null,
) : AlmacenTexto {
    override fun leer() = texto

    override fun guardar(texto: String) {
        this.texto = texto
    }
}
