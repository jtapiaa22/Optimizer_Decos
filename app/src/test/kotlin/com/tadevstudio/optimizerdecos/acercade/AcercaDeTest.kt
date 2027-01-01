// Copyright (c) 2027 TADevStudio. Todos los derechos reservados.
package com.tadevstudio.optimizerdecos.acercade

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class AcercaDeTest {
    @Test
    fun `HU-19 CA1 el pie de inicio dice la autoria de TADevStudio`() {
        assertEquals("© 2027 TADevStudio", AcercaDe.PIE)
    }

    @Test
    fun `HU-19 CA2 Acerca de muestra la autoria completa`() {
        assertEquals("© 2027 TADevStudio. Todos los derechos reservados.", AcercaDe.AUTORIA)
    }

    @Test
    fun `HU-19 CA2 las licencias cubren cada biblioteca de terceros del APK`() {
        // Grupos de releaseRuntimeClasspath (./gradlew :app:dependencies). Si se agrega una dependencia, este test recuerda acreditarla.
        val grupos =
            mapOf(
                "androidx.*" to "AndroidX",
                "androidx.compose.*" to "Jetpack Compose",
                "org.jetbrains.kotlin" to "Kotlin",
                "org.jetbrains.kotlinx:kotlinx-coroutines" to "kotlinx.coroutines",
                "org.jetbrains.kotlinx:kotlinx-serialization" to "kotlinx.serialization",
                "org.jetbrains:annotations" to "JetBrains Annotations",
                "dev.mobile:dadb" to "dadb",
                "com.squareup.okio" to "Okio",
                "com.google.guava:listenablefuture" to "Guava",
            )
        for ((grupo, nombre) in grupos) {
            assertTrue(AcercaDe.licencias.any { it.biblioteca.startsWith(nombre) }, "falta la licencia de $grupo ($nombre)")
        }
        assertTrue(AcercaDe.licencias.all { it.licencia == AcercaDe.APACHE_2_0 && it.autor.isNotBlank() })
    }
}
