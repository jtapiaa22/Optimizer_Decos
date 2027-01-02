// Copyright (c) 2027 TADevStudio. Todos los derechos reservados.
package com.tadevstudio.optimizerdecos.respaldo

import com.tadevstudio.optimizerdecos.core.respaldo.Respaldo
import com.tadevstudio.optimizerdecos.core.respaldo.RespaldoStore
import java.io.File
import java.time.Instant
import java.util.Properties
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * HU-03: los respaldos van al almacenamiento privado de la app (`files/respaldos/<id>/`), que no sale del celular
 * (`allowBackup=false`). Cada carpeta tiene los 7 archivos del contrato §4 y `respaldo.properties` con fecha, fingerprint y
 * hash de la serie. No guarda nada más: la API key está en el Keystore y nunca pasa por acá (RNF-05).
 */
class RespaldoArchivos(
    private val raiz: File,
) : RespaldoStore {
    /**
     * Se escribe en una carpeta temporal y se renombra al final: un respaldo cortado a la mitad (se cerró la app, se llenó el
     * almacenamiento) nunca se toma por bueno al reconectar.
     */
    override fun guardar(r: Respaldo) {
        require(r.id.matches(ID_VALIDO)) { "id de respaldo inválido: ${r.id}" }
        raiz.mkdirs()
        val tmp = File(raiz, "${r.id}$TEMPORAL").apply { deleteRecursively() }
        tmp.mkdirs()
        for ((nombre, texto) in r.archivos) {
            require(nombre.matches(NOMBRE_VALIDO)) { "nombre de archivo inválido: $nombre" }
            File(tmp, nombre).writeText(texto)
        }
        val datos =
            Properties().apply {
                setProperty("fecha", r.fecha.toString())
                setProperty("fingerprint", r.fingerprint)
                setProperty("serie", r.serie)
            }
        File(tmp, INDICE).outputStream().use { datos.store(it, null) }
        val destino = File(raiz, r.id)
        destino.deleteRecursively()
        check(tmp.renameTo(destino)) { "no se pudo guardar el respaldo ${r.id}" }
    }

    override fun ultimo(
        fingerprint: String,
        serie: String,
    ): Respaldo? =
        raiz
            .listFiles()
            .orEmpty()
            .filter { it.isDirectory && !it.name.endsWith(TEMPORAL) }
            .mapNotNull { leer(it) }
            .filter { it.fingerprint == fingerprint && it.serie == serie }
            .maxByOrNull { it.fecha }

    /** HU-03 CA3: un .zip con los archivos del respaldo, para compartirlo. Se rehace cada vez en [carpeta]. */
    fun zip(
        r: Respaldo,
        carpeta: File,
    ): File {
        carpeta.mkdirs()
        val archivo = File(carpeta, "respaldo-${r.id}.zip")
        ZipOutputStream(archivo.outputStream()).use { zip ->
            for ((nombre, texto) in r.archivos) {
                zip.putNextEntry(ZipEntry(nombre))
                zip.write(texto.toByteArray())
                zip.closeEntry()
            }
        }
        return archivo
    }

    private fun leer(carpeta: File): Respaldo? {
        val indice = File(carpeta, INDICE)
        if (!indice.isFile) return null
        val datos = Properties().apply { indice.inputStream().use { load(it) } }
        val fecha = datos.getProperty("fecha")?.let { runCatching { Instant.parse(it) }.getOrNull() } ?: return null
        val archivos =
            carpeta
                .listFiles()
                .orEmpty()
                .filter { it.isFile && it.name != INDICE }
                .sortedBy { ORDEN.indexOf(it.name).let { i -> if (i < 0) Int.MAX_VALUE else i } }
                .associate { it.name to it.readText() }
        return Respaldo(carpeta.name, fecha, datos.getProperty("fingerprint").orEmpty(), datos.getProperty("serie").orEmpty(), archivos)
    }

    private companion object {
        const val INDICE = "respaldo.properties"
        const val TEMPORAL = ".tmp"
        val ID_VALIDO = Regex("^[0-9A-Za-z-]+$")
        val NOMBRE_VALIDO = Regex("^[a-z0-9-]+\\.txt$")
        val ORDEN =
            listOf(
                "packages-f.txt",
                "packages-disabled.txt",
                "packages-3.txt",
                "getprop.txt",
                "settings-system.txt",
                "settings-secure.txt",
                "settings-global.txt",
            )
    }
}
