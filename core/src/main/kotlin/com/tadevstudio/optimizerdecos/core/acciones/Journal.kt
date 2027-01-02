// Copyright (c) 2027 TADevStudio. Todos los derechos reservados.
package com.tadevstudio.optimizerdecos.core.acciones

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long
import java.time.Instant

enum class EstadoAccion { PENDIENTE, OK, FALLO, RECHAZADA_PROTEGIDO, REEMPLAZADA_POR_SUSPENDER }

data class EntradaJournal(
    val id: Long,
    val fingerprint: String,
    val accion: Accion,
    val inversa: Accion,
    val estado: EstadoAccion,
    val salida: String,
    val fecha: Instant,
)

/** Contrato §7. [registrar] ignora el id que trae la entrada y devuelve el que le asigna. */
interface Journal {
    fun registrar(e: EntradaJournal): Long

    fun actualizar(
        id: Long,
        estado: EstadoAccion,
        salida: String,
    )

    fun deDeco(fingerprint: String): List<EntradaJournal>
}

/**
 * D-24: el journal se guarda como líneas que solo se agregan (una por registro y una por cambio de estado). Si la app muere a
 * la mitad, lo escrito queda: una acción registrada y sin resultado sigue PENDIENTE, que es lo que se sabe de ella.
 */
object FormatoJournal {
    sealed class Linea {
        data class Registro(
            val entrada: EntradaJournal,
        ) : Linea()

        data class Cambio(
            val id: Long,
            val estado: EstadoAccion,
            val salida: String,
        ) : Linea()
    }

    fun registro(e: EntradaJournal): String =
        JsonObject(
            mapOf(
                "tipo" to JsonPrimitive("registro"),
                "id" to JsonPrimitive(e.id),
                "fingerprint" to JsonPrimitive(e.fingerprint),
                "accion" to JsonPrimitive(nombre(e.accion)),
                "inversa" to JsonPrimitive(nombre(e.inversa)),
                "paquete" to JsonPrimitive(e.accion.paquete),
                "estado" to JsonPrimitive(e.estado.name),
                "salida" to JsonPrimitive(e.salida),
                "fecha" to JsonPrimitive(e.fecha.toString()),
            ),
        ).toString()

    fun cambio(
        id: Long,
        estado: EstadoAccion,
        salida: String,
    ): String =
        JsonObject(
            mapOf(
                "tipo" to JsonPrimitive("cambio"),
                "id" to JsonPrimitive(id),
                "estado" to JsonPrimitive(estado.name),
                "salida" to JsonPrimitive(salida),
            ),
        ).toString()

    /** null si la línea está cortada (la app murió escribiéndola) o no se entiende: se saltea. */
    fun leer(linea: String): Linea? =
        runCatching {
            val o = Json.parseToJsonElement(linea).jsonObject

            fun s(k: String) = o.getValue(k).jsonPrimitive.content
            when (s("tipo")) {
                "registro" ->
                    Linea.Registro(
                        EntradaJournal(
                            o.getValue("id").jsonPrimitive.long,
                            s("fingerprint"),
                            accion(s("accion"), s("paquete")),
                            accion(s("inversa"), s("paquete")),
                            EstadoAccion.valueOf(s("estado")),
                            s("salida"),
                            Instant.parse(s("fecha")),
                        ),
                    )
                "cambio" -> Linea.Cambio(o.getValue("id").jsonPrimitive.long, EstadoAccion.valueOf(s("estado")), s("salida"))
                else -> null
            }
        }.getOrNull()

    /** Aplica las líneas en orden: cada entrada con su último estado. */
    fun reconstruir(lineas: Sequence<String>): List<EntradaJournal> {
        val entradas = linkedMapOf<Long, EntradaJournal>()
        for (l in lineas) {
            when (val x = leer(l)) {
                is Linea.Registro -> entradas[x.entrada.id] = x.entrada
                is Linea.Cambio -> entradas[x.id]?.let { entradas[x.id] = it.copy(estado = x.estado, salida = x.salida) }
                null -> Unit
            }
        }
        return entradas.values.toList()
    }

    private fun nombre(a: Accion) = a::class.simpleName!!

    private fun accion(
        nombre: String,
        paquete: String,
    ): Accion =
        when (nombre) {
            "Desactivar" -> Accion.Desactivar(paquete)
            "Reactivar" -> Accion.Reactivar(paquete)
            "DesinstalarUsuario0" -> Accion.DesinstalarUsuario0(paquete)
            "Reinstalar" -> Accion.Reinstalar(paquete)
            "Suspender" -> Accion.Suspender(paquete)
            "Dessuspender" -> Accion.Dessuspender(paquete)
            else -> error("acción desconocida: $nombre")
        }
}
