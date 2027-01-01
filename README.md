# Optimizer Decos

App Android de **TADevStudio** para optimizar decos Android TV (genéricos chinos, Onn, Flow…) desde el celular por ADB:
diagnóstico real, respaldo, limpieza reversible, detección de apps con puertos raros, asistente Claude e instalación de
JGX Launcher y Descargol.

© 2027 TADevStudio. Todos los derechos reservados. Ver [LICENSE](LICENSE).

## Documentos
- [`docs/ERS.md`](docs/ERS.md): requisitos, historias de usuario y backlog.
- [`docs/CONTRATOS.md`](docs/CONTRATOS.md): firmas de los módulos.
- [`docs/DECISIONES.md`](docs/DECISIONES.md): decisiones y retrospectivas.
- [`AGENTS.md`](AGENTS.md): reglas para trabajar con IA en este repo.

## Compilar (PC con Windows)
Requiere Android SDK 35 y un **JDK 21** (el JBR 25 de Android Studio no sirve con Kotlin 2.1). En `local.properties`: `sdk.dir=...`.
```
export JAVA_HOME="/c/Program Files/Eclipse Adoptium/jdk-21.0.12.101-hotspot"
```
```
./gradlew :core:test :adb:test
./gradlew :app:assembleDebug
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

### Release firmado (T-05, D-19)
El release se firma con la clave de TADevStudio si están las variables de usuario `OPTIMIZER_DECOS_KEYSTORE` (ruta del `.jks`)
y `OPTIMIZER_DECOS_KEYSTORE_PASS`. Sin ellas sale `app-release-unsigned.apk`. El keystore nunca va al repo.
```
./gradlew :app:assembleRelease
apksigner verify --print-certs app/build/outputs/apk/release/app-release.apk   # CN=TADevStudio
```
Guardá una copia del `.jks` y de su contraseña fuera de la PC: sin ellos no se puede actualizar la app ya instalada.
La versión firmada y la debug no se pisan: para pasar de una a otra hay que desinstalar.
