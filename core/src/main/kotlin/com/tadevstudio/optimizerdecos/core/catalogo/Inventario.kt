// Copyright (c) 2027 TADevStudio. Todos los derechos reservados.
package com.tadevstudio.optimizerdecos.core.catalogo

import com.tadevstudio.optimizerdecos.core.shell.DeviceShell
import com.tadevstudio.optimizerdecos.core.shell.ShellException

/** Contrato §5 (HU-04): qué hay instalado en el deco. */
object Inventario {
    /**
     * Un comando de lectura por llamada. Sin `pm list packages -f` no hay inventario (lanza [ShellException]); si falla otro,
     * su dato queda null o vacío. La versión, las fechas y los permisos salen de `dumpsys package packages` (D-23).
     */
    suspend fun leer(shell: DeviceShell): List<PaqueteInstalado> {
        val f = shell.exec("pm list packages -f")
        if (!f.ok) throw ShellException("El deco no devolvió la lista de paquetes (pm list packages -f)")

        suspend fun salida(cmd: String) = shell.exec(cmd).let { if (it.ok) it.stdout else null }
        val uids = lineas(salida("pm list packages -U")) { it.substringAfter(" uid:", "").trim().toIntOrNull() }
        val instaladores =
            lineas(salida("pm list packages -i")) {
                it.substringAfter("installer=", "").trim().takeUnless { i ->
                    i == "null" ||
                        i.isEmpty()
                }
            }
        val desactivados = lineas(salida("pm list packages -d")) { "" }.keys
        val sistema = salida("pm list packages -s")?.let { s -> lineas(s) { "" }.keys }
        val dumpsys = salida("dumpsys package packages")?.let(::bloquesDumpsys).orEmpty()
        val accesibilidad =
            salida("settings get secure enabled_accessibility_services")
                .orEmpty()
                .trim()
                .split(':')
                .map { it.substringBefore('/') }
                .filter { it.isNotEmpty() && it != "null" }
                .toSet()

        return f.stdout
            .lines()
            .map { it.trim() }
            .filter { it.startsWith("package:") && '=' in it }
            .map { l ->
                val cuerpo = l.removePrefix("package:")
                val paquete = cuerpo.substringAfterLast('=')
                val ruta = cuerpo.substringBeforeLast('=')
                val d = dumpsys[paquete]
                val esSistema = sistema?.contains(paquete) ?: !ruta.startsWith("/data/")
                PaqueteInstalado(
                    paquete = paquete,
                    uid = uids[paquete] ?: d?.get("userId")?.toIntOrNull(),
                    codePath = ruta,
                    esSistema = esSistema,
                    habilitado = paquete !in desactivados,
                    versionName = d?.get("versionName")?.takeUnless { it == "null" || it.isEmpty() },
                    instaladoPor = instaladores[paquete] ?: d?.get("installerPackageName")?.takeUnless { it == "null" },
                    primeraInstalacion = d?.get("firstInstallTime"),
                    ultimaActualizacion = d?.get("lastUpdateTime"),
                    actualizadoEnData = esSistema && ruta.startsWith("/data/"),
                    permisosConcedidos = d?.permisos.orEmpty(),
                    accesibilidadActiva = paquete in accesibilidad,
                )
            }
    }

    /** `package:<nombre> <resto>` -> nombre a dato. */
    private fun <T> lineas(
        texto: String?,
        dato: (String) -> T,
    ): Map<String, T> =
        texto
            .orEmpty()
            .lines()
            .map { it.trim() }
            .filter { it.startsWith("package:") }
            .associate { l -> l.removePrefix("package:").substringBefore(' ') to dato(l) }

    internal class BloqueDumpsys(
        private val campos: Map<String, String>,
        val permisos: Set<String>,
    ) {
        fun get(clave: String) = campos[clave]
    }

    private val CABECERA = Regex("""^  Package \[([^\]]+)]""")
    private val CAMPO = Regex("""^\s{4}(\w+)=(.*)$""")
    private val PERMISO = Regex("""^\s+([\w.]+): granted=true""")

    /** Solo la sección "Packages:" (la de "Hidden system packages:" repite los de /system de antes de actualizarse). */
    internal fun bloquesDumpsys(texto: String): Map<String, BloqueDumpsys> {
        val bloques = mutableMapOf<String, BloqueDumpsys>()
        var actual: String? = null
        var campos = mutableMapOf<String, String>()
        var permisos = mutableSetOf<String>()

        fun cerrar() {
            actual?.let { if (it !in bloques) bloques[it] = BloqueDumpsys(campos, permisos) }
            actual = null
        }
        for (l in texto.lines()) {
            if (l.isNotEmpty() && !l.startsWith(" ")) {
                cerrar()
                if (l.startsWith("Hidden system packages")) break
                continue
            }
            val cab = CABECERA.find(l)
            if (cab != null) {
                cerrar()
                actual = cab.groupValues[1]
                campos = mutableMapOf()
                permisos = mutableSetOf()
                continue
            }
            if (actual == null) continue
            CAMPO.find(l)?.let { m -> campos.putIfAbsent(m.groupValues[1], m.groupValues[2].trim()) }
            PERMISO.find(l)?.let { permisos += it.groupValues[1] }
        }
        cerrar()
        return bloques
    }
}
