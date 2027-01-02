// Copyright (c) 2027 TADevStudio. Todos los derechos reservados.
package com.tadevstudio.optimizerdecos

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.tadevstudio.optimizerdecos.acercade.AcercaDe
import com.tadevstudio.optimizerdecos.acercade.PantallaAcercaDe
import com.tadevstudio.optimizerdecos.apps.PantallaApps
import com.tadevstudio.optimizerdecos.inicio.Inicio
import com.tadevstudio.optimizerdecos.inicio.InicioViewModel
import com.tadevstudio.optimizerdecos.inicio.advertenciasFicha
import com.tadevstudio.optimizerdecos.inicio.etiqueta
import com.tadevstudio.optimizerdecos.inicio.lineasFicha
import com.tadevstudio.optimizerdecos.inicio.sePuedeTocar
import com.tadevstudio.optimizerdecos.respaldo.BotonCompartir
import com.tadevstudio.optimizerdecos.respaldo.PantallaRespaldo
import com.tadevstudio.optimizerdecos.respaldo.textoRespaldo

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme(colorScheme = darkColorScheme()) {
                Surface(Modifier.fillMaxSize()) {
                    var acercaDe by rememberSaveable { mutableStateOf(false) }
                    var verRespaldo by rememberSaveable { mutableStateOf(false) }
                    var verApps by rememberSaveable { mutableStateOf(false) }
                    val vm: InicioViewModel = viewModel()
                    val conexion by vm.inicio.estadoConexion.collectAsStateWithLifecycle()
                    val respaldo = conexion.respaldo
                    val escaneo by vm.escaneo.estadoEscaneo.collectAsStateWithLifecycle()
                    val limpieza by vm.limpieza.estadoLimpieza.collectAsStateWithLifecycle()
                    when {
                        acercaDe -> PantallaAcercaDe(alVolver = { acercaDe = false })
                        verRespaldo && respaldo != null ->
                            PantallaRespaldo(respaldo, conexion.respaldoReutilizado, vm.respaldos, alVolver = { verRespaldo = false })
                        verApps && conexion.conectado != null ->
                            PantallaApps(
                                escaneo,
                                limpieza,
                                hayRespaldo = respaldo != null,
                                alEscanear = vm::escanear,
                                alAlternar = vm.escaneo::alternar,
                                alModoAvanzado = vm.escaneo::modoAvanzado,
                                alPreparar = { vm.limpieza.preparar(escaneo.apps.filter { it.paquete.paquete in escaneo.marcados }) },
                                alConfirmar = vm::aplicar,
                                alCancelar = vm.limpieza::cancelar,
                                alVolver = { verApps = false },
                            )
                        else ->
                            PantallaInicio(
                                alAcercaDe = { acercaDe = true },
                                alVerRespaldo = { verRespaldo = true },
                                alEscanear = {
                                    verApps = true
                                    if (escaneo.apps.isEmpty()) vm.escanear()
                                },
                                vm = vm,
                            )
                    }
                }
            }
        }
    }
}

