// Copyright (c) 2027 TADevStudio. Todos los derechos reservados.
package com.tadevstudio.optimizerdecos.inicio

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.tadevstudio.optimizerdecos.adb.DadbConnector
import com.tadevstudio.optimizerdecos.adb.SocketDescubridor
import com.tadevstudio.optimizerdecos.apps.Escaneo
import com.tadevstudio.optimizerdecos.apps.Limpieza
import com.tadevstudio.optimizerdecos.core.acciones.Ejecutor
import com.tadevstudio.optimizerdecos.core.catalogo.Catalogo
import com.tadevstudio.optimizerdecos.journal.JournalArchivo
import com.tadevstudio.optimizerdecos.respaldo.RespaldoArchivos
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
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

    /** HU-04: el catálogo que viaja en el APK (assets/catalogo.json), leído una sola vez. */
    private var catalogo: Catalogo? = null

    private suspend fun catalogo(): Catalogo =
        catalogo ?: withContext(Dispatchers.IO) {
            getApplication<Application>().assets.open("catalogo.json").use { Catalogo.desdeJson(it.reader().readText()) }
        }.also { catalogo = it }

    val escaneo = Escaneo(viewModelScope, catalogo = ::catalogo)

    /** HU-05: el journal vive en el celular, fuera del respaldo de Google (allowBackup=false). */
    private val journal = JournalArchivo(File(app.filesDir, "journal.jsonl"))
    val limpieza = Limpieza(viewModelScope, ejecutor = { Ejecutor(catalogo(), journal, respaldos) })

    init {
        // HU-04: el escaneo y el modo avanzado son del deco conectado; al desconectar o cambiar de deco se borran (D-23).
        viewModelScope.launch {
            inicio.estadoConexion
                .map {
                    it.conectado?.let { d ->
                        "${d.host}:${d.puerto}"
                    }
                }.distinctUntilChanged()
                .collect {
                    escaneo.limpiar()
                    limpieza.limpiar()
                }
        }
        // HU-20 CA6: al perder el Wi‑Fi o pasar a otro (onAvailable del nuevo llega antes que onLost del viejo).
        viewModelScope.launch {
            var anterior: String? = null
            wifi.subred.collect { nueva ->
                if (nueva?.cidr != anterior) inicio.cambioDeRed()
                anterior = nueva?.cidr
            }
        }
    }

    fun escanear() {
        inicio.sesionAbierta()?.let(escaneo::escanear)
    }

    /** HU-05: el técnico confirmó el resumen. Al terminar se vuelve a escanear: la lista muestra lo que dice el deco (CA2). */
    fun aplicar() {
        val shell = inicio.sesionAbierta() ?: return
        val ficha = inicio.estadoConexion.value.ficha ?: return
        limpieza.confirmar(shell, ficha, alTerminar = ::escanear)
    }

    fun buscar() {
        inicio.buscar(wifi.subred.value)
    }

    override fun onCleared() {
        inicio.cerrar()
        wifi.terminar()
    }
}
