// Copyright (c) 2027 TADevStudio. Todos los derechos reservados.
package com.tadevstudio.optimizerdecos.adb

import com.tadevstudio.optimizerdecos.core.shell.DeviceShell
import com.tadevstudio.optimizerdecos.core.shell.ShellResult
import java.io.File

/** Contrato §2: conexión ADB por TCP. */
interface AdbConnector {
    suspend fun connect(
        host: String,
        port: Int,
        timeoutMs: Long = 5_000,
    ): Result<AdbSession>
}

interface AdbSession :
    DeviceShell,
    AutoCloseable {
    val host: String
    val port: Int

    suspend fun install(
        apk: File,
        reemplazar: Boolean = true,
    ): ShellResult
}

sealed class ConexionError(
    msg: String,
) : Exception(msg) {
    object PuertoCerrado : ConexionError("Puerto cerrado")

    object Timeout : ConexionError("Sin respuesta")

    object NoAutorizado : ConexionError("Falta aceptar la autorización en la tele")

    class Otro(
        val detalle: String,
    ) : ConexionError(detalle)
}
