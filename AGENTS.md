# AGENTS.md: Optimizer Decos

App Android (Kotlin + Compose) que optimiza decos Android TV por ADB desde el celular. Fuente de verdad: `docs/ERS.md`
(qué se hace), `docs/CONTRATOS.md` (firmas), `docs/DECISIONES.md` (por qué). Conocimiento de dominio: repo `TvBox_Optimizado`
(`F:\Proyectos E\IPTV\tvbox-launcher`, sobre todo `docs/PROMPT-TVBOX-ANDROID-VIEJO.md` y `devices/*/README.md`).

## Antes de codear
1. Leé la HU y sus CA en `docs/ERS.md` y los contratos que toca.
2. Proponé un plan corto (archivos a tocar, tests a escribir) y **esperá el OK**.
3. Tocá solo los archivos que necesita la HU.
4. **No agregues comportamiento que no esté en ningún RF.** Si se te ocurre una mejora, anotala como propuesta de HU al final
   de tu respuesta; no la programes.

## Stack cerrado
- Kotlin, Jetpack Compose, coroutines, `dadb` (ADB), SDK oficial de Anthropic para Java, kotlinx.serialization, JUnit + kotlin.test.
- **No agregues dependencias** salvo que la tarea lo diga. Actualizar dependencias es una tarea `T-XX` en rama `chore/`.
- No toques `build.gradle.kts`, `libs.versions.toml` ni `gradle/` salvo que la tarea lo pida. Si algo falla por el entorno
  (JDK, SDK, Gradle), frená y explicá la causa; no lo arregles cambiando versiones.

## Estructura
```
core/   Kotlin/JVM puro. Sin android.*. Toda la lógica: diagnostico, respaldo, catalogo, red, riesgo, acciones, asistente (PromptBuilder, sanear), instalador
adb/    Kotlin/JVM. Implementación de AdbConnector/AdbSession con dadb
app/    Android. UI Compose, ViewModels, almacenamiento (Journal, RespaldoStore, API key), ClaudeAsistente
catalogo/catalogo.json   Catálogo versionado (se copia a los assets de app)
fixtures/                Salidas reales de decos (getprop, packages-f, /proc/net/tcp...) para tests
```

## Reglas de seguridad del dominio (no negociables)
- Nunca generar acciones sobre paquetes `CRITICO`. La lista mínima sale del prompt de `TvBox_Optimizado`: `android`,
  `com.android.systemui`, `com.android.settings`, `com.android.tv.settings`, `com.android.providers.*` (salvo calendario/contactos),
  `com.android.shell`, instaladores de paquetes, teclado, servicios de control remoto/Bluetooth, TV/HDMI, `FallbackHome`,
  Play Store/Play Services/GSF. La lista completa es la categoría `CRITICO` de `catalogo/catalogo.json` (criterios en D-13).
- Toda acción: respaldo previo + confirmación + inversa registrada en el journal **antes** de ejecutar.
- Un `pm` por comando, nunca encadenar con `;` o `&&`. Los nombres de paquete se validan con `^[a-zA-Z0-9_.]+$` antes de armar comandos.
- `adb root`, `remount` y `rm` en `/system` **solo** dentro de HU-23 (modo avanzado): respaldo completo antes, rutas exactas
  `/system/app/<X>` o `/system/priv-app/<X>` y `adb unroot` en un `finally`. Nunca `disable-verity`. Fuera de HU-23, nada de root.
- Lo que va a Claude sale solo de `PromptBuilder`. Nunca mandar `ro.serialno`, MAC, SSID, IPs, cuentas ni `settings`.
- La API key nunca se loguea ni se guarda fuera del Keystore.
- No confiar en `ro.build.version.release` ni en `/proc/meminfo`: usar `ro.build.version.sdk`, fingerprint y `/proc/zoneinfo`.

## Código
- Nombres de dominio en español (como en los contratos). Código idiomático de Kotlin.
- La UI no arma comandos de shell: llama a `:core`.

## Tests
- Cada CA tiene su test con el código en el nombre: `` @Test fun `HU-04 CA2 systemui es critico y no seleccionable`() ``.
- Lógica de `:core` probada con `FakeShell` y fixtures reales de `fixtures/`.
- Los fixtures nuevos se capturan con `tools/capturar-fixtures.py` (sanea serie/MAC/IPs/ID del chip y quita las apps de terceros
  que no están en el catálogo) y se revisan **antes de subir la rama**: lo que llega a GitHub queda en el historial aunque se borre.
- En tests, PRs e issues las IPs van como `192.168.0.x` (la convención de los fixtures): nunca las de la red real, el repo es público.
- Si un test lee archivos fuera de `src/` (p. ej. `fixtures/`), declaralos como `inputs` de la tarea `test`: si no, Gradle
  da el test por "al día" y no lo corre (pasó en T-03).
- Lo que solo se verifica en un deco real se anota en el PR (modelo del deco, sin su IP, y resultado). Las pruebas de red se
  hacen también con el Wi‑Fi recién conectado (tabla ARP vacía, D-18).
- Un CA nuevo o un cambio de contrato lleva su issue. Si entra en la misma rama, el PR lo dice y cierra ese issue.

## Comandos
Gradle corre con JDK 21 (`JAVA_HOME` al Temurin 21; el JBR 25 de Android Studio falla con Kotlin 2.1).
```
./gradlew ktlintCheck          # lint/format check
./gradlew ktlintFormat         # formatear
./gradlew :core:test :adb:test # tests JVM
./gradlew :app:testDebugUnitTest
./gradlew :app:lintDebug
./gradlew :app:assembleDebug   # APK
```

## CI manual (obligatorio antes de mergear)
Desde la raíz, en este orden:
```
./gradlew clean
./gradlew ktlintCheck
./gradlew :app:lintDebug
./gradlew :core:test :adb:test :app:testDebugUnitTest
./gradlew :app:assembleDebug
```
Si `ktlintCheck` falla: `./gradlew ktlintFormat`, revisar el diff y commitear solo el formato de archivos de la HU.

## Git
- Rama `feat/HU-XX-nombre`, `chore/T-XX-nombre` o `fix/...`. Nada de commits directos a `main`.
- Commits convencionales en español: `feat(catalogo): clasifica paquetes por prefijo`.
- PR con `Closes #N`, checklist de CA, cómo se probó y el bloque de CI manual.

## Definición de Hecho
CA cumplidos y testeados · CI manual en verde · prueba contra un deco real si la HU toca el deco · autorrevisión en frío hecha
en otra sesión · ERS, contratos y trazabilidad actualizados si cambió algo.
