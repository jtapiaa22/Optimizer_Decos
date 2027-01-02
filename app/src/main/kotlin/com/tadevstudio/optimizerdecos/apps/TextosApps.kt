// Copyright (c) 2027 TADevStudio. Todos los derechos reservados.
package com.tadevstudio.optimizerdecos.apps

import com.tadevstudio.optimizerdecos.core.catalogo.Categoria
import com.tadevstudio.optimizerdecos.core.catalogo.PaqueteInstalado

fun nombreCategoria(c: Categoria): String =
    when (c) {
        Categoria.MALICIOSO -> "Malicioso"
        Categoria.PREGUNTAR -> "Preguntar al cliente"
        Categoria.BLOAT -> "Bloat"
        Categoria.DESCONOCIDO -> "Desconocido"
        Categoria.CRITICO -> "Crítico"
    }

/** HU-04 CA3: sistema o usuario, versión e instalado por. */
fun lineaDatos(p: PaqueteInstalado): String =
    listOfNotNull(
        when {
            p.actualizadoEnData -> "sistema (actualizada)"
            p.esSistema -> "sistema"
            else -> "usuario"
        },
        "versión ${p.versionName ?: "?"}",
        p.instaladoPor?.let { "instalado por $it" },
        "desactivada".takeUnless { p.habilitado },
    ).joinToString(" · ")

/** HU-04 CA4: "55 apps en 4,2 s". */
fun resumenEscaneo(
    cantidad: Int,
    duracionMs: Long,
): String = "$cantidad apps en ${"%.1f".format(java.util.Locale.forLanguageTag("es-AR"), duracionMs / 1000.0)} s"

const val CONFIRMAR_MODO_AVANZADO =
    "El modo avanzado deja marcar apps de sistema que no están en el catálogo. Si desactivás una que el deco necesita, " +
        "puede dejar de funcionar hasta que la reactives. ¿Activarlo?"
