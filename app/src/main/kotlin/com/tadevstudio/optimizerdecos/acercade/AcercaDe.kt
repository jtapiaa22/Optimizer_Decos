// Copyright (c) 2027 TADevStudio. Todos los derechos reservados.
package com.tadevstudio.optimizerdecos.acercade

/** Una biblioteca de terceros que va dentro de la app. */
data class Licencia(
    val biblioteca: String,
    val autor: String,
    val licencia: String,
)

/** HU-19 (RF-18): autoría y licencias. Sin Android, para poder probarlo. */
object AcercaDe {
    /** CA1: el pie de la pantalla de inicio. */
    const val PIE = "© 2027 TADevStudio"

    /** CA2: la autoría completa en "Acerca de". */
    const val AUTORIA = "© 2027 TADevStudio. Todos los derechos reservados."

    const val APACHE_2_0 = "Apache License 2.0"

    /** Lo que entra en el APK (releaseRuntimeClasspath). Todas son Apache 2.0; su texto está en res/raw/apache_2_0.txt. */
    val licencias =
        listOf(
            Licencia("AndroidX (Activity, Lifecycle, Core, Annotation, Collection y demás)", "The Android Open Source Project", APACHE_2_0),
            Licencia("Jetpack Compose (UI, Foundation, Material 3, Runtime)", "The Android Open Source Project", APACHE_2_0),
            Licencia("Kotlin (biblioteca estándar)", "JetBrains s.r.o.", APACHE_2_0),
            Licencia("kotlinx.coroutines", "JetBrains s.r.o.", APACHE_2_0),
            Licencia("kotlinx.serialization", "JetBrains s.r.o.", APACHE_2_0),
            Licencia("JetBrains Annotations", "JetBrains s.r.o.", APACHE_2_0),
            Licencia("dadb", "mobile.dev", APACHE_2_0),
            Licencia("Okio", "Square, Inc.", APACHE_2_0),
            Licencia("Guava ListenableFuture", "The Guava Authors", APACHE_2_0),
        )
}
