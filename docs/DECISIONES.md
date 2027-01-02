# Decisiones

Formato: D-XX · decisión · por qué · qué se descartó.

**D-01 · El celular hace de cliente ADB por Wi‑Fi** (2027-01-01)
Por qué: es el mismo flujo que ya funciona desde la PC en todas las cajas documentadas, no instala nada en el deco y puede hacer
`pm disable-user`, `uninstall --user 0`, leer `/proc/net/tcp`. Descartado: app instalada en el deco (sin root no puede desinstalar
apps de sistema) y solo PC (no cumple "sin PC").

**D-02 · Solo acciones reversibles en el MVP** (2027-01-01)
Por qué: la app la van a usar otros técnicos; todo tiene que poder deshacerse desde el celular. Descartado por ahora: borrar de
`/system` con `adb root` (más potente, pero irreversible sin respaldo del firmware y solo anda en algunos userdebug).
Consecuencia conocida: agentes que se reinstalan (sysplugin, hiRMService) pueden volver; se documenta en el motivo del catálogo.
**Revisada por D-15:** contra los agentes de `/system` lo reversible no alcanza.

**D-03 · Claude recomienda, nunca ejecuta** (2027-01-01)
Por qué: un error de la IA en un deco ajeno no se puede permitir. Sus respuestas pasan por `sanear()` (descarta críticos) y solo
preseleccionan. Descartado: modo automático.

**D-04 · Cada técnico usa su propia API key** (2027-01-01)
Por qué: sin servidor propio ni costos centralizados. Se guarda cifrada con Android Keystore. Descartado: backend propio con una key.

**D-05 · Modelo `claude-opus-5-5` con salida estructurada** (2027-01-01)
Por qué: es el modelo por defecto actual ($4 / $20 por millón de tokens de entrada/salida). Un análisis de ~300 paquetes ronda los 15k tokens de entrada
y unos pocos miles de salida: ≈ US$ 0,10–0,25. Salida JSON con `output_config.format`, `fallbacks: "default"` ante rechazos.
Si el costo molesta, se evalúa Sonnet 5.5 como decisión aparte, midiendo calidad.

**D-06 · Kotlin + Compose, Gradle multimódulo `:core` / `:adb` / `:app`** (2027-01-01)
Por qué: Descargol e IPTV JGX ya están en Kotlin; `:core` y `:adb` son JVM puros, así que se testean en la PC y servirían para una
versión PC con Compose Multiplatform. Descartado: Flutter/RN (el ADB igual sería nativo), Views clásicas (más lento de armar).

**D-07 · ADB con `dadb` 2.0.0** (2027-01-01, **confirmado en T-02**)
Por qué: cliente ADB en Kotlin puro, conecta por TCP con clave RSA e instala APKs. Riesgo: que falle en algún deco; se valida con
el spike contra un deco real desde el S9 antes de construir encima. Alternativa si falla: `libadb-android`.

**D-08 · Catálogo = JSON en el repo + copia incluida en la app** (2027-01-01)
Por qué: cuando aparece un paquete nuevo en una caja, se agrega al JSON y les llega a todos los técnicos sin sacar versión.

**D-09 · Celular mínimo Android 10 (API 29)** (2027-01-01)
Por qué: el equipo de pruebas es un Samsung S9 (Snapdragon) y simplifica almacenamiento y Keystore.

**D-10 · Build y pruebas en la PC del autor** (2027-01-01)
Por qué: decisión del autor. El celular se usa para probar la app contra los decos. Si más adelante se quiere desarrollar solo
desde el celular, se agrega GitHub Actions como tarea aparte.

**D-11 · Toolchain: AGP 8.13.2, Kotlin 2.1.21, Gradle 8.13, compileSdk 35, JDK 21** (2027-01-01)
Por qué: es la que ya funciona en IPTV JGX. Android Studio trae JBR 25, que Kotlin 2.1 no reconoce: Gradle se corre con
`JAVA_HOME` apuntando al Temurin 21. Subir Kotlin/AGP es una tarea `chore` aparte.

