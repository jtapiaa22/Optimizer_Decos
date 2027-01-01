// Copyright (c) 2027 TADevStudio. Todos los derechos reservados.
package com.tadevstudio.optimizerdecos.inicio

import kotlin.test.Test
import kotlin.test.assertEquals

class RecientesTest {
    @Test
    fun `HU-01 CA4 el ultimo va primero, sin repetidos y como maximo 5`() {
        val r = Recientes(AlmacenEnMemoria())
        (1..7).forEach { r.agregar(Reciente("192.168.0.$it", 5555, "Deco $it")) }
        r.agregar(Reciente("192.168.0.5", 5555, "Deco 5"))
        assertEquals(listOf("5", "7", "6", "4", "3"), r.estado.value.map { it.ip.substringAfterLast('.') })
        r.agregar(Reciente("192.168.0.5", 3222, null))
        assertEquals(2, r.estado.value.count { it.ip == "192.168.0.5" }, "otro puerto es otro deco")
    }

    @Test
    fun `HU-01 CA4 lo guardado se vuelve a leer y lo roto se ignora`() {
        val almacen = AlmacenEnMemoria()
        Recientes(almacen).agregar(Reciente("192.168.0.10", 3222, "Nombre\tcon tab"))
        assertEquals(listOf(Reciente("192.168.0.10", 3222, "Nombre con tab")), Recientes(almacen).estado.value)
        almacen.texto = "basura\n192.168.0.9\tno-es-puerto\n192.168.0.10\t5555\t\n"
        assertEquals(listOf(Reciente("192.168.0.10", 5555, null)), Recientes(almacen).estado.value)
    }
}
