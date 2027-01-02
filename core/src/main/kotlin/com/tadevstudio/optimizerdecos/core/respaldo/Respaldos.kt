// Copyright (c) 2027 TADevStudio. Todos los derechos reservados.
package com.tadevstudio.optimizerdecos.core.respaldo

import com.tadevstudio.optimizerdecos.core.diagnostico.FichaDeco
import com.tadevstudio.optimizerdecos.core.diagnostico.propiedades
import com.tadevstudio.optimizerdecos.core.shell.DeviceShell
import com.tadevstudio.optimizerdecos.core.shell.ShellException
import java.security.MessageDigest
import java.time.Instant
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

/**
 * Contrato §4 (HU-03). [serie] es el SHA-256 de `ro.serialno`: alcanza para reconocer al deco y la serie no queda a la vista
 * en el índice. Los archivos sí la tienen (`getprop.txt`): el respaldo se guarda solo en el celular.
 */
data class Respaldo(
    val id: String,
    val fecha: Instant,
    val fingerprint: String,
    val serie: String,
    val archivos: Map<String, String>,
)

interface RespaldoStore {
    fun guardar(r: Respaldo)

    /** El más nuevo de ese deco (mismo fingerprint y serie), o null. */
    fun ultimo(
        fingerprint: String,
        serie: String,
    ): Respaldo?
}

/** Lo que devuelve [Respaldos.asegurar]: el respaldo y si ya estaba. */
data class RespaldoAsegurado(
    val respaldo: Respaldo,
    val reutilizado: Boolean,
)

object Respaldos {
    /** HU-03 CA2: archivo -> comando de solo lectura (los nombres de `tv-backup-*`). */
    val COMANDOS =
        linkedMapOf(
            "packages-f.txt" to "pm list packages -f",
            "packages-disabled.txt" to "pm list packages -d",
            "packages-3.txt" to "pm list packages -3",
            "getprop.txt" to "getprop",
            "settings-system.txt" to "settings list system",
            "settings-secure.txt" to "settings list secure",
            "settings-global.txt" to "settings list global",
        )

    /** Un comando por llamada. Si alguno falla, no hay respaldo (RNF-02): lanza [ShellException] en vez de guardar uno incompleto. */
    suspend fun crear(
        shell: DeviceShell,
        ficha: FichaDeco,
        ahora: Instant = Instant.now(),
    ): Respaldo = crear(shell, ficha, ahora, serie = null)

    /** [serie] null: sale del `getprop` del respaldo. [asegurar] pasa la que usó para buscar, así al reconectar lo encuentra. */
    private suspend fun crear(
        shell: DeviceShell,
        ficha: FichaDeco,
        ahora: Instant,
        serie: String?,
    ): Respaldo {
        val archivos = linkedMapOf<String, String>()
        for ((archivo, cmd) in COMANDOS) {
            val r = shell.exec(cmd)
            if (!r.ok) throw ShellException("No se pudo respaldar: `$cmd` terminó con error ${r.exitCode}")
            archivos[archivo] = r.stdout
        }
        val deco = serie ?: serieLocal(propiedades(archivos.getValue("getprop.txt"))["ro.serialno"].orEmpty())
        return Respaldo(idPara(ahora, deco), ahora, ficha.fingerprint, deco, archivos)
    }

    /** HU-03 CA1 y CA3 (D-22): si ese deco ya tiene respaldo se reutiliza; si no, se crea y se guarda antes de devolverlo. */
    suspend fun asegurar(
        shell: DeviceShell,
        ficha: FichaDeco,
        store: RespaldoStore,
        ahora: Instant = Instant.now(),
    ): RespaldoAsegurado {
        val serie = serieLocal(shell.exec("getprop ro.serialno").stdout.trim())
        store.ultimo(ficha.fingerprint, serie)?.let { return RespaldoAsegurado(it, reutilizado = true) }
        val nuevo = crear(shell, ficha, ahora, serie)
        store.guardar(nuevo)
        return RespaldoAsegurado(nuevo, reutilizado = false)
    }

    /** SHA-256 en hexadecimal de la serie, sin espacios. Sin serie, el hash de "" (todos los decos sin serie se parecen: D-22). */
    fun serieLocal(serialno: String): String =
        MessageDigest
            .getInstance("SHA-256")
            .digest(serialno.trim().toByteArray())
            .joinToString("") { "%02x".format(it) }

    private val FORMATO_ID = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss").withZone(ZoneOffset.UTC)

    private fun idPara(
        fecha: Instant,
        serie: String,
    ) = "${FORMATO_ID.format(fecha)}-${serie.take(8)}"
}
