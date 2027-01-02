// Copyright (c) 2027 TADevStudio. Todos los derechos reservados.
package com.tadevstudio.optimizerdecos.core.acciones

import com.tadevstudio.optimizerdecos.core.catalogo.AccionSugerida
import com.tadevstudio.optimizerdecos.core.catalogo.AppClasificada
import com.tadevstudio.optimizerdecos.core.catalogo.Categoria
import com.tadevstudio.optimizerdecos.core.catalogo.NOMBRE_VALIDO

/** Contrato §7: solo acciones reversibles (D-02). Cada una sabe sus comandos y su inversa. */
sealed class Accion {
    abstract val paquete: String

    data class Desactivar(
        override val paquete: String,
    ) : Accion()

    data class Reactivar(
        override val paquete: String,
    ) : Accion()

    data class DesinstalarUsuario0(
        override val paquete: String,
    ) : Accion()

    data class Reinstalar(
        override val paquete: String,
    ) : Accion()

    data class Suspender(
        override val paquete: String,
    ) : Accion()

    data class Dessuspender(
        override val paquete: String,
    ) : Accion()
}

/**
 * Un `pm` por comando, nunca encadenados (AGENTS.md). Lanza [IllegalArgumentException] si el nombre del paquete no pasa
 * `^[a-zA-Z0-9_.]+$`: ningún comando se arma con un nombre sin validar.
 */
fun Accion.comandos(): List<String> {
    require(NOMBRE_VALIDO.matches(paquete)) { "Nombre de paquete inválido: $paquete" }
    val p = paquete
    return when (this) {
        is Accion.Desactivar -> listOf("pm disable-user --user 0 $p")
        is Accion.Reactivar -> listOf("pm enable $p")
        is Accion.DesinstalarUsuario0 -> listOf("pm uninstall --user 0 $p")
        is Accion.Reinstalar -> listOf("cmd package install-existing $p")
        is Accion.Suspender -> listOf("pm suspend $p", "cmd appops set $p RUN_ANY_IN_BACKGROUND ignore")
        is Accion.Dessuspender -> listOf("pm unsuspend $p", "cmd appops set $p RUN_ANY_IN_BACKGROUND allow")
    }
}

fun Accion.inversa(): Accion =
    when (this) {
        is Accion.Desactivar -> Accion.Reactivar(paquete)
        is Accion.Reactivar -> Accion.Desactivar(paquete)
        is Accion.DesinstalarUsuario0 -> Accion.Reinstalar(paquete)
        is Accion.Reinstalar -> Accion.DesinstalarUsuario0(paquete)
        is Accion.Suspender -> Accion.Dessuspender(paquete)
        is Accion.Dessuspender -> Accion.Suspender(paquete)
    }

/**
 * HU-05 (D-24): la acción que le toca a una app marcada. La del catálogo; Preguntar y Desconocido se desactivan (lo más suave);
 * un Crítico no tiene acción (igual el [Ejecutor] lo rechaza si llega por otro lado).
 */
fun accionPara(app: AppClasificada): Accion? {
    val p = app.paquete.paquete
    if (app.categoria == Categoria.CRITICO) return null
    return when (app.accion) {
        AccionSugerida.DESINSTALAR_USUARIO0 -> Accion.DesinstalarUsuario0(p)
        AccionSugerida.DESACTIVAR, AccionSugerida.PREGUNTAR, AccionSugerida.NINGUNA -> Accion.Desactivar(p)
    }
}
