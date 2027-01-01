// Copyright (c) 2027 TADevStudio. Todos los derechos reservados.
package com.tadevstudio.optimizerdecos.adb

import com.tadevstudio.optimizerdecos.core.shell.ShellException
import com.tadevstudio.optimizerdecos.core.shell.ShellResult
import dadb.AdbAuthException
import dadb.AdbException
import dadb.AdbKeyPair
import dadb.AdbTimeoutException
import dadb.Dadb
import dadb.InstallResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.net.ConnectException
import java.net.NoRouteToHostException
import java.net.SocketTimeoutException

/**
 * Implementación de §2 con dadb. La clave RSA del celular vive en [dirClaves] (almacenamiento privado de la app):
 * se genera una sola vez, así el deco la recuerda después de "Permitir siempre".
 */
class DadbConnector(
    private val dirClaves: File,
    /** Tiempo para que el técnico acepte la autorización en la tele (ro.adb.secure=1). */
    private val esperaAutorizacionMs: Int = 30_000,
) : AdbConnector {
    private fun claves(): AdbKeyPair {
        val priv = File(dirClaves, "adbkey")
        val pub = File(dirClaves, "adbkey.pub")
        if (!priv.exists() || !pub.exists()) {
            dirClaves.mkdirs()
            AdbKeyPair.generate(priv, pub)
        }
        return AdbKeyPair.read(priv, pub)
    }

    override suspend fun connect(
        host: String,
        port: Int,
        timeoutMs: Long,
    ): Result<AdbSession> =
        withContext(Dispatchers.IO) {
            try {
                val dadb =
                    Dadb.create(
                        host = host,
                        port = port,
                        keyPair = claves(),
                        connectTimeout = timeoutMs.toInt(),
                        socketTimeout = esperaAutorizacionMs,
                    )
                // dadb conecta de forma perezosa: un comando inocuo fuerza la conexión y la autenticación.
                val r = dadb.shell("echo ok")
                if (r.exitCode != 0) {
                    dadb.close()
                    return@withContext Result.failure(ConexionError.Otro(r.allOutput.trim()))
                }
                Result.success(DadbSession(dadb, host, port))
            } catch (e: Exception) {
                Result.failure(traducir(e))
            }
        }

    private fun traducir(e: Throwable): ConexionError {
        var c: Throwable? = e
        while (c != null) {
            when (c) {
                is ConnectException, is NoRouteToHostException -> return ConexionError.PuertoCerrado
                is SocketTimeoutException, is AdbTimeoutException -> return ConexionError.Timeout
                is AdbAuthException -> return ConexionError.NoAutorizado
            }
            c = c.cause
        }
        return ConexionError.Otro(e.message ?: e::class.java.simpleName)
    }
}

private class DadbSession(
    private val dadb: Dadb,
    override val host: String,
    override val port: Int,
) : AdbSession {
    override suspend fun exec(
        cmd: String,
        timeoutMs: Long,
    ): ShellResult =
        withContext(Dispatchers.IO) {
            // dadb bloquea el hilo: el límite real lo pone socketTimeout (una corrutina no puede cortar una lectura bloqueante).
            try {
                val r = dadb.shell(cmd)
                ShellResult(r.exitCode, r.output, r.errorOutput)
            } catch (e: AdbException) {
                throw ShellException("Se cortó la conexión con el deco", e)
            }
        }

    override suspend fun install(
        apk: File,
        reemplazar: Boolean,
    ): ShellResult =
        withContext(Dispatchers.IO) {
            try {
                val opciones = if (reemplazar) arrayOf("-r") else emptyArray()
                when (val r = dadb.install(apk, *opciones)) {
                    is InstallResult.Success -> ShellResult(0, "Success", "")
                    is InstallResult.Failure -> ShellResult(1, "", r.reason)
                }
            } catch (e: AdbException) {
                throw ShellException("Se cortó la conexión con el deco", e)
            }
        }

    override fun close() = dadb.close()
}
