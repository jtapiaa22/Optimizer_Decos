// Copyright (c) 2027 TADevStudio. Todos los derechos reservados.
package com.tadevstudio.optimizerdecos

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.tadevstudio.optimizerdecos.adb.ConexionError
import com.tadevstudio.optimizerdecos.adb.DadbConnector
import kotlinx.coroutines.launch
import java.io.File

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val connector = DadbConnector(File(filesDir, "adb"))
        setContent {
            MaterialTheme(colorScheme = darkColorScheme()) {
                Surface(Modifier.fillMaxSize()) { PantallaSpike(connector) }
            }
        }
    }
}

/** T-02 (spike): comprobar que dadb conecta desde el celular a un deco real. Se reemplaza por la pantalla de HU-01. */
@Composable
private fun PantallaSpike(connector: DadbConnector) {
    var host by remember { mutableStateOf("") }
    var puerto by remember { mutableStateOf("5555") }
    var salida by remember { mutableStateOf("") }
    var ocupado by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Optimizer Decos · prueba de conexión", style = MaterialTheme.typography.titleLarge)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = host,
                onValueChange = { host = it.trim() },
                label = { Text("IP del deco") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                modifier = Modifier.weight(2f),
            )
            OutlinedTextField(
                value = puerto,
                onValueChange = { puerto = it.filter(Char::isDigit) },
                label = { Text("Puerto") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.weight(1f),
            )
        }
        Button(
            enabled = !ocupado && host.isNotEmpty() && puerto.isNotEmpty(),
            onClick = {
                ocupado = true
                salida = "Conectando… (si la tele pide autorización, aceptala)"
                scope.launch {
                    val inicio = System.currentTimeMillis()
                    salida =
                        connector.connect(host, puerto.toInt()).fold(
                            onSuccess = { s ->
                                s.use {
                                    val props =
                                        listOf(
                                            "ro.product.model",
                                            "ro.product.manufacturer",
                                            "ro.build.version.sdk",
                                            "ro.build.version.release",
                                            "ro.build.fingerprint",
                                            "ro.adb.secure",
                                        ).map { p -> "$p = ${it.exec("getprop $p").stdout.trim()}" }
                                            .joinToString("\n")
                                    "Conectado en ${System.currentTimeMillis() - inicio} ms\n\n$props"
                                }
                            },
                            onFailure = { e ->
                                when (e) {
                                    ConexionError.PuertoCerrado ->
                                        "Puerto cerrado: activá la depuración ADB o probá otro puerto (5555 / 3222)"
                                    ConexionError.Timeout -> "Sin respuesta del deco"
                                    ConexionError.NoAutorizado -> "Aceptá la autorización en la tele y volvé a intentar"
                                    else -> "Error: ${e.message}"
                                }
                            },
                        )
                    ocupado = false
                }
            },
        ) { Text("Conectar") }
        Text(
            salida,
            fontFamily = FontFamily.Monospace,
            modifier = Modifier.fillMaxWidth().weight(1f).verticalScroll(rememberScrollState()),
        )
        Spacer(Modifier.padding(4.dp))
        Text(stringResource(R.string.copyright), style = MaterialTheme.typography.labelSmall)
    }
}
