// Copyright (c) 2027 TADevStudio. Todos los derechos reservados.
package com.tadevstudio.optimizerdecos.core.fixtures

import java.io.File

/** Acceso a `fixtures/` en la raíz del repo (los tests de Gradle corren desde la carpeta del módulo). */
object Fixtures {
    val raiz: File =
        generateSequence(File("").absoluteFile) { it.parentFile }
            .map { File(it, "fixtures") }
            .firstOrNull { it.isDirectory }
            ?: error("No se encontró la carpeta fixtures/ subiendo desde ${File("").absolutePath}")

    fun texto(
        caja: String,
        archivo: String,
    ): String = File(File(raiz, caja), archivo).readText()

    fun todos(): List<File> = raiz.walkTopDown().filter { it.isFile && it.extension == "txt" }.toList()
}
