// Copyright (c) 2027 TADevStudio. Todos los derechos reservados.
package com.tadevstudio.optimizerdecos.core.diagnostico

import com.tadevstudio.optimizerdecos.core.fixtures.Fixtures
import com.tadevstudio.optimizerdecos.core.shell.FakeShell
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals

class IdentidadTest {
    /** Lo que devuelve `getprop <clave>` en el deco: el valor de esa línea del `getprop` completo del fixture. */
    private fun shellDe(caja: String): FakeShell {
        val props =
            Regex("""^\[([^\]]+)\]: \[(.*)\]$""", RegexOption.MULTILINE)
                .findAll(Fixtures.texto(caja, "getprop.txt"))
                .associate { it.groupValues[1] to it.groupValues[2] }
        return FakeShell(
            listOf("ro.product.model", "ro.product.manufacturer").associate { "getprop $it" to FakeShell.ok(props[it].orEmpty() + "\n") },
        )
    }

    @Test
    fun `HU-01 CA1 el modelo y el fabricante salen del getprop real`() =
        runBlocking {
            assertEquals(IdentidadDeco("TB009KA", "Hivendor"), Diagnostico.leerIdentidad(shellDe("tb009ka-hisilicon")))
            assertEquals(IdentidadDeco("TB009KA", "Hisilicon"), Diagnostico.leerIdentidad(shellDe("d9pro-hisilicon")))
        }

    @Test
    fun `HU-01 CA1 sin modelo se muestra Deco`() =
        runBlocking {
            val vacio =
                FakeShell(
                    mapOf(
                        "getprop ro.product.model" to FakeShell.ok("\n"),
                        "getprop ro.product.manufacturer" to FakeShell.ok(""),
                    ),
                )
            assertEquals(IdentidadDeco("Deco", ""), Diagnostico.leerIdentidad(vacio))
        }
}
