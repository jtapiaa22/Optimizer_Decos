// Copyright (c) 2027 TADevStudio. Todos los derechos reservados.
package com.tadevstudio.optimizerdecos.core.diagnostico

import com.tadevstudio.optimizerdecos.core.shell.DeviceShell

/** Lo mínimo para nombrar al deco al conectar (HU-01 CA1). La ficha completa es [Diagnostico.leerFicha] (HU-02). */
data class IdentidadDeco(
    val modelo: String,
    val fabricante: String,
)

/** Contrato §3. Arma los comandos de lectura del deco: la UI no arma comandos de shell (AGENTS.md). */
object Diagnostico {
    /** Un `getprop` por propiedad (solo lectura). Sin modelo, "Deco". Lanza ShellException si se cortó la conexión. */
    suspend fun leerIdentidad(shell: DeviceShell): IdentidadDeco {
        val modelo = shell.exec("getprop ro.product.model").stdout.trim()
        val fabricante = shell.exec("getprop ro.product.manufacturer").stdout.trim()
        return IdentidadDeco(modelo.ifEmpty { "Deco" }, fabricante)
    }
}
