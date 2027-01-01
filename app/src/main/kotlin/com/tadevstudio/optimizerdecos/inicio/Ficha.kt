// Copyright (c) 2027 TADevStudio. Todos los derechos reservados.
package com.tadevstudio.optimizerdecos.inicio

import com.tadevstudio.optimizerdecos.core.diagnostico.FichaDeco
import com.tadevstudio.optimizerdecos.core.diagnostico.versionPorSdk

/** HU-02 CA3: un deco con ro.adb.secure distinto de 1 acepta cualquier conexión ADB sin preguntar. */
const val ADB_ABIERTO = "Cualquiera en la red tiene shell en este deco"

/** HU-02: las líneas de la ficha real, en el orden en que se muestran. */
fun lineasFicha(f: FichaDeco): List<String> =
    buildList {
        add(listOf(f.modelo, f.fabricante).filter { it.isNotEmpty() }.joinToString(" · "))
        add(
            "Android ${versionPorSdk(f.sdkReal)} (SDK ${f.sdkReal})" +
                if (f.versionDeclaradaFalsa) " · versión declarada falsa: ${versionCorta(f.versionDeclarada)}" else "",
        )
        add(
            "RAM real: ${f.ramRealMb} MB" +
                if (f.ramFalsa) " · RAM declarada falsa: ${f.ramDeclaradaMb} MB" else "",
        )
        add(
            listOfNotNull(
                f.abi.takeIf { it.isNotEmpty() }?.let { "ABI $it" },
                f.resolucion?.let { r -> "pantalla $r" + (f.densidad?.let { " a $it dpi" } ?: "") },
            ).joinToString(" · "),
        )
        add(
            if (f.launchersHome.isEmpty()) {
                "Launchers (HOME): no se pudieron leer"
            } else {
                "Launchers (HOME): " + f.launchersHome.joinToString(", ") { it.substringBefore('/') }
            },
        )
        if (f.fingerprint.isNotEmpty()) add("Fingerprint: ${f.fingerprint}")
    }.filter { it.isNotEmpty() }

/** HU-02 CA3: advertencias que van arriba de la ficha. */
fun advertenciasFicha(f: FichaDeco): List<String> = if (f.adbSeguro) emptyList() else listOf(ADB_ABIERTO)

/** "14.0" -> "14" (como lo dice el deco, sin el ".0" que sobra). */
private fun versionCorta(v: String) = v.removeSuffix(".0")
