// Copyright (c) 2027 TADevStudio. Todos los derechos reservados.
package com.tadevstudio.optimizerdecos.core.descubrimiento

/** Rango a revisar: [cidr] para mostrar y los [hosts] a probar (sin la red, el broadcast ni el propio celular). */
data class Subred(
    val cidr: String,
    val hosts: List<String>,
)

private fun octetos(ip: String): List<Int>? =
    ip
        .split(".")
        .takeIf { it.size == 4 }
        ?.map { it.toIntOrNull()?.takeIf { n -> n in 0..255 } ?: return null }

private fun aNumero(o: List<Int>): Long = o.fold(0L) { acc, n -> (acc shl 8) or n.toLong() }

private fun aTexto(n: Long): String = (3 downTo 0).joinToString(".") { ((n shr (8 * it)) and 0xff).toString() }

/** 10/8, 172.16/12 y 192.168/16 (RNF-18). */
fun esIpPrivada(ip: String): Boolean {
    val (a, b) = octetos(ip) ?: return false
    return a == 10 || (a == 172 && b in 16..31) || (a == 192 && b == 168)
}

/**
 * La red del celular a revisar. Solo redes privadas; si el prefijo es más grande que un /22 se revisa el /24 del celular,
 * y con prefijo mayor a 30 no hay hosts para buscar (null).
 */
fun subred(
    ip: String,
    prefijo: Int,
): Subred? {
    if (!esIpPrivada(ip) || prefijo !in 0..30) return null
    val p = if (prefijo < 22) 24 else prefijo
    val propia = aNumero(octetos(ip)!!)
    val mascara = (0xffffffffL shl (32 - p)) and 0xffffffffL
    val red = propia and mascara
    val broadcast = red or (mascara xor 0xffffffffL)
    val hosts = ((red + 1) until broadcast).filter { it != propia }.map(::aTexto)
    return Subred("${aTexto(red)}/$p", hosts)
}
