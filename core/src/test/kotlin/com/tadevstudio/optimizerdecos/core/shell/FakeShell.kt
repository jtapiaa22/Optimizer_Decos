// Copyright (c) 2027 TADevStudio. Todos los derechos reservados.
package com.tadevstudio.optimizerdecos.core.shell

/** Shell falso para tests: responde con salidas grabadas de decos reales. Un comando no previsto falla el test. */
class FakeShell(
    private val respuestas: Map<String, ShellResult>,
) : DeviceShell {
    val ejecutados = mutableListOf<String>()

    override suspend fun exec(
        cmd: String,
        timeoutMs: Long,
    ): ShellResult {
        ejecutados += cmd
        return respuestas[cmd] ?: throw AssertionError("Comando no previsto en el test: $cmd")
    }

    companion object {
        fun ok(stdout: String) = ShellResult(0, stdout, "")
    }
}
