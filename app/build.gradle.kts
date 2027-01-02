// Copyright (c) 2027 TADevStudio. Todos los derechos reservados.
plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
}

android {
    namespace = "com.tadevstudio.optimizerdecos"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.tadevstudio.optimizerdecos"
        minSdk = 29
        targetSdk = 35
        versionCode = 1
        versionName = "0.1.0"
    }

    // T-05 (D-19): firma de TADevStudio. El keystore y su contraseña viven fuera del repo, en variables de entorno.
    val keystore = System.getenv("OPTIMIZER_DECOS_KEYSTORE")?.let(::file)?.takeIf { it.isFile }
    val claveKeystore = System.getenv("OPTIMIZER_DECOS_KEYSTORE_PASS")
    signingConfigs {
        if (keystore != null && !claveKeystore.isNullOrEmpty()) {
            create("release") {
                storeFile = keystore
                storePassword = claveKeystore
                keyAlias = "tadevstudio"
                keyPassword = claveKeystore
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            // Sin el keystore el release sale sin firmar (nunca con la clave de debug).
            signingConfig = signingConfigs.findByName("release")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    buildFeatures { compose = true }
    packaging { resources.excludes += "/META-INF/{AL2.0,LGPL2.1}" }
    // HU-04 (D-08): la copia del catálogo que viaja en el APK sale siempre de catalogo/catalogo.json.
    sourceSets["main"].assets.srcDir(layout.buildDirectory.dir("generated/catalogo"))
}

val copiarCatalogo =
    tasks.register<Sync>("copiarCatalogo") {
        from(rootProject.file("catalogo/catalogo.json"))
        into(layout.buildDirectory.dir("generated/catalogo"))
    }
tasks.named("preBuild") { dependsOn(copiarCatalogo) }

dependencies {
    implementation(project(":core"))
    implementation(project(":adb"))
    implementation(libs.coroutines.android)
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.material3)
    implementation(libs.compose.tooling.preview)
    debugImplementation(libs.compose.tooling)
    implementation(libs.activity.compose)
    implementation(libs.lifecycle.viewmodel.compose)
    implementation(libs.lifecycle.runtime.compose)
    testImplementation(libs.junit)
    testImplementation(libs.kotlin.test)
}
