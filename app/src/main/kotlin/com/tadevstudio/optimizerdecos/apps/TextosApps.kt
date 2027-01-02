// Copyright (c) 2027 TADevStudio. Todos los derechos reservados.
package com.tadevstudio.optimizerdecos.apps

import com.tadevstudio.optimizerdecos.core.acciones.Accion
import com.tadevstudio.optimizerdecos.core.acciones.EntradaJournal
import com.tadevstudio.optimizerdecos.core.acciones.EstadoAccion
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

/** HU-05 CA1 (RNF-08): qué hace la acción y cómo se revierte, en español. */
fun queHace(a: Accion): String =
    when (a) {
        is Accion.Desactivar -> "Desactivar: deja de abrirse y de correr, pero sigue instalada"
        is Accion.DesinstalarUsuario0 -> "Quitar para el usuario: deja de estar, pero el deco guarda la copia"
        is Accion.Suspender -> "Suspender: no puede abrir pantallas y Android le corta los servicios"
        is Accion.Reactivar -> "Reactivar"
        is Accion.Reinstalar -> "Volver a instalar la copia del deco"
        is Accion.Dessuspender -> "Quitar la suspensión"
    }

fun comoSeRevierte(a: Accion): String =
    when (a) {
        is Accion.Desactivar -> "Se revierte reactivándola (pm enable)"
        is Accion.DesinstalarUsuario0 -> "Se revierte reinstalando la copia del deco (cmd package install-existing)"
        is Accion.Suspender -> "Se revierte quitando la suspensión (pm unsuspend)"
        is Accion.Reactivar -> "Se revierte desactivándola"
        is Accion.Reinstalar -> "Se revierte quitándola para el usuario"
        is Accion.Dessuspender -> "Se revierte suspendiéndola"
    }

/** HU-05 CA4: una línea por acción, con OK o el error del deco. */
fun lineaResultado(e: EntradaJournal): String {
    val p = e.accion.paquete
    return when (e.estado) {
        EstadoAccion.PENDIENTE -> "… $p: ${queHace(e.accion).substringBefore(':')}"
        EstadoAccion.OK -> "✓ $p: ${hecho(e.accion)}"
        EstadoAccion.FALLO -> "✗ $p: el deco respondió «${e.salida.lines().firstOrNull { it.isNotBlank() }.orEmpty()}»"
        EstadoAccion.RECHAZADA_PROTEGIDO -> "✗ $p: Paquete protegido, no se tocó"
        EstadoAccion.REEMPLAZADA_POR_SUSPENDER -> "! $p: el firmware la protege (whitelist); se suspende en su lugar"
    }
}

private fun hecho(a: Accion) =
    when (a) {
        is Accion.Desactivar -> "desactivada"
        is Accion.DesinstalarUsuario0 -> "quitada para el usuario"
        is Accion.Suspender -> "suspendida y sin servicios en segundo plano"
        is Accion.Reactivar -> "reactivada"
        is Accion.Reinstalar -> "reinstalada"
        is Accion.Dessuspender -> "sin suspensión"
    }
