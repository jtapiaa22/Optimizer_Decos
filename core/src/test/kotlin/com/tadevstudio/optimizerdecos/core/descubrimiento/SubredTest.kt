// Copyright (c) 2027 TADevStudio. Todos los derechos reservados.
package com.tadevstudio.optimizerdecos.core.descubrimiento

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SubredTest {
    @Test
    fun `HU-20 CA5 solo redes privadas`() {
        listOf("10.0.0.5", "172.16.1.1", "172.31.255.254", "192.168.4.26").forEach { assertTrue(esIpPrivada(it), it) }
        listOf("8.8.8.8", "172.15.0.1", "172.32.0.1", "192.169.0.1", "100.64.0.1", "127.0.0.1", "192.168.1", "300.1.1.1", "")
            .forEach { assertFalse(esIpPrivada(it), it) }
        assertNull(subred("8.8.8.8", 24))
        assertNull(subred("100.70.3.4", 24), "CGNAT de la operadora no es la red de la casa")
    }

    @Test
    fun `HU-20 CA5 un 24 revisa 253 equipos sin el celular`() {
        val s = assertNotNull(subred("192.168.4.26", 24))
        assertEquals("192.168.4.0/24", s.cidr)
        assertEquals(253, s.hosts.size)
        assertEquals("192.168.4.1", s.hosts.first())
        assertEquals("192.168.4.254", s.hosts.last())
        assertFalse("192.168.4.26" in s.hosts)
    }

    @Test
    fun `HU-20 CA5 una red mas grande que un 22 se reduce al 24 del celular`() {
        val s = assertNotNull(subred("10.1.2.3", 8))
        assertEquals("10.1.2.0/24", s.cidr)
        assertTrue(s.hosts.all { it.startsWith("10.1.2.") })
        val grande = assertNotNull(subred("192.168.5.10", 22))
        assertEquals("192.168.4.0/22", grande.cidr)
        assertEquals(1021, grande.hosts.size)
        assertTrue(grande.hosts.all(::esIpPrivada))
    }

    @Test
    fun `HU-20 CA5 sin hosts para buscar no hay subred`() {
        assertNull(subred("192.168.4.26", 31))
        assertNull(subred("192.168.4.26", 32))
        assertEquals(listOf("192.168.4.25"), subred("192.168.4.26", 30)?.hosts)
    }
}
