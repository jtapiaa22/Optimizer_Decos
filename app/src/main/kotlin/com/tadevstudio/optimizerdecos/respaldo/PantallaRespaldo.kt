// Copyright (c) 2027 TADevStudio. Todos los derechos reservados.
package com.tadevstudio.optimizerdecos.respaldo

import android.content.Context
import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import com.tadevstudio.optimizerdecos.core.respaldo.Respaldo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/** HU-03 CA3: ver los archivos del respaldo, uno por vez. */
@Composable
fun PantallaRespaldo(
    respaldo: Respaldo,
    reutilizado: Boolean,
    store: RespaldoArchivos,
    alVolver: () -> Unit,
) {
    BackHandler(onBack = alVolver)
    var abierto by rememberSaveable { mutableStateOf<String?>(null) }
    Column(
        Modifier.fillMaxSize().padding(16.dp).verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        TextButton(onClick = alVolver) { Text("← Volver") }
        Text(textoRespaldo(respaldo, reutilizado), style = MaterialTheme.typography.titleMedium)
        Text("Fingerprint: ${respaldo.fingerprint}", style = MaterialTheme.typography.bodySmall)
        BotonCompartir(respaldo, store)
        for ((nombre, texto) in respaldo.archivos) {
            ElevatedCard(Modifier.fillMaxWidth()) {
                Column(Modifier.clickable { abierto = if (abierto == nombre) null else nombre }.padding(12.dp)) {
                    Text("$nombre · ${tamano(texto)}", style = MaterialTheme.typography.titleSmall)
                    if (abierto == nombre) {
                        Text(
                            texto.ifEmpty { "(vacío)" },
                            Modifier.horizontalScroll(rememberScrollState()).padding(top = 8.dp),
                            style = MaterialTheme.typography.bodySmall,
                            fontFamily = FontFamily.Monospace,
                            softWrap = false,
                        )
                    }
                }
            }
        }
    }
}

/** HU-03 CA3: arma el .zip y abre el menú de compartir de Android. */
@Composable
fun BotonCompartir(
    respaldo: Respaldo,
    store: RespaldoArchivos,
) {
    val contexto = LocalContext.current
    val scope = rememberCoroutineScope()
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = {
                scope.launch {
                    val zip = withContext(Dispatchers.IO) { store.zip(respaldo, File(contexto.cacheDir, "compartir")) }
                    compartir(contexto, zip)
                }
            }) { Text("Compartir") }
        }
        Text(AVISO_COMPARTIR, style = MaterialTheme.typography.labelSmall)
    }
}

private fun compartir(
    contexto: Context,
    zip: File,
) {
    val uri = FileProvider.getUriForFile(contexto, "${contexto.packageName}.archivos", zip)
    val envio =
        Intent(Intent.ACTION_SEND)
            .setType("application/zip")
            .putExtra(Intent.EXTRA_STREAM, uri)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    contexto.startActivity(Intent.createChooser(envio, "Compartir el respaldo"))
}
