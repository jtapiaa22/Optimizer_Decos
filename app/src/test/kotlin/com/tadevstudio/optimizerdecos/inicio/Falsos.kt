// Copyright (c) 2027 TADevStudio. Todos los derechos reservados.
package com.tadevstudio.optimizerdecos.inicio

import com.tadevstudio.optimizerdecos.adb.AdbConnector
import com.tadevstudio.optimizerdecos.adb.AdbSession
import com.tadevstudio.optimizerdecos.core.descubrimiento.DecoEncontrado
import com.tadevstudio.optimizerdecos.core.descubrimiento.Descubridor
import com.tadevstudio.optimizerdecos.core.descubrimiento.Subred
import com.tadevstudio.optimizerdecos.core.respaldo.Respaldo
import com.tadevstudio.optimizerdecos.core.respaldo.RespaldoStore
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
    private val sinRespaldo: Boolean = false,
    private val serie: String = "SERIE-TB009KA",
) : AdbSession {
    /** Los comandos que corrió, en orden (HU-03: para ver que no se vuelve a respaldar). */
    val ejecutados = mutableListOf<String>()
    var cerrada = false

    override suspend fun exec(
        cmd: String,
        timeoutMs: Long,
    ): ShellResult =
        when (cmd.also { ejecutados += it }) {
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
            "getprop ro.serialno" -> ShellResult(0, "$serie\n", "")
            "pm list packages -f" -> ShellResult(0, "package:/system/app/Foo/Foo.apk=com.foo\n", "")
            "pm list packages -d", "pm list packages -3" -> ShellResult(0, "", "")
            "settings list system", "settings list global" -> ShellResult(0, "x=1\n", "")
            "settings list secure" -> if (sinRespaldo) ShellResult(255, "", "no") else ShellResult(0, "y=2\n", "")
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
    var sinRespaldo = false
    var serie = "SERIE-TB009KA"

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
            Result.success(SesionFalsa(host, port, sinGetprop, getpropLento, sinRespaldo, serie).also { sesiones += it })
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

/** HU-03: respaldos en memoria. */
class RespaldosEnMemoria : RespaldoStore {
    val guardados = mutableListOf<Respaldo>()

    override fun guardar(r: Respaldo) {
        guardados += r
    }

    override fun ultimo(
        fingerprint: String,
        serie: String,
    ) = guardados.filter { it.fingerprint == fingerprint && it.serie == serie }.maxByOrNull { it.fecha }
}
