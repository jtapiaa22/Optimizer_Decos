// Copyright (c) 2027 TADevStudio. Todos los derechos reservados.
package com.tadevstudio.optimizerdecos.inicio

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.tadevstudio.optimizerdecos.adb.DadbConnector
import com.tadevstudio.optimizerdecos.adb.SocketDescubridor
import com.tadevstudio.optimizerdecos.respaldo.RespaldoArchivos
import kotlinx.coroutines.launch
import java.io.File

class InicioViewModel(
    app: Application,
) : AndroidViewModel(app) {
    val wifi = RedWifi(app).also { it.empezar() }
    val respaldos = RespaldoArchivos(File(app.filesDir, "respaldos"))
    val inicio =
        Inicio(
            SocketDescubridor(),
            DadbConnector(File(app.filesDir, "adb")),
            viewModelScope,
            Recientes(PreferenciasRecientes(app)),
            respaldos,
        )

    init {
        // HU-20 CA6: al perder el Wi‑Fi o pasar a otro (onAvailable del nuevo llega antes que onLost del viejo).
        viewModelScope.launch {
            var anterior: String? = null
            wifi.subred.collect { nueva ->
                if (nueva?.cidr != anterior) inicio.cambioDeRed()
                anterior = nueva?.cidr
            }
        }
    }

    fun buscar() {
        inicio.buscar(wifi.subred.value)
    }

    override fun onCleared() {
        inicio.cerrar()
        wifi.terminar()
    }
}