**Resultado T-02 (2027-01-01):** desde el Samsung S9 (Android 10) con dadb, conexión a la TB009KA (HiSilicon, puerto 3222,
`ro.adb.secure` vacío) en 2,4 s; `getprop` OK. Falta probar un deco con `ro.adb.secure=1` (aviso de autorización), p. ej. Flow.

**D-12 · Descubrir decos con el saludo ADB, como ScrcspyJGX** (2027-01-01)
Por qué: la técnica de `ScrcspyJGX` (probar puertos habituales y mandar `CNXN`) encuentra los TV box con `adb tcpip` clásico, que no
se anuncian por mDNS, y el deco devuelve su modelo en el saludo. Verificado: la TB009KA contestó
`device::ro.product.name=TB009KA;ro.product.model=TB009KA;...` en el 3222. Se porta a Kotlin puro en `:core`.
Descartado por ahora: mDNS (`_adb-tls-connect._tcp`, solo Android 11+ con depuración inalámbrica; queda como Could) y barrer los
65535 puertos de un equipo ("Buscar puerto" de ScrcspyJGX; Could si aparece un deco con puerto raro).

**D-13 · Criterios del catálogo semilla** (2027-01-01, T-04; corregido tras la revisión del PR #2)
- **Si algo es Won't o el prompt dice "nunca desactives", es CRITICO** (no se puede ofrecer): Play Store, Play Services, GSF,
  núcleo del sistema, teclado, Bluetooth, entradas, proveedores (`com.android.providers.*`, salvo calendario).
- **CRITICO tiene dos sentidos a propósito:** "si lo tocás se rompe el sistema" y "app que instala la optimización" (JGX Launcher,
  IPTV JGX, Descargol `com.jgx.downloader`, Downloader 1.5.1, TizenTube). En los dos casos el `Ejecutor` rechaza la acción, que es
  lo que se busca. El `motivo` dice cuál de los dos es.
- **PREGUNTAR** para lo que depende del cliente: voz, actualizaciones (Adups, Flow, Skyworth), TalkBack, apps de pendrives, cast,
  navegadores, YouTube, y **la gestión remota y el aprovisionamiento de Flow** (TR-069/369, provisioncheck, XMPP), porque un cliente
  que paga el servicio lo necesita y el equipo es del operador.
- `com.hivendor.android.hiRMService` va en PREGUNTAR, no en MALICIOSO: en la segunda D9 PRO reinstaló sysplugin/tvh, pero en la
  TB009KA se dejó activo a propósito y la caja anda bien (captura del 2027-01-01: sigue en `enabled_accessibility_services`).
- Los de Flow con whitelist: el `Ejecutor` detecta "is in whitelist" y pasa a suspender (§7).
- Exacto gana sobre prefijo: `com.android.providers.calendar` (BLOAT) le gana a `com.android.providers.*` (CRITICO).
- El fabricante usa nombres distintos según la caja (`com.hivendor.*` en la TB009KA, `com.hisilicon.*` en la D9 PRO): se cargan los dos.
- Un test recorre los fixtures y falla si un paquete de `/system` queda DESCONOCIDO: cada caja nueva capturada obliga a clasificarlo.

**D-14 · Herramientas de desarrollo en Python** (2027-01-01, T-03)
`tools/capturar-fixtures.py` está en Python, fuera del stack de la app: es una herramienta de la PC para capturar y sanear
fixtures, no se empaqueta ni la usa Gradle. Se corre con `python -I`. Descartado: hacerla en Kotlin (más lenta de iterar para
un script de texto).

**D-15 · Agentes persistentes: sin root en el MVP, root en modo avanzado** (2027-01-01; revisa D-02)
Por qué: lo documentado en las cajas muestra que desactivar no alcanza. La D9 PRO reactivaba el launcher de fábrica, `hiRMService`
volvía a poner sysplugin/tvh y una actualización viva en `/data/app` reinstala todo al arrancar. Decisión del autor: "por más
peligroso que sea, hay que saber atacarlos". Entra al MVP lo que no necesita root (HU-21 reiniciar y ver qué volvió, HU-22 orden
documentado + accesibilidad + `/data/app`). Borrar de `/system` pasa de Won't a Should (HU-23): solo en modo avanzado, con
respaldo completo en el celular y `adb unroot` garantizado. Sigue siendo Won't `disable-verity`: toca el arranque y una caja
puede no volver a encender.
- **Paquetes Desconocidos:** los de `/system` no se pueden seleccionar salvo en modo avanzado; los instalados por el usuario sí
  (HU-04 CA5-6). Por qué: los agentes viven en `/system` con nombres nuevos y hay que poder atacarlos, pero sin que un técnico
  apague por error un servicio del sistema que el catálogo todavía no conoce.

