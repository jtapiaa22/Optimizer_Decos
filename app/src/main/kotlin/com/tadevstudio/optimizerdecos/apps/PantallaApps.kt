// Copyright (c) 2027 TADevStudio. Todos los derechos reservados.
package com.tadevstudio.optimizerdecos.apps

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.tadevstudio.optimizerdecos.core.catalogo.AppClasificada
import com.tadevstudio.optimizerdecos.core.catalogo.Categoria
import com.tadevstudio.optimizerdecos.core.catalogo.motivoNoSeleccionable

/** HU-04: las apps del deco, clasificadas. Arriba lo malicioso, al final lo crítico. */
@Composable
fun PantallaApps(
    estado: EstadoEscaneo,
    limpieza: EstadoLimpieza,
    hayRespaldo: Boolean,
    alEscanear: () -> Unit,
    alAlternar: (String) -> Unit,
    alModoAvanzado: (Boolean) -> Unit,
    alPreparar: () -> Unit,
    alConfirmar: () -> Unit,
    alCancelar: () -> Unit,
    alVolver: () -> Unit,
) {
    BackHandler(onBack = alVolver)
    var confirmar by rememberSaveable { mutableStateOf(false) }
    LazyColumn(Modifier.fillMaxSize().padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 16.dp)) {
                TextButton(onClick = alVolver) { Text("← Volver") }
                Text("Apps del deco", style = MaterialTheme.typography.titleLarge)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Button(
                        onClick = alEscanear,
                        enabled = !estado.escaneando,
                    ) { Text(if (estado.apps.isEmpty()) "Escanear" else "Volver a escanear") }
                    if (estado.escaneando) CircularProgressIndicator(Modifier.size(24.dp))
                    estado.duracionMs?.let { Text(resumenEscaneo(estado.apps.size, it), style = MaterialTheme.typography.labelMedium) }
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Switch(checked = estado.modoAvanzado, onCheckedChange = { if (it) confirmar = true else alModoAvanzado(false) })
                    Text("Modo avanzado", style = MaterialTheme.typography.bodyMedium)
                }
                estado.aviso?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                if (estado.marcados.isNotEmpty()) Text("${estado.marcados.size} marcadas", style = MaterialTheme.typography.labelLarge)
                // HU-05 (HU-03 CA1): sin respaldo no se habilita aplicar.
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Button(
                        onClick = alPreparar,
                        enabled = estado.marcados.isNotEmpty() && hayRespaldo && !limpieza.ejecutando && !estado.escaneando,
                    ) { Text("Aplicar (${estado.marcados.size})") }
                    if (limpieza.ejecutando) CircularProgressIndicator(Modifier.size(24.dp))
                }
                if (!hayRespaldo) Text("Sin respaldo del deco no se puede aplicar nada.", color = MaterialTheme.colorScheme.error)
                for (r in limpieza.resultados) Text(lineaResultado(r), style = MaterialTheme.typography.bodySmall)
                limpieza.aviso?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            }
        }
        var anterior: Categoria? = null
        val filas = estado.apps.map { app -> (app.categoria != anterior).also { anterior = app.categoria } to app }
        items(filas, key = { it.second.paquete.paquete }) { (titulo, app) ->
            Column {
                if (titulo) {
                    Text(
                        nombreCategoria(app.categoria),
                        style = MaterialTheme.typography.titleMedium,
                        color =
                            if (app.categoria ==
                                Categoria.MALICIOSO
                            ) {
                                MaterialTheme.colorScheme.error
                            } else {
                                MaterialTheme.colorScheme.primary
                            },
                        modifier = Modifier.padding(top = 12.dp),
                    )
                }
                FilaApp(app, app.paquete.paquete in estado.marcados, estado.modoAvanzado, alAlternar)
            }
        }
    }
    limpieza.plan?.let { plan ->
        // HU-05 CA1: nada se ejecuta hasta confirmar.
        AlertDialog(
            onDismissRequest = alCancelar,
            title = { Text("Aplicar a ${plan.size} apps") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (a in plan) {
                        Column {
                            Text(a.paquete, style = MaterialTheme.typography.bodyMedium)
                            Text(queHace(a), style = MaterialTheme.typography.bodySmall)
                            Text(comoSeRevierte(a), style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = alConfirmar) { Text("Confirmar") } },
            dismissButton = { TextButton(onClick = alCancelar) { Text("Cancelar") } },
        )
    }
    if (confirmar) {
        AlertDialog(
            onDismissRequest = { confirmar = false },
            title = { Text("Modo avanzado") },
            text = { Text(CONFIRMAR_MODO_AVANZADO) },
            confirmButton = {
                TextButton(onClick = {
                    confirmar = false
                    alModoAvanzado(true)
                }) { Text("Activar") }
            },
            dismissButton = { TextButton(onClick = { confirmar = false }) { Text("Cancelar") } },
        )
    }
}

@Composable
private fun FilaApp(
    app: AppClasificada,
    marcada: Boolean,
    modoAvanzado: Boolean,
    alAlternar: (String) -> Unit,
) {
    val malicioso = app.categoria == Categoria.MALICIOSO
    val color = if (malicioso) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface
    val bloqueo = motivoNoSeleccionable(app, modoAvanzado)
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        // HU-04 CA2 y CA5: sin casilla si no se puede marcar.
        if (bloqueo == null || marcada) Checkbox(checked = marcada, onCheckedChange = { alAlternar(app.paquete.paquete) })
        Column(Modifier.padding(start = if (bloqueo == null || marcada) 0.dp else 12.dp)) {
            Text(app.paquete.paquete, color = color, style = MaterialTheme.typography.bodyMedium)
            app.motivo?.let { Text(it, color = color, style = MaterialTheme.typography.bodySmall) }
            Text(lineaDatos(app.paquete), style = MaterialTheme.typography.labelSmall)
            bloqueo?.let { Text(it, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.outline) }
        }
    }
}