/** Inicio: el deco conectado, los recientes (HU-01), buscar en la red (HU-20) o ingresar IP y puerto. */
@Composable
private fun PantallaInicio(
    alAcercaDe: () -> Unit,
    alVerRespaldo: () -> Unit,
    alEscanear: () -> Unit,
    vm: InicioViewModel,
) {
    val busqueda by vm.inicio.estadoBusqueda.collectAsStateWithLifecycle()
    val conexion by vm.inicio.estadoConexion.collectAsStateWithLifecycle()
    val wifi by vm.wifi.subred.collectAsStateWithLifecycle()
    val recientes by vm.inicio.recientes.estado
        .collectAsStateWithLifecycle()
    var host by rememberSaveable { mutableStateOf("") }
    var puerto by rememberSaveable { mutableStateOf("5555") }

    Column(
        Modifier.fillMaxSize().padding(16.dp).verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("Optimizer Decos", style = MaterialTheme.typography.titleLarge)

        conexion.conectado?.let { deco ->
            ElevatedCard(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(Inicio.textoConectado(deco), style = MaterialTheme.typography.titleMedium)
                    val ficha = conexion.ficha
                    when {
                        ficha != null -> {
                            for (a in advertenciasFicha(ficha)) Text("⚠ $a", color = MaterialTheme.colorScheme.error)
                            for (l in lineasFicha(ficha)) Text(l, style = MaterialTheme.typography.bodySmall)
                        }
                        conexion.avisoFicha != null -> Text(conexion.avisoFicha!!, style = MaterialTheme.typography.bodySmall)
                        else -> Text("Leyendo la ficha del deco…", style = MaterialTheme.typography.bodySmall)
                    }
                    // HU-03: el respaldo se asegura apenas hay ficha.
                    val respaldo = conexion.respaldo
                    when {
                        respaldo != null -> {
                            Text(textoRespaldo(respaldo, conexion.respaldoReutilizado), style = MaterialTheme.typography.bodyMedium)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(onClick = alVerRespaldo) { Text("Ver respaldo") }
                            }
                            BotonCompartir(respaldo, vm.respaldos)
                        }
                        conexion.avisoRespaldo != null -> Text(conexion.avisoRespaldo!!, color = MaterialTheme.colorScheme.error)
                        ficha != null -> Text("Respaldando el deco…", style = MaterialTheme.typography.bodySmall)
                    }
                    // HU-04 (RNF-08): escanear está a un toque de la tarjeta del deco.
                    if (ficha != null) Button(onClick = alEscanear) { Text("Escanear apps") }
                    OutlinedButton(onClick = vm.inicio::desconectar) { Text("Desconectar") }
                }
            }
        }
        if (conexion.texto.isNotEmpty() && conexion.conectado == null) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                if (conexion.ocupado) CircularProgressIndicator(Modifier.size(24.dp))
                Text(conexion.texto)
            }
        }

        if (recientes.isNotEmpty()) {
            Text("Recientes", style = MaterialTheme.typography.titleMedium)
            for (r in recientes) {
                ElevatedCard(
                    onClick = { vm.inicio.tocar(r) },
                    enabled = wifi != null && !conexion.ocupado,
                    modifier = Modifier.fillMaxWidth(),
                ) { Text("${r.nombre ?: "Deco"} · ${r.ip}:${r.puerto}", Modifier.padding(16.dp)) }
            }
        }

        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            // HU-20 CA6: sin Wi‑Fi no se busca.
            Button(enabled = wifi != null && !busqueda.buscando, onClick = vm::buscar) { Text("Buscar decos") }
            if (busqueda.buscando) CircularProgressIndicator(Modifier.size(24.dp))
            busqueda.red?.let { Text("Red $it", style = MaterialTheme.typography.labelMedium) }
        }
        if (wifi == null) {
            Text(Inicio.SIN_WIFI, color = MaterialTheme.colorScheme.error)
        } else {
            busqueda.aviso?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        }
        for (d in busqueda.decos) {
            ElevatedCard(
                onClick = {
                    host = d.ip
                    puerto = d.puerto.toString()
                    vm.inicio.tocar(d)
                },
                enabled = wifi != null && !conexion.ocupado && sePuedeTocar(d),
                modifier = Modifier.fillMaxWidth(),
            ) { Text(etiqueta(d), Modifier.padding(16.dp)) }
        }

        Text("O a mano", style = MaterialTheme.typography.titleMedium)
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
                onValueChange = { puerto = it.filter(Char::isDigit).take(5) },
                label = { Text("Puerto") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.weight(1f),
            )
        }
        OutlinedButton(
            enabled = wifi != null && !conexion.ocupado && host.isNotEmpty() && puerto.isNotEmpty(),
            onClick = { vm.inicio.conectar(host, puerto.toInt()) },
        ) { Text("Conectar") }

        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(AcercaDe.PIE, style = MaterialTheme.typography.labelSmall)
            TextButton(onClick = alAcercaDe) { Text("Acerca de") }
        }
    }
}
