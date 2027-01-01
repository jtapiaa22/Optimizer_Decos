// Copyright (c) 2027 TADevStudio. Todos los derechos reservados.
package com.tadevstudio.optimizerdecos.inicio

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Un deco al que ya se conectó este celular (HU-01 CA4). Se guarda solo en el celular: nunca va a Claude (RNF-04). */
data class Reciente(
    val ip: String,
    val puerto: Int,
    val nombre: String?,
)

/** Dónde se guarda el texto de la lista. En la app, SharedPreferences; en los tests, memoria. */
interface AlmacenTexto {
    fun leer(): String?

    fun guardar(texto: String)
}

/** Últimos [maximo] decos conectados, el más reciente primero y sin repetir IP:puerto. */
class Recientes(
    private val almacen: AlmacenTexto,
    private val maximo: Int = 5,
) {
    private val lista = MutableStateFlow(cargar())
    val estado: StateFlow<List<Reciente>> = lista.asStateFlow()

    fun agregar(r: Reciente) {
        val nueva = (listOf(r) + lista.value.filterNot { it.ip == r.ip && it.puerto == r.puerto }).take(maximo)
        lista.value = nueva
        almacen.guardar(nueva.joinToString("\n") { "${it.ip}\t${it.puerto}\t${it.nombre.orEmpty().replace(Regex("[\t\n]"), " ")}" })
    }

    private fun cargar(): List<Reciente> =
        almacen
            .leer()
            .orEmpty()
            .lines()
            .mapNotNull { linea ->
                val partes = linea.split("\t")
                val puerto = partes.getOrNull(1)?.toIntOrNull()?.takeIf { it in 1..65535 } ?: return@mapNotNull null
                Reciente(partes[0], puerto, partes.getOrNull(2)?.takeIf(String::isNotBlank))
            }.take(maximo)
}

class PreferenciasRecientes(
    context: Context,
) : AlmacenTexto {
    private val prefs = context.getSharedPreferences("recientes", Context.MODE_PRIVATE)

    override fun leer(): String? = prefs.getString("lista", null)

    override fun guardar(texto: String) = prefs.edit().putString("lista", texto).apply()
}
