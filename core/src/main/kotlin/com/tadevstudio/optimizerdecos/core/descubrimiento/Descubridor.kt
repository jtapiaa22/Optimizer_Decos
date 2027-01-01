// Copyright (c) 2027 TADevStudio. Todos los derechos reservados.
package com.tadevstudio.optimizerdecos.core.descubrimiento

import kotlinx.coroutines.flow.Flow

/**
 * Un equipo con ADB en la red. [verificado] = contestó el saludo; el 5555 abierto y callado se informa igual, sin verificar
 * (puede ser un adbd viejo que ya tiene otro cliente conectado).
 */
data class DecoEncontrado(
    val ip: String,
    val puerto: Int,
    val respuesta: RespuestaAdb?,
    val nombre: String?,
    val verificado: Boolean,
)

/** Busca decos con ADB en [subred]. `:adb` lo implementa con sockets (§10). */
interface Descubridor {
    fun buscar(
        subred: Subred,
        puertos: List<Int> = PUERTOS_ADB_HABITUALES,
    ): Flow<DecoEncontrado>
}
