// Copyright (c) 2027 TADevStudio. Todos los derechos reservados.
package com.tadevstudio.optimizerdecos.inicio

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.tadevstudio.optimizerdecos.adb.DadbConnector
import com.tadevstudio.optimizerdecos.adb.SocketDescubridor
import kotlinx.coroutines.launch
import java.io.File

class InicioViewModel(
    app: Application,
) : AndroidViewModel(app) {
    val wifi = RedWifi(app).also { it.empezar() }
    val inicio = Inicio(SocketDescubridor(), DadbConnector(File(app.filesDir, "adb")), viewModelScope)

    init {
        viewModelScope.launch { wifi.subred.collect { if (it == null) inicio.sinWifi() } }
    }

    fun buscar() {
        inicio.buscar(wifi.subred.value)
    }

    override fun onCleared() = wifi.terminar()
}
