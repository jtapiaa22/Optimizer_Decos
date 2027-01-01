// Copyright (c) 2027 TADevStudio. Todos los derechos reservados.
package com.tadevstudio.optimizerdecos.core.shell

/** Contrato §1: shell del deco. */
interface DeviceShell {
    /** Ejecuta un comando en `adb shell`. No lanza por exit != 0; lanza [ShellException] solo si se cortó la conexión. */
    suspend fun exec(
        cmd: String,
        timeoutMs: Long = 15_000,
    ): ShellResult
}

data class ShellResult(
    val exitCode: Int,
    val stdout: String,
    val stderr: String,
) {
    val ok: Boolean get() = exitCode == 0
}

class ShellException(
    msg: String,
    cause: Throwable? = null,
) : Exception(msg, cause)
