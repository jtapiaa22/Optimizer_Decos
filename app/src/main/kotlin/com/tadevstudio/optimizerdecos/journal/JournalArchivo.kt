// Copyright (c) 2027 TADevStudio. Todos los derechos reservados.
package com.tadevstudio.optimizerdecos.journal

import com.tadevstudio.optimizerdecos.core.acciones.EntradaJournal
import com.tadevstudio.optimizerdecos.core.acciones.EstadoAccion
import com.tadevstudio.optimizerdecos.core.acciones.FormatoJournal
import com.tadevstudio.optimizerdecos.core.acciones.Journal
import java.io.File
import java.io.FileOutputStream

/**
 * HU-05 (D-24): el journal en `files/journal.jsonl`, solo se le agregan líneas. Cada línea se escribe y se baja al disco
 * antes de seguir: lo que el [com.tadevstudio.optimizerdecos.core.acciones.Ejecutor] registró antes de ejecutar no se pierde
 * aunque la app muera.
 */
class JournalArchivo(
    private val archivo: File,
) : Journal {
    private var ultimoId: Long = leerTodo().maxOfOrNull { it.id } ?: 0

    init {
        // Si la app murió escribiendo, la última línea quedó sin "\n": se cierra para que la próxima no se pegue a ella.
        if (archivo.isFile && archivo.length() > 0) {
            val ultimo =
                java.io.RandomAccessFile(archivo, "r").use {
                    it.seek(it.length() - 1)
                    it.read()
                }
            if (ultimo != '\n'.code) FileOutputStream(archivo, true).use { it.write('\n'.code) }
        }
    }

    @Synchronized
    override fun registrar(e: EntradaJournal): Long {
        val id = ++ultimoId
        agregar(FormatoJournal.registro(e.copy(id = id)))
        return id
    }

    @Synchronized
    override fun actualizar(
        id: Long,
        estado: EstadoAccion,
        salida: String,
    ) = agregar(FormatoJournal.cambio(id, estado, salida))

    @Synchronized
    override fun deDeco(fingerprint: String): List<EntradaJournal> = leerTodo().filter { it.fingerprint == fingerprint }

    private fun leerTodo(): List<EntradaJournal> =
        if (archivo.isFile) archivo.bufferedReader().useLines { FormatoJournal.reconstruir(it) } else emptyList()

    private fun agregar(linea: String) {
        archivo.parentFile?.mkdirs()
        FileOutputStream(archivo, true).use { s ->
            s.write(("$linea\n").toByteArray())
            s.fd.sync()
        }
    }
}
