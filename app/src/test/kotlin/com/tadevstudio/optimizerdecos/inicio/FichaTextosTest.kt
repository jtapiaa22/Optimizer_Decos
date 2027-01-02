// Copyright (c) 2027 TADevStudio. Todos los derechos reservados.
package com.tadevstudio.optimizerdecos.inicio

import com.tadevstudio.optimizerdecos.core.diagnostico.FichaDeco
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class FichaTextosTest {
    /** La MBOX del fixture sintético (devices/mbox-rk322x): dice 14.0 y 8 GB, es un 7.1 con 1 GB. */
    private val mbox =
        FichaDeco(
            modelo = "MBOX",
            fabricante = "rockchip",
            fingerprint = "rockchip/rk322x_box/rk322x_box:7.1.2/NHG47K",
            sdkReal = 25,
            versionDeclarada = "14.0",
            versionDeclaradaFalsa = true,
            ramRealMb = 1024,
            ramDeclaradaMb = 7983,
            ramFalsa = true,
            abi = "armeabi-v7a",
            resolucion = "1280x720",
            densidad = 160,
            adbSeguro = false,
            launchersHome = emptyList(),
        )
    private val flow =
        mbox.copy(
            modelo = "FlowBox-F1",
            fabricante = "SkyworthDigital",
            sdkReal = 31,
            versionDeclarada = "12",
            versionDeclaradaFalsa = false,
            ramRealMb = 2048,
            ramDeclaradaMb = 1937,
            ramFalsa = false,
            resolucion = "1920x1080",
            densidad = 320,
            adbSeguro = true,
            launchersHome =
                listOf(
                    "com.jgx.launcher/com.jgx.launcher.Launcher",
                    "com.android.tv.settings/com.android.tv.settings.system.FallbackHome",
                ),
        )

    @Test
    fun `HU-02 CA1 dice Android 7-1 SDK 25 y marca la version declarada falsa 14`() {
        assertEquals("Android 7.1 (SDK 25) · versión declarada falsa: 14", lineasFicha(mbox)[1])
        assertEquals("Android 12 (SDK 31) · declara 12", lineasFicha(flow)[1])
    }

    @Test
    fun `HU-02 CA2 la RAM real es 1 GB y se marca la declarada como falsa`() {
        assertEquals("RAM real: 1024 MB · RAM declarada falsa: 7983 MB", lineasFicha(mbox)[2])
        assertEquals("RAM real: 2048 MB · declara 1937 MB", lineasFicha(flow)[2])
    }

    @Test
    fun `HU-02 CA3 con ro-adb-secure distinto de 1 advierte que cualquiera tiene shell`() {
        assertEquals(listOf("Cualquiera en la red tiene shell en este deco"), advertenciasFicha(mbox))
        assertTrue(advertenciasFicha(flow).isEmpty())
        assertEquals("ADB: no pide autorización (ro.adb.secure no es 1)", lineasFicha(mbox)[3])
        assertEquals("ADB: pide autorización (ro.adb.secure=1)", lineasFicha(flow)[3])
    }

    @Test
    fun `HU-02 CA4 la ficha muestra los launchers que responden a HOME`() {
        assertTrue(
            "Launchers (HOME): com.jgx.launcher · de respaldo: FallbackHome" in lineasFicha(flow),
            "FallbackHome no es un launcher más",
        )
        assertTrue("Launchers (HOME): no se pudieron leer" in lineasFicha(mbox))
    }

    @Test
    fun `HU-02 la ficha muestra modelo, ABI y pantalla`() {
        assertEquals("FlowBox-F1 · SkyworthDigital", lineasFicha(flow)[0])
        assertEquals("ABI armeabi-v7a · pantalla 1920x1080 a 320 dpi", lineasFicha(flow)[4])
    }

    @Test
    fun `HU-02 lo que no se pudo leer se dice en vez de mostrar 0`() {
        val sinDatos = flow.copy(sdkReal = 0, versionDeclarada = "", ramRealMb = 0, ramDeclaradaMb = 0)
        assertEquals("Android: no se pudo leer el SDK", lineasFicha(sinDatos)[1])
        assertEquals("RAM real: no se pudo leer · declarada: no se pudo leer", lineasFicha(sinDatos)[2])
        assertTrue(lineasFicha(sinDatos).none { " 0 MB" in it || "SDK 0" in it })
    }
}
