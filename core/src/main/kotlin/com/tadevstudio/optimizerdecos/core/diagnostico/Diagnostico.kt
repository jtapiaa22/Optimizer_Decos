// Copyright (c) 2027 TADevStudio. Todos los derechos reservados.
package com.tadevstudio.optimizerdecos.core.diagnostico

import com.tadevstudio.optimizerdecos.core.shell.DeviceShell
import com.tadevstudio.optimizerdecos.core.shell.ShellException

/** Lo mínimo para nombrar al deco al conectar (HU-01 CA1). */
data class IdentidadDeco(
    val modelo: String,
    val fabricante: String,
)

/** Contrato §3 (HU-02, RF-03): lo que el deco es de verdad, no lo que dice. */
data class FichaDeco(
    val modelo: String,
    val fabricante: String,
    val fingerprint: String,
    /** 0: no se pudo leer (falta `ro.build.version.sdk`). */
    val sdkReal: Int,
    val versionDeclarada: String,
    val versionDeclaradaFalsa: Boolean,
    /** 0: no se pudo leer `/proc/zoneinfo`. */
    val ramRealMb: Int,
    /** 0: no se pudo leer `/proc/meminfo`. */
    val ramDeclaradaMb: Int,
    val ramFalsa: Boolean,
    val abi: String,
    val resolucion: String?,
    val densidad: Int?,
    /** ro.adb.secure == "1". Vacío o "0": cualquiera en la red tiene shell. */
    val adbSeguro: Boolean,
    /** Componentes (paquete/clase) que responden a HOME. */
    val launchersHome: List<String>,
)

/** Contrato §3. Arma los comandos de lectura del deco: la UI no arma comandos de shell (AGENTS.md). */
object Diagnostico {
    /** Un `getprop` por propiedad (solo lectura). Sin modelo, "Deco". Lanza ShellException si se cortó la conexión. */
    suspend fun leerIdentidad(shell: DeviceShell): IdentidadDeco {
        val modelo = shell.exec("getprop ro.product.model").stdout.trim()
        val fabricante = shell.exec("getprop ro.product.manufacturer").stdout.trim()
        return IdentidadDeco(modelo.ifEmpty { "Deco" }, fabricante)
    }

    /**
     * Solo comandos de lectura, uno por llamada. Sin `getprop` no hay ficha: lanza [ShellException] en vez de inventar datos
     * (un ADB "abierto" o un "SDK 0"). Si falla otro comando, su dato queda en 0, null o vacío, y la UI dice "no se pudo leer".
     * No usa `ro.build.version.release` ni `/proc/meminfo` como verdad (AGENTS.md): solo para marcar lo falseado.
     */
    suspend fun leerFicha(shell: DeviceShell): FichaDeco {
        suspend fun salida(cmd: String) = shell.exec(cmd).let { if (it.ok) it.stdout else "" }
        val props = propiedades(salida("getprop"))
        if (props.isEmpty()) throw ShellException("El deco no devolvió getprop: no se puede armar la ficha")
        val zoneinfo = salida("cat /proc/zoneinfo")
        val meminfo = salida("cat /proc/meminfo")
        val tamanio = salida("wm size")
        val densidad = salida("wm density")
        val home = salida("cmd package query-activities -a android.intent.action.MAIN -c android.intent.category.HOME")

        val sdk = props["ro.build.version.sdk"]?.trim()?.toIntOrNull() ?: 0
        val declarada = props["ro.build.version.release"].orEmpty().trim()
        val ramReal = ramRealMbDesdeZoneinfo(zoneinfo)
        val ramDeclarada = ramDeclaradaMbDesdeMeminfo(meminfo)
        return FichaDeco(
            modelo = props["ro.product.model"].orEmpty().ifEmpty { "Deco" },
            fabricante = props["ro.product.manufacturer"].orEmpty(),
            fingerprint = props["ro.build.fingerprint"].orEmpty(),
            sdkReal = sdk,
            versionDeclarada = declarada,
            versionDeclaradaFalsa = versionDeclaradaFalsa(sdk, declarada),
            ramRealMb = ramReal,
            ramDeclaradaMb = ramDeclarada,
            ramFalsa = ramFalsa(ramReal, ramDeclarada),
            abi = props["ro.product.cpu.abi"].orEmpty(),
            resolucion = resolucionDesdeWm(tamanio),
            densidad = densidadDesdeWm(densidad),
            adbSeguro = props["ro.adb.secure"]?.trim() == "1",
            launchersHome = launchersDesdeQueryActivities(home),
        )
    }
}

