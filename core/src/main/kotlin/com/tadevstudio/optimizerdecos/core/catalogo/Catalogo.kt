// Copyright (c) 2027 TADevStudio. Todos los derechos reservados.
package com.tadevstudio.optimizerdecos.core.catalogo

import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json

/** Contrato §5. Lo que se sabe de un paquete instalado; null = no se pudo leer. */
data class PaqueteInstalado(
    val paquete: String,
    val uid: Int?,
    val codePath: String?,
    val esSistema: Boolean,
    val habilitado: Boolean,
    val versionName: String?,
    val instaladoPor: String?,
    val primeraInstalacion: String?,
    val ultimaActualizacion: String?,
    val actualizadoEnData: Boolean,
    val permisosConcedidos: Set<String>,
    val accesibilidadActiva: Boolean,
)

enum class Categoria { CRITICO, MALICIOSO, BLOAT, PREGUNTAR, DESCONOCIDO }

enum class AccionSugerida { NINGUNA, DESACTIVAR, DESINSTALAR_USUARIO0, PREGUNTAR }

@Serializable
data class EntradaCatalogo(
    /** Exacto, o prefijo con `*` final (`com.sdt.*`). */
    val paquete: String,
    val categoria: Categoria,
    val accion: AccionSugerida,
    val motivo: String,
    val fuente: String,
)

data class AppClasificada(
    val paquete: PaqueteInstalado,
    val categoria: Categoria,
    val accion: AccionSugerida,
    val motivo: String?,
)

class CatalogoInvalido(
    mensaje: String,
    causa: Throwable? = null,
) : Exception(mensaje, causa)

@Serializable
data class Catalogo(
    val version: Int,
    val entradas: List<EntradaCatalogo>,
) {
    private val exactos by lazy { entradas.filterNot { it.paquete.endsWith("*") }.associateBy { it.paquete } }
    private val prefijos by lazy { entradas.filter { it.paquete.endsWith("*") }.sortedByDescending { it.paquete.length } }

    /** D-23: exacto gana sobre prefijo; entre prefijos, el más largo. Sin match, DESCONOCIDO. */
    fun clasificar(p: PaqueteInstalado): AppClasificada {
        val e = exactos[p.paquete] ?: prefijos.firstOrNull { p.paquete.startsWith(it.paquete.dropLast(1)) }
        return if (e == null) {
            AppClasificada(p, Categoria.DESCONOCIDO, AccionSugerida.NINGUNA, null)
        } else {
            AppClasificada(p, e.categoria, e.accion, e.motivo)
        }
    }

    companion object {
        private val json = Json { ignoreUnknownKeys = false }
        private val NOMBRE = Regex("""^[a-zA-Z][a-zA-Z0-9_]*(\.[a-zA-Z0-9_]+)*(\.\*)?$""")

        /** Lanza [CatalogoInvalido] si no es el formato del contrato o si un Crítico trae acción. */
        fun desdeJson(texto: String): Catalogo {
            val c =
                try {
                    json.decodeFromString<Catalogo>(texto)
                } catch (e: SerializationException) {
                    throw CatalogoInvalido("El catálogo no tiene el formato esperado: ${e.message}", e)
                } catch (e: IllegalArgumentException) {
                    throw CatalogoInvalido("El catálogo no tiene el formato esperado: ${e.message}", e)
                }
            for (e in c.entradas) {
                if (!NOMBRE.matches(e.paquete)) throw CatalogoInvalido("Paquete inválido en el catálogo: ${e.paquete}")
                if (e.categoria == Categoria.DESCONOCIDO) throw CatalogoInvalido("${e.paquete}: DESCONOCIDO no va en el catálogo")
                if (e.categoria == Categoria.CRITICO && e.accion != AccionSugerida.NINGUNA) {
                    throw CatalogoInvalido("${e.paquete}: un Crítico no lleva acción")
                }
            }
            return c
        }
    }
}
