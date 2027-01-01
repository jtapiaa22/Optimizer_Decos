// Copyright (c) 2027 TADevStudio. Todos los derechos reservados.
package com.tadevstudio.optimizerdecos.core.shell

import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class FakeShellTest {
    @Test
    fun `T-01 el shell falso devuelve la salida grabada`() =
        runTest {
            val shell = FakeShell(mapOf("getprop ro.build.version.sdk" to FakeShell.ok("25\n")))
            val r = shell.exec("getprop ro.build.version.sdk")
            assertTrue(r.ok)
            assertEquals("25", r.stdout.trim())
        }

    @Test
    fun `T-01 un comando no previsto falla el test`() =
        runTest {
            assertFailsWith<AssertionError> { FakeShell(emptyMap()).exec("pm list packages") }
        }
}
