// Copyright (c) 2027 TADevStudio. Todos los derechos reservados.
package com.tadevstudio.optimizerdecos.respaldo

import com.tadevstudio.optimizerdecos.core.respaldo.Respaldo
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private val FECHA = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm")

/** HU-03: "Respaldo del 01/01/2027 10:32", y si es de una conexión anterior, "(de una conexión anterior)". */
fun textoRespaldo(
    r: Respaldo,
    reutilizado: Boolean,
    zona: ZoneId = ZoneId.systemDefault(),
): String = "Respaldo del ${FECHA.format(r.fecha.atZone(zona))}" + if (reutilizado) " (de una conexión anterior)" else ""

/** El respaldo tiene la serie y los ajustes del deco: se avisa antes de compartirlo. */
const val AVISO_COMPARTIR = "Tiene la serie y los ajustes del deco: compartilo solo con quien corresponda."

fun tamano(texto: String): String {
    val bytes = texto.toByteArray().size
    return if (bytes < 1024) "$bytes B" else "${(bytes + 512) / 1024} KB"
}
