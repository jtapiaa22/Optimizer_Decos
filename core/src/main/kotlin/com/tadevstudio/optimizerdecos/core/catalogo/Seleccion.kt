// Copyright (c) 2027 TADevStudio. Todos los derechos reservados.
package com.tadevstudio.optimizerdecos.core.catalogo

/** HU-04 CA2, CA5, CA6 (RF-20): por qué una app no se puede marcar, o null si se puede. */
fun motivoNoSeleccionable(
    app: AppClasificada,
    modoAvanzado: Boolean,
): String? =
    when {
        app.categoria == Categoria.CRITICO -> NO_CRITICO
        !NOMBRE_VALIDO.matches(app.paquete.paquete) -> "El nombre del paquete tiene caracteres raros: no se toca"
        app.categoria == Categoria.DESCONOCIDO && app.paquete.esSistema && !modoAvanzado -> ACTIVA_MODO_AVANZADO
        else -> null
    }

fun seleccionable(
    app: AppClasificada,
    modoAvanzado: Boolean,
): Boolean = motivoNoSeleccionable(app, modoAvanzado) == null

/** HU-04 CA1: primero lo peligroso, al final lo que no se toca. Dentro de cada grupo, por nombre. */
fun ordenParaMostrar(apps: List<AppClasificada>): List<AppClasificada> =
    apps.sortedWith(compareBy({ ORDEN.indexOf(it.categoria) }, { it.paquete.paquete }))

const val NO_CRITICO = "Crítico: el deco lo necesita para funcionar"
const val ACTIVA_MODO_AVANZADO = "Activá el modo avanzado para seleccionarlo"

/** AGENTS.md: los nombres de paquete se validan antes de armar cualquier comando. */
val NOMBRE_VALIDO = Regex("^[a-zA-Z0-9_.]+$")

private val ORDEN = listOf(Categoria.MALICIOSO, Categoria.PREGUNTAR, Categoria.BLOAT, Categoria.DESCONOCIDO, Categoria.CRITICO)