**D-16 · Búsqueda de decos: todos los puertos en todos los equipos, 256 sockets** (2027-01-01, HU-20)
Por qué: la primera versión probaba el resto de los puertos solo en los equipos que contestaban el 5555 (aunque fuera
rechazando), para no esperar 14 timeouts por cada IP vacía. Contra la red real no encontró la TB009KA: el deco **descarta en
silencio** los puertos cerrados (5555 y 80 dan timeout) y solo contesta en el 3222, así que "no contestó" no quiere decir "no hay
nadie". Probando todo en todos, con 128 sockets un /24 tardó 18,4 s (RNF-18 pide ≤ 15 s); con 256, como ScrcspyJGX, 9,1 s
(PC en la misma red, 2027-01-01). Descartado: hacer ping (`isReachable` no es confiable sin root en Android) o leer la tabla ARP
(Android 10+ la bloquea a las apps).

**D-17 · Solo Wi‑Fi: sin Wi‑Fi no se busca ni se conecta, y todo sale por el Wi‑Fi** (2027-01-01, revisión de HU-20)
Por qué: sin Wi‑Fi el celular no está en la red del deco, así que no hay dónde buscar (pedido del autor: "que no pueda buscar si
no está conectado a un Wi‑Fi"); conectar a mano tampoco tiene sentido, así que "Conectar" también se deshabilita. Y la revisión en
frío encontró que, con un Wi‑Fi sin internet, Android deja los datos móviles como red activa y un `Socket()` sin atar sale por ahí.
La app escucha solo redes Wi‑Fi (`NetworkCallback`) y ata el proceso entero a la red Wi‑Fi (`bindProcessToNetwork`): cubre la
búsqueda y dadb sin cambiar contratos. **Al perder el Wi‑Fi el proceso sigue atado a esa red caída**, así los sockets fallan en
vez de salir por los datos (segunda revisión: con `bindProcessToNetwork(null)` una búsqueda a mitad seguía por los datos); además
se cancela la búsqueda. Descartado: pasar una `SocketFactory` a cada socket: `Dadb.create` no la acepta y abre sus propios `Socket`
(revisado en el jar de dadb 2.0.0). **Pendiente:** con el proceso atado, lo que necesita internet falla si el Wi‑Fi no tiene:
Claude (HU-09/HU-10) y las descargas de GitHub (HU-12 launcher, HU-13 Descargol, HU-14 catálogo). Antes de esas HU hace falta sacar
el manejo de la red de la pantalla (issue #38, T-07) y atar solo los sockets del deco.

**D-18 · ARP frío: calentar la tabla sin ráfaga y repasar el 5555 y el 3222** (2027-01-01, revisión de HU-20)
Por qué: en el S9, con el Wi‑Fi recién conectado, la búsqueda no encontraba la TB009KA aunque desde la consola del celular el 3222
contestaba y conectar a mano andaba. Al terminar, la tabla de vecinos tenía 168 IPs en FAILED, 42 en INCOMPLETE y el deco ya
alcanzable. Con la tabla ARP vacía, cada puerto manda una ráfaga de ~250 pedidos ARP y en la ráfaga se pierde el del deco; con la
tabla caliente andaba, por eso no salió en las primeras pruebas. Lo que se probó:
1. Pausa de 1,5 s después del 5555: siguió fallando 3 de 3.
2. Repaso final del 5555 y el 3222: 3 de 3 con la app recién abierta, pero falló 1 de 1 buscando apenas volvía el Wi‑Fi.
3. **Calentar el ARP** (lo que quedó, junto con el repaso): un datagrama UDP al puerto 9 de cada IP, de a uno cada 4 ms, y 500 ms
   de espera. El deco contesta el ARP aunque no escuche en ese puerto y queda en la tabla; después las ráfagas de las IPs vacías
   no lo afectan. Buscando apenas vuelve el Wi‑Fi: 4 de 4, ~11,4 s (no sube el total: con la tabla cargada, las IPs vacías fallan
   enseguida en vez de esperar 600 ms).
Descartado: subir el timeout de conexión (un /24 pasaría los 20 s) y leer la tabla ARP (Android 10+ no la deja leer a las apps).

**D-19 · Firma propia de TADevStudio, con el keystore y la contraseña fuera del repo** (2027-01-01, T-05)
Por qué: el APK que se instala en los celulares de los técnicos tiene que salir siempre con la misma firma, o Android no deja
actualizarlo. Keystore PKCS12, RSA 4096, 30 años, alias `tadevstudio`, `CN=TADevStudio`. Vive en `D:\claves\optimizer-decos\`
y Gradle lo toma de las variables de usuario `OPTIMIZER_DECOS_KEYSTORE` (ruta) y `OPTIMIZER_DECOS_KEYSTORE_PASS` (contraseña,
generada al azar y nunca impresa). Sin esas variables el release sale **sin firmar**, nunca con la clave de debug. **Si se pierde
el keystore o la contraseña, no se puede publicar una actualización**: el autor guarda una copia de los dos fuera de la PC.
Huella SHA-256 del certificado: `30d457225a7e773e6c00e395043fed5944e2ad204defa0b7296554e9ea7243a0`.
Descartado: `keystore.properties` en la raíz (contraseña en texto plano junto al código) y firmar el release con la clave de debug
(lo que había desde T-01).

**D-21 · Los fixtures no llevan las apps del cliente** (2027-01-01, T-08, revisión del #47)
Por qué: la primera captura del FlowBox-F1 subió al repo público las 16 apps de terceros del deco (un visor de cámaras, IPTV, un
paquete con un código de revendedor). RNF-04 las trata como inventario técnico, pero dicen qué usa la casa del cliente y no sirven
para ningún test. `tools/capturar-fixtures.py` saca de todos los archivos las apps de `pm list packages -3` que no están en el
catálogo, y `FixturesPrivacidadTest` falla si queda alguna. Quedan las que instala la optimización (JGX, TizenTube, Downloader) y
los malware conocidos, que sí se usan. **Lo que ya se subió en la rama del #47 queda en el historial de GitHub**: solo lo borra el
soporte de GitHub. Descartado: dejarlas tachadas (el nombre del paquete es el dato).

**D-20 · Cuándo la ficha marca algo como falso, y qué muestra si no pudo leerlo** (2027-01-01, HU-02)
- **Versión:** la declarada (`ro.build.version.release`) tiene que ser la del SDK real o empezar con ella: "7.1.2" con SDK 25
  está bien; "12.1" con SDK 28 (TB009KA) o "14.0" con SDK 25 (MBOX) es falsa. Valen las formas cortas: "7" para el 7.0 (SDK 24),
  "12" o "12L" para el 12L (SDK 32). Un SDK fuera de la tabla no se marca.
- **RAM:** `/proc/zoneinfo` suma páginas de 4 KB (así en todas las cajas documentadas). El kernel reserva memoria, así que en un
  deco honesto `MemTotal` es algo menor (Flow: 1937 de 2048 MB; TB009KA: 1024 de 1024). Se marca falsa si `MemTotal` la supera
  en más de un 25 % (MBOX: 7983 contra 1024 MB).
- **ADB:** solo `ro.adb.secure=1` cuenta como seguro; vacío (TB009KA) o `0` (MBOX) muestra la advertencia.
- **Lo declarado se muestra siempre** (RF-03), y al lado se marca si es falso.
- **No se inventan datos** (revisión del #47): sin `getprop` no hay ficha (`leerFicha` lanza y la app dice "No se pudo leer la
  ficha"), porque con las propiedades vacías saldría un ADB "abierto" y un "SDK 0". Si falla otro comando, su dato queda en 0 o
  vacío y la ficha dice "no se pudo leer". Sin `cmd package` (SDK < 24), la lista de launchers queda vacía y la ficha lo dice.
- `FallbackHome` se muestra aparte, como respaldo del sistema: no es un launcher (HU-12 lo trata aparte).
Descartado: comparar `MemTotal` con tamaños "de fábrica" (1, 2, 4 GB), porque la reserva del kernel varía por caja; y hacer
nulos los campos de `FichaDeco` (cambiaba el contrato; el 0 alcanza porque nunca es un valor real).

**D-22 · El respaldo se asegura al conectar, y se reconoce el deco por fingerprint y serie** (2027-01-01, HU-03)
- **Cuándo:** apenas se lee la ficha, si ese deco no tiene respaldo. RF-04 pide respaldo "antes de la primera acción", y las
  acciones llegan con HU-05: así, cuando el técnico elija una, el respaldo ya existe. HU-05 solo tiene que exigirlo para
  habilitar confirmar (el test de "sin respaldo no se confirma" va con HU-05).
- **Qué deco es:** mismo `ro.build.fingerprint` y mismo hash SHA-256 de `ro.serialno` ("serie local" de CA3). Dos decos del mismo
  modelo y firmware no comparten respaldo. Límite: las cajas que traen todas la misma serie (`0123456789ABCDEF`, o vacía) no se
  distinguen; haría falta la MAC, que no se usa (RNF-04). Cambio del contrato §4 en #51.
- **Nada a medias:** si falla un comando, no hay respaldo (se avisa); se escribe en una carpeta `.tmp` y se renombra al final.
- **Dónde:** `files/respaldos/<id>/` de la app, fuera del respaldo de Google (`allowBackup=false`). Se borra si se desinstala la
  app: para guardarlo afuera está "Compartir", que arma un `.zip` en `cache/compartir/` (el único lugar que expone el
  `FileProvider`) y avisa que tiene la serie y los ajustes del deco.
Descartado: respaldar recién al elegir la primera acción (todavía no hay acciones, y así el técnico espera en el peor momento) y
guardar en almacenamiento compartido (cualquier app leería los ajustes del deco).

**D-23 · Cómo se escanea, se clasifica y qué se puede marcar** (2027-01-01, HU-04)
- **Inventario:** 7 comandos de lectura, uno por llamada: `pm list packages` con `-f` (la base: sin ella no hay escaneo), `-U`,
  `-i`, `-d` y `-s`, `dumpsys package packages` (versión, fechas, permisos concedidos; si falla, quedan en null) y
  `settings get secure enabled_accessibility_services` (solo se guarda si cada app tiene la accesibilidad activa). Un solo
  `dumpsys` en vez de uno por paquete: 300 llamadas no entran en los 30 s de CA4.
- **Sistema o usuario:** lo dice `pm list packages -s`, no la ruta: una app de sistema actualizada vive en `/data/app` y sigue
  siendo de sistema (`actualizadoEnData`). Sin `-s`, se decide por la ruta.
- **Clasificar:** el exacto gana sobre el prefijo, y entre prefijos el más largo; el prefijo `com.sdt.*` no toma `com.sdtx`.
- **Marcar:** Crítico nunca, ni en modo avanzado. Desconocido de sistema solo en modo avanzado (CA5); Desconocido del usuario
  siempre (CA6). Un nombre fuera de `^[a-zA-Z0-9_.]+$` nunca, aunque esté en el catálogo.
- **Modo avanzado (RF-20):** apagado por defecto, se activa con confirmación, y se apaga al desconectar o cambiar de deco:
  no se guarda, para que nunca quede prendido sin querer en el deco siguiente. Al apagarlo se desmarca lo que ya no se puede.
- **El catálogo del APK** se copia de `catalogo/catalogo.json` en cada build (tarea `copiarCatalogo`): no hay una segunda copia
  a mano que se desactualice.
Descartado: `dumpsys package <pkg>` por paquete (lento) y guardar el modo avanzado entre sesiones.

**D-24 · Cómo se aplica la limpieza y cómo se guarda el journal** (2027-01-01, HU-05)
- **Qué acción:** la del catálogo. Preguntar y Desconocido se desactivan: es lo más suave y se revierte con `pm enable`.
- **Orden de cada acción:** chequeo de Crítico y nombre (rechazo con "Paquete protegido", sin tocar el deco) → registro
  PENDIENTE con su inversa → comandos de a uno → estado final. El respaldo se exige una vez, antes del lote.
- **Cuándo falló:** `pm` a veces sale con 0 y escribe el error, así que además del exit se buscan `Error`, `Failure`,
  `Exception`, `Unknown package` y `not installed`. "is in whitelist" (protección del firmware del Flow) marca la acción como
  REEMPLAZADA_POR_SUSPENDER y se registra y ejecuta un Suspender aparte, con su propia inversa.
- **Corte de conexión (RNF-07):** la acción en curso queda PENDIENTE (el deco no confirmó) y las siguientes no se registran.
  Al reconectar, HU-06 puede verificarla contra `pm list packages -d`.
- **Journal:** `files/journal.jsonl`, una línea JSON por registro y otra por cambio de estado; solo se agrega, y cada línea se
  baja al disco (`fsync`) antes de ejecutar el comando. Una línea cortada se saltea y se cierra al abrir.
- **Después del lote** se vuelve a escanear: la lista muestra "desactivada" porque lo dice el deco, no porque la app lo supone.
Descartado: una base SQLite (más piezas para lo mismo) y encadenar los comandos de Suspender (AGENTS.md: uno por llamada).

## Retrospectivas
(Se agregan al cerrar cada sprint: ¿qué salió bien?, ¿qué falló?, ¿qué regla nueva va a AGENTS.md?)

**Sprint 1 · retrospectiva** (2027-01-01)
Entró: HU-20 (buscar decos, #32 y su revisión #33), HU-01 (conectar, #41) y HU-19 (Acerca de, #42). 51 tests. Demo en el S9
(Android 10): búsqueda en ~11,4 s también con el Wi‑Fi recién conectado; conectar, puerto cerrado y Recientes contra la TB009KA;
autorización contra el FlowBox-F1; Acerca de con versión, autoría y licencias.

¿Qué salió bien?
- Probar contra decos reales encontró lo que los tests no veían: los puertos cerrados que no contestan (D-16), el ARP frío (D-18)
  y que el S9 usado como deco no completa la autorización (con el FlowBox-F1 sí anda).
- La revisión en frío del #32 encontró un bug grave (la búsqueda podía salir por los datos móviles, D-17) antes de que llegara a un técnico.
- Cada corrección llevó un test que falla con el código anterior (mutaciones del saludo, del repaso y del límite de lectura).

¿Qué falló?
- Se mergearon #32, #41 y #42 sin revisión en frío porque el autor pidió ir rápido. El #32 tenía el bug grave.
- En ramas de HU y de fix entraron un cambio de contrato (§10, #32) y CA nuevos (HU-20 CA6, #33; cierre de sesión, #40).
- El token de GitHub no puede editar ni cerrar issues: T-01 (#3) y T-02 (#4) siguen abiertos aunque están hechos, y los issues
  no quedaron asignados a su milestone.
- No se pudo probar el Wi‑Fi sin internet con los datos móviles como red activa: el chip del S9 no tiene datos (#39).
- Un error propio: un `git checkout` para deshacer un cambio temporal borró ediciones sin commitear. Se rehicieron.

¿Qué regla nueva va a AGENTS.md?
- Ya entraron: un CA nuevo o un cambio de contrato lleva su issue; las pruebas de red también con la tabla ARP vacía.
- No se mergea sin revisión en frío salvo que el autor diga explícitamente que se saltee (se mantiene como regla de trabajo, ya
  está en la Definición de Hecho).

Pendientes que pasan al backlog:
- #39 probar HU-20 CA6 con los datos móviles como red activa (hace falta un celular con datos).
- #38 T-07 servicio de red de la app: antes de HU-09 (Claude) y HU-12/13/14 (descargas).
- T-05 firma del APK, antes de la primera release: sin firma no se marca release al cierre de este sprint.
- Revisión en frío, a posteriori, de #41 y #42.
- Cerrar #3 y #4 y asignar milestones cuando el token tenga "Issues: Read and write".
