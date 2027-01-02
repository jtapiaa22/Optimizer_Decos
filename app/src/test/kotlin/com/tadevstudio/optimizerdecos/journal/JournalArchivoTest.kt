// Copyright (c) 2027 TADevStudio. Todos los derechos reservados.
package com.tadevstudio.optimizerdecos.journal

import com.tadevstudio.optimizerdecos.core.acciones.Accion
import com.tadevstudio.optimizerdecos.core.acciones.EntradaJournal
import com.tadevstudio.optimizerdecos.core.acciones.EstadoAccion
import java.io.File
import java.nio.file.Files
import java.time.Instant
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals

class JournalArchivoTest {
    private val carpeta: File = Files.createTempDirectory("journal").toFile()
    private val archivo = File(carpeta, "journal.jsonl")

    private fun entrada(
        p: String,
        fp: String = "fp1",
    ) = EntradaJournal(0, fp, Accion.Desactivar(p), Accion.Reactivar(p), EstadoAccion.PENDIENTE, "", Instant.parse("2027-01-01T10:00:00Z"))

    @AfterTest
    fun borrar() {
        carpeta.deleteRecursively()
    }

    @Test
    fun `HU-05 RNF-07 lo registrado sobrevive a cerrar la app y los ids siguen`() {
        val j = JournalArchivo(archivo)
        val a = j.registrar(entrada("com.a"))
        j.actualizar(a, EstadoAccion.OK, "Package com.a new state: disabled-user")
        j.registrar(entrada("com.b"))
        j.registrar(entrada("com.otro", fp = "fp2"))

        val reabierto = JournalArchivo(archivo)
        assertEquals(listOf(EstadoAccion.OK, EstadoAccion.PENDIENTE), reabierto.deDeco("fp1").map { it.estado })
        assertEquals(4, reabierto.registrar(entrada("com.c")))
    }

    @Test
    fun `HU-05 RNF-07 una linea cortada por un cierre a la mitad no rompe el journal`() {
        val j = JournalArchivo(archivo)
        j.registrar(entrada("com.a"))
        archivo.appendText("""{"tipo":"cambio","id":1,"est""")
        val reabierto = JournalArchivo(archivo)
        val id = reabierto.registrar(entrada("com.b"))
        assertEquals(listOf("com.a", "com.b"), reabierto.deDeco("fp1").map { it.accion.paquete })
        reabierto.actualizar(id, EstadoAccion.OK, "ok")
        assertEquals(EstadoAccion.OK, JournalArchivo(archivo).deDeco("fp1").last().estado)
    }
}
