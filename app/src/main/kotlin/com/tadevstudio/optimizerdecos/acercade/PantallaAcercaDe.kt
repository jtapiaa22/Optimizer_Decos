// Copyright (c) 2027 TADevStudio. Todos los derechos reservados.
package com.tadevstudio.optimizerdecos.acercade

import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.tadevstudio.optimizerdecos.R

/** HU-19 CA2: nombre, versión, autoría y licencias de terceros. */
@Composable
fun PantallaAcercaDe(alVolver: () -> Unit) {
    val context = LocalContext.current
    var verLicencia by rememberSaveable { mutableStateOf(false) }
    BackHandler { if (verLicencia) verLicencia = false else alVolver() }

    Column(
        Modifier.fillMaxSize().padding(16.dp).verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        TextButton(onClick = { if (verLicencia) verLicencia = false else alVolver() }) { Text("← Volver") }
        if (verLicencia) {
            val texto =
                remember {
                    context.resources
                        .openRawResource(R.raw.apache_2_0)
                        .bufferedReader()
                        .use { it.readText() }
                }
            Text(texto, style = MaterialTheme.typography.bodySmall)
            return@Column
        }
        Text(stringResource(R.string.app_name), style = MaterialTheme.typography.headlineSmall)
        Text("Versión ${version(context)}")
        Text(AcercaDe.AUTORIA)
        Text("Licencias de terceros", style = MaterialTheme.typography.titleMedium)
        for (l in AcercaDe.licencias) {
            Column {
                Text(l.biblioteca, style = MaterialTheme.typography.bodyMedium)
                Text("${l.autor} · ${l.licencia}", style = MaterialTheme.typography.bodySmall)
            }
        }
        OutlinedButton(onClick = { verLicencia = true }) { Text("Ver licencia Apache 2.0") }
    }
}

private fun version(context: Context): String = context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: "?"