private val VERSIONES =
    mapOf(
        21 to "5.0",
        22 to "5.1",
        23 to "6.0",
        24 to "7.0",
        25 to "7.1",
        26 to "8.0",
        27 to "8.1",
        28 to "9",
        29 to "10",
        30 to "11",
        31 to "12",
        32 to "12L",
        33 to "13",
        34 to "14",
        35 to "15",
        36 to "16",
    )

/** 25 -> "7.1". Un SDK que no está en la tabla: "SDK n". */
fun versionPorSdk(sdk: Int): String = VERSIONES[sdk] ?: "SDK $sdk"

/**
 * D-20: la versión declarada tiene que ser la del SDK real o empezar con ella ("7.1.2" con SDK 25 está bien; "12.1" con SDK 28,
 * no). También valen las formas cortas: "7" para el 7.0 (SDK 24) y "12" o "12L" para el 12L (SDK 32).
 */
internal fun versionDeclaradaFalsa(
    sdk: Int,
    declarada: String,
): Boolean {
    val real = VERSIONES[sdk] ?: return false
    if (declarada.isEmpty()) return false
    val validas = setOf(real, real.removeSuffix("L"), real.removeSuffix(".0"))
    return validas.none { declarada == it || declarada.startsWith("$it.") }
}

/** Suma de "present" de todas las zonas, en MB. Supone páginas de 4 KB, como en todas las cajas documentadas (D-20). */
fun ramRealMbDesdeZoneinfo(zoneinfo: String): Int =
    (Regex("""^\s*present\s+(\d+)""", RegexOption.MULTILINE).findAll(zoneinfo).sumOf { it.groupValues[1].toLong() } * 4 / 1024).toInt()

/** `MemTotal` de /proc/meminfo en MB (lo que el firmware dice tener). */
internal fun ramDeclaradaMbDesdeMeminfo(meminfo: String): Int =
    Regex("""^MemTotal:\s+(\d+)\s*kB""", RegexOption.MULTILINE)
        .find(meminfo)
        ?.groupValues
        ?.get(1)
        ?.toLong()
        ?.let { (it / 1024).toInt() }
        ?: 0

/**
 * D-20: el kernel reserva memoria, así que en un deco honesto `MemTotal` es un poco menor que la RAM real (el Flow: 1938 de
 * 2048 MB). Si la supera en más de un 25 %, el firmware la está inflando (la MBOX: 7984 contra 1024 MB).
 */
internal fun ramFalsa(
    realMb: Int,
    declaradaMb: Int,
): Boolean = realMb > 0 && declaradaMb > realMb * 1.25

/** "Physical size: 1920x1080" (y "Override size" si alguien la cambió) -> la que se ve. */
internal fun resolucionDesdeWm(salida: String): String? =
    (Regex("""Override size:\s*(\d+x\d+)""").find(salida) ?: Regex("""Physical size:\s*(\d+x\d+)""").find(salida))?.groupValues?.get(1)

internal fun densidadDesdeWm(salida: String): Int? =
    (Regex("""Override density:\s*(\d+)""").find(salida) ?: Regex("""Physical density:\s*(\d+)""").find(salida))
        ?.groupValues
        ?.get(1)
        ?.toIntOrNull()

/** De `cmd package query-activities`: "paquete/clase" de cada actividad. Sin salida (SDK < 24), lista vacía. */
internal fun launchersDesdeQueryActivities(salida: String): List<String> =
    Regex("""ActivityInfo:\s*\n\s*name=(\S+)\s*\n\s*packageName=(\S+)""")
        .findAll(salida)
        .map { "${it.groupValues[2]}/${it.groupValues[1]}" }
        .distinct()
        .toList()

/** Líneas "[clave]: [valor]" de `getprop`. */
internal fun propiedades(getprop: String): Map<String, String> =
    Regex("""^\[([^\]]+)\]: \[(.*)\]\s*$""", RegexOption.MULTILINE)
        .findAll(getprop)
        .associate { it.groupValues[1] to it.groupValues[2] }
