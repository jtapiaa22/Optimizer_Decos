// Copyright (c) 2027 TADevStudio. Todos los derechos reservados.
package com.tadevstudio.optimizerdecos.inicio

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.tadevstudio.optimizerdecos.adb.DadbConnector
import com.tadevstudio.optimizerdecos.adb.SocketDescubridor
import java.io.File

class InicioViewModel(
    app: Application,
) : AndroidViewModel(app) {
    val inicio = Inicio(SocketDescubridor(), DadbConnector(File(app.filesDir, "adb")), viewModelScope)

    fun buscar() {
        inicio.buscar(subredDelCelular(getApplication()))
    }
}
