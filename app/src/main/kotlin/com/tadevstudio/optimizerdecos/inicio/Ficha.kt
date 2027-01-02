// Copyright (c) 2027 TADevStudio. Todos los derechos reservados.
package com.tadevstudio.optimizerdecos.inicio

import com.tadevstudio.optimizerdecos.core.diagnostico.FichaDeco
import com.tadevstudio.optimizerdecos.core.diagnostico.versionPorSdk

/** HU-02 CA3: un deco con ro.adb.secure distinto de 1 acepta cualquier conexión ADB sin preguntar. */
const val ADB_ABIERTO = "Cualquiera en la red tiene shell en este deco"

/** HU-02 (RF-03): las líneas de la ficha real, en el orden en que se muestran. Lo declarado se muestra siempre, y se marca si es falso. */
fun lineasFicha(f: FichaDeco): List<String> =
    buildList {
        add(listOf(f.modelo, f.fabricante).filter { it.isNotEmpty() }.joinToString(" · "))
        add(lineaVersion(f))
        add(lineaRam(f))
        add(if (f.adbSeguro) "ADB: pide autorización (ro.adb.secure=1)" else "ADB: no pide autorización (ro.adb.secure no es 1)")
        add(
            listOfNotNull(
                f.abi.takeIf { it.isNotEmpty() }?.let { "ABI $it" },
                f.resolucion?.let { r -> "pantalla $r" + (f.densidad?.let { " a $it dpi" } ?: "") },
            ).joinToString(" · "),
        )
        add(lineaLaunchers(f.launchersHome))
        if (f.fingerprint.isNotEmpty()) add("Fingerprint: ${f.fingerprint}")
    }.filter { it.isNotEmpty() }

private fun lineaVersion(f: FichaDeco): String {
    val real = if (f.sdkReal > 0) "Android ${versionPorSdk(f.sdkReal)} (SDK ${f.sdkReal})" else "Android: no se pudo leer el SDK"
    val declarada = versionCorta(f.versionDeclarada)
    return when {
        declarada.isEmpty() -> real
        f.versionDeclaradaFalsa -> "$real · versión declarada falsa: $declarada"
        else -> "$real · declara $declarada"
    }
}

private fun lineaRam(f: FichaDeco): String {
    val real = if (f.ramRealMb > 0) "RAM real: ${f.ramRealMb} MB" else "RAM real: no se pudo leer"
    return when {
        f.ramDeclaradaMb <= 0 -> "$real · declarada: no se pudo leer"
        f.ramFalsa -> "$real · RAM declarada falsa: ${f.ramDeclaradaMb} MB"
        else -> "$real · declara ${f.ramDeclaradaMb} MB"
    }
}

/** FallbackHome no es un launcher: es la pantalla de respaldo del sistema (HU-12 la trata aparte). */
private fun lineaLaunchers(home: List<String>): String {
    if (home.isEmpty()) return "Launchers (HOME): no se pudieron leer"
    val (respaldo, launchers) = home.partition { it.endsWith(".FallbackHome") }
    val texto = if (launchers.isEmpty()) "ninguno" else launchers.joinToString(", ") { it.substringBefore('/') }
    return "Launchers (HOME): $texto" + if (respaldo.isNotEmpty()) " · de respaldo: FallbackHome" else ""
}

/** HU-02 CA3: advertencias que van arriba de la ficha. */
fun advertenciasFicha(f: FichaDeco): List<String> = if (f.adbSeguro) emptyList() else listOf(ADB_ABIERTO)

/** "14.0" -> "14" (como lo dice el deco, sin el ".0" que sobra). */
private fun versionCorta(v: String) = v.removeSuffix(".0")
