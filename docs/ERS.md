# ERS reducida: Optimizer Decos

Versión 0.2 · 2027-01-01 · Autor: **TADevStudio** · Estructura ISO/IEC/IEEE 29148 (versión corta, método IS1)

---

## 1. Introducción

### 1.1 Propósito
App Android que convierte en **botones** el procedimiento de optimización de decos Android TV que hoy se hace a mano por ADB
desde una PC (documentado en `TvBox_Optimizado`). El celular del técnico se conecta al deco por ADB sobre Wi‑Fi, lo diagnostica,
lo respalda, detecta software basura o malicioso, aplica la limpieza de forma reversible e instala las apps propias
(JGX Launcher, Descargol). Claude (API de Anthropic) está integrado como **asistente que recomienda**; nunca ejecuta nada solo.

### 1.2 Alcance

**Incluye (MVP):**
- Búsqueda de decos en la red local (saludo ADB en los puertos habituales, con el nombre del modelo) y conexión ADB por Wi‑Fi
  (IP + puerto, p. ej. 5555 o 3222) desde el celular, con autorización RSA.
- Ficha real del deco (SDK real, RAM real, fingerprint, `ro.adb.secure`), desenmascarando los datos falseados.
- Respaldo automático en el celular antes de cualquier cambio.
- Escaneo y clasificación de apps con un catálogo de paquetes conocidos (crítico / malicioso / bloat / preguntar / desconocido).
- Ataque a agentes persistentes **sin root**: orden documentado, quitar de accesibilidad, desinstalar la actualización de
  `/data/app`, y "Reiniciar y verificar" para ver qué volvió.
- Limpieza **reversible**: `pm disable-user`, `pm uninstall --user 0` y, si el firmware lo bloquea ("whitelist"),
  `pm suspend` + `appops RUN_ANY_IN_BACKGROUND ignore`. Deshacer por acción o total.
- Detector de apps con conexiones o puertos raros (`/proc/net/tcp*` → uid → paquete) y señales de riesgo
  (permisos peligrosos, accesibilidad, uid `system` actualizada, instalada por otra app).
- Asistente Claude con dos botones: "Recomendar qué borrar" y "Analizar conexiones raras".
- Instalar JGX Launcher (último release de GitHub) como Home y desactivar el launcher original.
- Instalar Descargol (último release de GitHub).

**No incluye (límites, ver Won't en §3.4):**
- Versión PC.
- Borrar apps de `/system` con `adb root`: fuera del MVP, queda como Should (HU-23, modo avanzado). `adb disable-verity` nunca.
- Analizar el código de un APK (decompilar) dentro de la app.
- TizenTube/reemplazo de YouTube, apagar Play Store/Play Services.
- Extras del repo: parche H.264, bootanimation, ver pantalla con audio, actualizar WebView.
- Que Claude ejecute acciones por su cuenta.
- Servidor propio, cuentas de usuario, cobro.

### 1.3 Descripción general
- **Perspectiva:** producto nuevo; reemplaza el flujo PC + PowerShell + Claude Code por una app en el celular. El conocimiento
  (reglas de seguridad, paquetes conocidos, trampas) se toma de `TvBox_Optimizado` y se vuelca al catálogo.
- **Usuarios:** el autor y otros técnicos de confianza. Saben qué es ADB pero no tienen por qué saber los comandos ni los paquetes.
- **Restricciones:** el celular tiene que estar en la misma red que el deco; el deco con depuración ADB activada. Cada técnico
  usa su propia API key de Anthropic. El build se hace en la PC del autor.

### 1.4 Definiciones
| Término | Significado |
|---|---|
| Deco | TV box o decodificador Android / Android TV (genéricos chinos, Onn, Flow, etc.). |
| Catálogo | JSON versionado con paquetes conocidos, su categoría, acción sugerida y motivo. |
| Acción reversible | Cambio en el deco que tiene un inverso registrado (p. ej. `disable-user` ↔ `enable`). |
| Journal | Registro persistente de cada acción aplicada, su resultado y su inverso. |
| Whitelist del firmware | Protección de algunos decos (Flow) que rechaza `disable-user`/`uninstall` con "is in whitelist". |
| Agente remoto | App de fábrica o instalada sola que se conecta a servidores, instala apps o usa la red del cliente (p. ej. `com.core.rss`, `com.lz.sysplugin`). |
| Crítico | Paquete que nunca se toca (`android`, `com.android.systemui`, `com.android.settings`, `com.android.tv.settings`, proveedores, instalador, teclado, etc.). |

## 2. Referencias
- `TvBox_Optimizado` (github.com/jtapiaa22/TvBox_Optimizado): `docs/PROMPT-TVBOX-ANDROID-VIEJO.md`, `devices/*/README.md`.
- JGX Launcher (github.com/jtapiaa22/launcher_TvBox), Descargol (github.com/jtapiaa22/Descargol).
- Respaldos reales en `F:\Proyectos E\IPTV\tv-backup-*` (se usan como datos de prueba).
- ISO/IEC/IEEE 29148; Sommerville, *Ingeniería de Software* (clasificación de RNF).

## 3. Requisitos específicos

### 3.1 Requisitos de usuario (RU)
| Código | Requisito (palabras del usuario) |
|---|---|
| RU-01 | "Conectarme al deco desde el celu, sin necesitar una PC." |
| RU-02 | "Saber qué deco es de verdad, porque mienten con la RAM y la versión." |
| RU-03 | "Que antes de tocar nada quede un respaldo, y poder volver atrás." |
| RU-04 | "Escanear las apps y que me diga cuáles están de más o son dañinas, y borrarlas con un botón." |
| RU-05 | "Buscar apps que están abriendo puertos raros." |
| RU-06 | "Que Claude esté ahí para recomendarme qué hacer." |
| RU-07 | "Instalar JGXLauncher y desactivar el original que viene en el deco." |
| RU-08 | "Instalar Descargol, que es mi app para pasar cosas y descargar apps." |
| RU-09 | "Que otros técnicos la puedan usar sin romper decos." |
| RU-11 | "Los virus de fábrica están en system: los desactivás o borrás y después de reiniciar vuelven. Por más peligroso que sea, hay que saber atacarlos." |
| RU-10 | "Que la app figure a nombre de TADevStudio, con copyright, y que se sepa que es mía." |

### 3.2 Requisitos funcionales (RF)
| Código | Requisito | Traza |
|---|---|---|
| RF-01 | El sistema permitirá conectarse a un deco ingresando IP y puerto, y guardará los decos usados recientemente. | RU-01 |
| RF-02 | El sistema generará y conservará un par de claves ADB propio del celular y avisará al técnico cuando el deco pida autorización. | RU-01 |
| RF-03 | El sistema mostrará la ficha real del deco: modelo, fabricante, fingerprint, SDK real, versión declarada, RAM real (según `/proc/zoneinfo`) y declarada, ABI, resolución, `ro.adb.secure`, y marcará los datos falseados. | RU-02 |
| RF-04 | El sistema creará un respaldo (listas de paquetes, paquetes desactivados, `getprop`, ajustes system/secure/global) en el celular antes de la primera acción sobre un deco, y no permitirá acciones sin respaldo. | RU-03 |
| RF-05 | El sistema clasificará cada paquete instalado según el catálogo en Crítico, Malicioso, Bloat, Preguntar o Desconocido, con el motivo. | RU-04 |
| RF-06 | El sistema aplicará sobre los paquetes elegidos la acción reversible adecuada, con confirmación previa, y mostrará el resultado de cada una. | RU-04 |
| RF-07 | El sistema rechazará cualquier acción sobre un paquete Crítico. | RU-09 |
| RF-08 | El sistema registrará cada acción en un journal y permitirá deshacer una acción o todas las de un deco. | RU-03 |
| RF-09 | El sistema listará las conexiones TCP activas y los puertos en escucha del deco agrupados por app, y marcará las sospechosas con el motivo. | RU-05 |
| RF-10 | El sistema calculará señales de riesgo por app (permisos peligrosos concedidos, servicio de accesibilidad activo, uid `system` con actualización en `/data/app`, instalada por otra app, instalación reciente). | RU-04, RU-05 |
| RF-11 | El sistema permitirá cargar, probar y borrar la API key de Anthropic del técnico. | RU-06 |
| RF-12 | El sistema enviará a Claude un resumen técnico del escaneo y mostrará sus recomendaciones de limpieza (paquete, acción, motivo, confianza), que el técnico puede aceptar para preseleccionar. | RU-06 |
| RF-13 | El sistema enviará a Claude el resumen de conexiones y señales de riesgo y mostrará su análisis por app. | RU-05, RU-06 |
| RF-14 | El sistema descargará el último release de JGX Launcher, lo instalará, lo fijará como Home, desactivará el launcher original elegido por el técnico y verificará que Home abre el nuevo. | RU-07 |
| RF-15 | El sistema descargará e instalará el último release de Descargol. | RU-08 |
| RF-16 | El sistema actualizará el catálogo desde un JSON publicado en GitHub, conservando la copia incluida si no hay red. | RU-04, RU-09 |
| RF-17 | El sistema recordará al terminar que hay que cerrar la depuración ADB y comprobará si el puerto sigue abierto. | RU-09 |
| RF-19 | El sistema buscará decos con ADB en la red local del celular probando los puertos habituales con el saludo ADB, y mostrará IP, puerto, nombre del modelo (si el deco lo informa) y si pide autorización. | RU-01 |
| RF-20 | El sistema tendrá un modo avanzado, apagado por defecto y que se activa con confirmación, que permite seleccionar paquetes de sistema Desconocidos y habilita el borrado de `/system` (RF-23). | RU-09, RU-11 |
| RF-21 | El sistema reiniciará el deco, reconectará y mostrará qué paquetes o conexiones volvieron respecto del journal, con la opción de reaplicar. | RU-11 |
| RF-22 | El sistema neutralizará agentes sin root en el orden documentado: respaldo del APK, primero los que instalan, quitar de accesibilidad, desinstalar la actualización de `/data/app`, desactivar y verificar 0 conexiones. | RU-11 |
| RF-23 | El sistema, en modo avanzado y si el deco acepta `adb root`, borrará de `/system` las carpetas de agentes con respaldo completo previo en el celular, y cerrará siempre con `adb unroot`. | RU-11 |
| RF-18 | El sistema mostrará la autoría "© 2027 TADevStudio. Todos los derechos reservados." en la pantalla de inicio y en "Acerca de", junto con la versión. | RU-10 |

### 3.3 Requisitos no funcionales (RNF)

**Del producto**
| Código | Tipo | Requisito medible |
|---|---|---|
| RNF-01 | Seguridad | El 100 % de las acciones tiene un inverso registrado en el journal antes de ejecutarse. |
| RNF-02 | Seguridad | Ninguna acción se ejecuta sin respaldo previo del deco y confirmación explícita del técnico (test por cada tipo de acción). |
| RNF-03 | Seguridad | Las recomendaciones de Claude solo preseleccionan; ningún camino de código ejecuta una acción a partir de la respuesta de la IA sin confirmación. Un paquete Crítico recomendado por la IA se descarta y se marca. |
| RNF-04 | Privacidad | A Claude solo se envía inventario técnico (paquetes, versiones, permisos, puertos, props de build). Nunca: `ro.serialno`, MAC, SSID, IP pública, cuentas, contenido de `settings` ni nombres de usuario. Test que verifica el prompt generado. |
| RNF-05 | Seguridad | La API key se guarda cifrada con Android Keystore y no aparece en logs, respaldos ni exportaciones. |
| RNF-06 | Eficiencia | Conexión: respuesta o error en ≤ 5 s. Escaneo completo de un deco con 300 paquetes en ≤ 30 s en Wi‑Fi local. |
| RNF-07 | Confiabilidad | Si la conexión se corta en medio de un lote, el journal refleja exactamente las acciones confirmadas por el deco y al reconectar se muestra el estado (test con shell falso que corta a mitad). |
| RNF-08 | Usabilidad | Toda acción muestra en español qué hace y cómo se revierte antes de confirmarse. Cada botón principal (Escanear, Puertos raros, Recomendar, Instalar launcher) está a ≤ 2 toques de la pantalla del deco. |
| RNF-09 | Costo | Antes de consultar a Claude se muestra el costo estimado; un análisis típico (≈300 paquetes) cuesta < US$ 0,30. |
| RNF-18 | Eficiencia / red | La búsqueda revisa solo redes privadas (10/8, 172.16/12, 192.168/16), como máximo un /22 (si es más grande, el /24 del celular), y termina en ≤ 15 s en un /24 con los puertos habituales. |
| RNF-19 | Seguridad (root) | Toda sesión con `adb root` termina en `adb unroot` aunque haya error o corte (test con un shell falso que falla a mitad); nunca se borra fuera de `/system/app/<X>` o `/system/priv-app/<X>`; nunca se ejecuta `disable-verity`. |
| RNF-10 | Compatibilidad | Celular: Android 10+ (API 29). Decos: SDK 21 a 34. |

**De la organización**
| Código | Requisito |
|---|---|
| RNF-11 | Kotlin + Jetpack Compose; Gradle multimódulo: `:core` (Kotlin/JVM puro, sin Android), `:adb` (JVM), `:app` (Android). |
| RNF-12 | ADB con la librería `dadb`; IA con el SDK oficial de Anthropic para Java/Kotlin. Sin otras dependencias salvo que una tarea lo diga. |
| RNF-13 | Build y pruebas en la PC del autor; CI manual obligatorio antes de mergear (ver AGENTS.md). |
| RNF-14 | El catálogo es un JSON versionado en el repo; cada entrada cita de qué caja o documento sale. |

**Externos**
| Código | Requisito |
|---|---|
| RNF-15 | La app no redistribuye APKs de terceros; solo descarga los releases propios (JGX Launcher, Descargol). |
| RNF-16 | La app muestra al inicio un aviso de responsabilidad: modificar el deco es responsabilidad del técnico. |
| RNF-17 | Autoría y derechos: el repo lleva `LICENSE` propietaria a nombre de TADevStudio, el paquete es `com.tadevstudio.optimizerdecos` y cada archivo fuente lleva la cabecera `Copyright (c) 2027 TADevStudio`. Las licencias de terceros (dadb, SDK de Anthropic: Apache-2.0 / MIT) se listan en "Acerca de". |

### 3.4 Backlog (MoSCoW)
| Prioridad | Ítem | Épica | Sprint |
|---|---|---|---|
| Must | T-01 Esqueleto Gradle multimódulo, ktlint, tests, firma | — | 0 |
| Must | T-02 Spike: conectar con `dadb` desde el S9 a un deco real y correr `getprop` | E1 | 0 |
| Must | T-03 Fixtures de prueba desde `tv-backup-*` (getprop, packages-f) | — | 0 |
| Must | T-04 Catálogo semilla (JSON) a partir de `devices/*/README.md` y el prompt | E3 | 0 |
| Must | HU-20 Buscar decos en la red | E1 Conexión | 1 |
| Must | HU-01 Conectar a un deco | E1 Conexión | 1 |
| Must | HU-02 Ver la ficha real del deco | E2 Diagnóstico | 2 |
| Must | HU-19 Acerca de / autoría TADevStudio | E7 Cierre | 1 |
| Must | HU-03 Respaldo automático | E2 Diagnóstico | 2 |
| Must | HU-04 Escanear y clasificar apps | E3 Limpieza | 3 |
| Must | T-05 Firma del APK release con la clave de TADevStudio (keystore fuera del repo) | — | 2 |
| Must | T-08 Catálogo v2 y fixture del FlowBox-F1 (paquetes de sistema de Flow/Skyworth, captura sin datos del cliente) | E3 | 2 |
| Must | T-06 Contrato §7: acciones QuitarAccesibilidad y DesinstalarActualizacion, respaldo de APK | E4 Seguridad | 4 |
| Must | HU-05 Aplicar limpieza reversible | E3 Limpieza | 4 |
| Must | HU-06 Deshacer acciones | E3 Limpieza | 4 |
| Must | HU-07 Buscar apps abriendo puertos raros | E4 Seguridad | 5 |
| Must | HU-08 Señales de riesgo por app | E4 Seguridad | 5 |
| Must | HU-21 Verificar qué volvió después de reiniciar | E4 Seguridad | 6 |
| Must | HU-22 Neutralizar agentes persistentes sin root | E4 Seguridad | 6 |
| Must | HU-09 Configurar la API key | E5 Asistente | 7 |
| Must | HU-10 Claude: recomendar qué borrar | E5 Asistente | 7 |
| Must | HU-11 Claude: analizar conexiones raras | E5 Asistente | 8 |
| Must | HU-12 Instalar JGX Launcher como Home | E6 Instalación | 8 |
| Must | HU-13 Instalar Descargol | E6 Instalación | 9 |
| Should | HU-23 Borrar agentes de /system (modo avanzado, con root) | E4 Seguridad | 10 |
| Should | HU-14 Actualizar el catálogo desde GitHub | E3 Limpieza | 9 |
| Should | HU-15 Cierre: recordar y comprobar ADB cerrado | E7 Cierre | 9 |
| Could | HU-16 Animaciones a 0,5 (con inverso) | E3 Limpieza | — |
| Could | HU-17 Informe de la caja para compartir (markdown) | E7 Cierre | — |
| Could | HU-18 Proponer entrada nueva al catálogo desde un desconocido | E3 Limpieza | — |
| Could | Conexión por pairing de depuración inalámbrica (Android 11+) | E1 Conexión | — |
| Won't | Versión PC (posible más adelante reusando `:core` y `:adb`) | — | — |
| Won't | `adb disable-verity` o tocar el arranque del deco | — | — |
| Won't | Análisis/decompilación de APKs dentro de la app | — | — |
| Won't | TizenTube, apagar Play Store/Play Services | — | — |
| Won't | Parche H.264, bootanimation, ver pantalla, WebView | — | — |
| Won't | Claude ejecutando acciones sin confirmación | — | — |
| Won't | Servidor propio, cuentas, cobro | — | — |

Con menos de 5 h por semana, los sprints son de 1 semana y cada uno lleva unos 5–7 criterios de aceptación. El MVP (Must) se estima en el Sprint 0 más 9 sprints (≈ 2 meses y medio); HU-23 (Should) queda para el Sprint 10.

### 3.5 Historias de usuario

**HU-01 · Conectar a un deco** (Ref. RU-01) · E1 · Técnico
Como técnico, quiero conectarme al deco ingresando su IP y puerto, para trabajarlo desde el celular sin PC.
- CA1: Dado un deco con ADB abierto en la IP y puerto ingresados, cuando toco "Conectar", entonces veo "Conectado" y el modelo del deco en ≤ 5 s.
- CA2: Dado un puerto cerrado, cuando toco "Conectar", entonces veo "Puerto cerrado: activá la depuración ADB o probá otro puerto (5555 / 3222)".
- CA3: Dado un deco con `ro.adb.secure=1` que todavía no autorizó al celular, cuando conecto, entonces veo "Aceptá la autorización en la tele" y la app reintenta sola hasta 30 s.
- CA4: Dado que me conecté antes a un deco, cuando abro la app, entonces aparece en "Recientes" y puedo reconectar con un toque.
- Detalles: RNF-06, RNF-10.

**HU-20 · Buscar decos en la red** (Ref. RU-01) · E1 · Técnico
Como técnico, quiero que la app encuentre sola los decos con ADB en la red, para no tener que averiguar IP y puerto.
- CA1: Dado un deco que responde `CNXN` en 3222 con `ro.product.model=TB009KA`, cuando toco "Buscar decos", entonces aparece "TB009KA · 192.168.x.y:3222 · listo".
- CA2: Dado un deco que responde `AUTH`, entonces aparece con su IP:puerto y "pide autorización (aceptá en la tele al conectar)", sin nombre.
- CA3: Dado un puerto abierto que no contesta el saludo (HTTP, SSH), entonces no aparece; salvo el 5555 abierto sin respuesta, que aparece como "sin verificar".
- CA4: Tocar un deco encontrado conecta directamente (HU-01) con su IP y puerto.
- CA5: Con el celular en una red /24, la búsqueda termina en ≤ 15 s y no revisa IPs fuera de redes privadas.
- CA6: Dado que el celular no está conectado a un Wi‑Fi, entonces "Buscar decos" y "Conectar" están deshabilitados y dice "Conectate a un Wi‑Fi para buscar decos"; si el Wi‑Fi se corta o cambia en medio de una búsqueda, la búsqueda se corta y la lista se vacía, y si había un deco conectado se cierra la conexión; con un Wi‑Fi sin internet, la búsqueda y la conexión igual salen por el Wi‑Fi y nunca por los datos móviles.
- Detalles: RNF-18. Técnica tomada de ScrcspyJGX (`electron/portscan.cjs`, `lib.cjs`), verificada contra la TB009KA.

**HU-21 · Verificar qué volvió después de reiniciar** (Ref. RU-11) · E4 · Técnico
Como técnico, quiero reiniciar el deco desde la app y ver si algo volvió, para no entregar una caja que se "reinfecta" sola.
- CA1: Cuando toco "Reiniciar y verificar", antes veo el aviso "Algunos decos quedan sin Wi‑Fi al reiniciar por ADB: si no vuelve en 2 minutos, desenchufalo y enchufalo" y confirmo.
- CA2: Dado que el deco vuelve, la app reconecta sola (reintenta hasta 3 min) y compara el estado con el journal.
- CA3: Dado un paquete que la app había desactivado o quitado y ahora está activo o instalado de nuevo, entonces aparece en "Volvió" con lo que cambió (reactivado / reinstalado / actualización en `/data/app` / accesibilidad).
- CA4: Dado un paquete en "Volvió", entonces puedo "Reaplicar" (vuelve al Ejecutor con confirmación).
- CA5: Dado un uid que volvió a tener conexiones (HU-07), entonces se marca en "Volvió".
- Detalles: RNF-07. Casos reales: launcher de fábrica que se reactiva en cada reinicio (TV BOX-3), sysplugin que reinstala tvh (D9 PRO), D9 que queda sin Wi‑Fi al reiniciar por ADB.

**HU-22 · Neutralizar agentes persistentes sin root** (Ref. RU-11) · E4 · Técnico
Como técnico, quiero que la app ataque los agentes en el orden que ya funcionó, para que no se reinstalen ni se reactiven.
- CA1: Dados varios agentes MALICIOSO, cuando toco "Neutralizar agentes", entonces el plan los ordena empezando por los que pueden instalar apps (`INSTALL_PACKAGES`), como en la TV BOX-3.
- CA2: Antes de tocar nada, el APK de cada agente se copia al celular (`pm path` + pull) y se verifica el tamaño; si falla, ese agente no se toca.
- CA3: Dado un agente en `enabled_accessibility_services`, entonces se quita de esa lista y el valor anterior queda como inverso en el journal.
- CA4: Dado un agente de sistema con actualización en `/data/app`, entonces se desinstala la actualización (`pm uninstall` sin `--user`, vuelve a la versión de `/system`) y después se desactiva; el inverso reinstala el APK respaldado.
- CA5: Al terminar, se comprueba que el uid de cada agente tiene 0 conexiones (HU-07) y se ofrece "Reiniciar y verificar" (HU-21).
- Detalles: RNF-01, RNF-02. Usa las acciones nuevas del contrato §7 (T-06). Orden tomado de `devices/tvbox-3-rk322x` y `devices/d9pro-hisilicon`.

**HU-23 · Borrar agentes de /system (modo avanzado, con root)** (Ref. RU-11) · E4 · Técnico (Should)
Como técnico, quiero borrar de `/system` los agentes que vuelven igual, para eliminarlos del todo en los decos que lo permiten.
- CA1: Solo aparece con el modo avanzado activo y si el deco acepta `adb root`; si no, se explica por qué no está disponible.
- CA2: Antes de borrar, la carpeta completa (`/system/app/X` o `/system/priv-app/X`) se copia al celular y se compara archivo por archivo (tamaño); si falta algo o no coincide, no se borra nada.
- CA3: Si `remount` falla, se informa el motivo (p. ej. `/dev/root` de solo lectura o dm-verity) y no se intenta nada más; `disable-verity` no se ofrece.
- CA4: Solo se borran rutas que sean exactamente `/system/app/<nombre>` o `/system/priv-app/<nombre>` de un paquete MALICIOSO o confirmado por el técnico escribiendo "BORRAR".
- CA5: Pase lo que pase (error, corte, cancelación), la sesión termina con `adb unroot`; después se vuelve a desinstalar lo que reapareció desde `/data/app` y se ofrece HU-21.
- Detalles: RNF-19. Volver atrás = copiar la carpeta respaldada (sin probar en cajas reales, igual que el `restore.ps1` del repo). `/system/preinstall` (288 MB en la D9) entra como un caso más.

**HU-02 · Ver la ficha real del deco** (Ref. RU-02) · E2 · Técnico
Como técnico, quiero ver los datos reales del deco, para no prometer nada en base a datos falseados.
- CA1: Dado un deco que declara Android 14 con `ro.build.version.sdk`=25, cuando veo la ficha, entonces dice "Android 7.1 (SDK 25)" y marca "versión declarada falsa: 14".
- CA2: Dado un deco con `MemTotal` de 8 GB y `/proc/zoneinfo` que suma ~1 GB, cuando veo la ficha, entonces la RAM real es ~1 GB y se marca la declarada como falsa.
- CA3: Dado `ro.adb.secure=0`, cuando veo la ficha, entonces aparece la advertencia "Cualquiera en la red tiene shell en este deco".
- CA4: La ficha muestra los launchers que responden a HOME.
- Detalles: fixtures de TB009KA, FlowBox-F1 (honesto, T-08) y el sintético de la MBOX (RAM falseada y "Android 14 / SDK 25",
  armado desde `devices/mbox-rk322x/README.md`). Criterios en D-20.

**HU-03 · Respaldo automático** (Ref. RU-03) · E2 · Técnico
Como técnico, quiero que se respalde el deco antes de tocarlo, para poder volver al estado original.
- CA1: Dado un deco sin respaldo, cuando elijo cualquier acción, entonces primero se crea el respaldo y recién después se habilita confirmar.
- CA2: El respaldo contiene `pm list packages -f`, `-d`, `-3`, `getprop` y `settings list system|secure|global`, guardados en el celular con fecha y fingerprint.
- CA3: Dado un respaldo existente del mismo deco (mismo fingerprint y serie local), cuando vuelvo a conectar, entonces se reutiliza y puedo verlo o compartirlo.
- Detalles: RNF-02, RNF-05 (el respaldo no incluye la API key). El respaldo se asegura al conectar, apenas hay ficha (D-22):
  cuando lleguen las acciones (HU-05), confirmar solo se habilita si el deco tiene respaldo. "Serie local" = SHA-256 de
  `ro.serialno`, que no sale del celular.

**HU-04 · Escanear y clasificar apps** (Ref. RU-04) · E3 · Técnico
Como técnico, quiero escanear las apps del deco y verlas clasificadas, para saber qué sobra y qué es peligroso.
- CA1: Dado el catálogo con `com.core.rss` como Malicioso, cuando escaneo un deco que lo tiene, entonces aparece arriba, en rojo, con su motivo.
- CA2: Dado `com.android.systemui`, cuando escaneo, entonces aparece como Crítico y sin casilla para seleccionar.
- CA3: Dado un paquete que no está en el catálogo, cuando escaneo, entonces aparece como Desconocido con sus datos (sistema/usuario, versión, instalado por).
- CA4: Dado un deco con 300 paquetes, cuando escaneo, entonces la lista completa aparece en ≤ 30 s.
- CA5: Dado un paquete Desconocido de `/system`, entonces aparece sin casilla y con "Activá el modo avanzado para seleccionarlo"; con el modo avanzado activo se puede seleccionar.
- CA6: Dado un paquete Desconocido instalado por el usuario (`/data/app`), entonces se puede seleccionar siempre.
- Detalles: RNF-06, RNF-14. Incluye el modo avanzado de RF-20 (interruptor con confirmación; lo de root es HU-23). Criterios en D-23.

**HU-05 · Aplicar limpieza reversible** (Ref. RU-04) · E3 · Técnico
Como técnico, quiero aplicar la limpieza a las apps que elijo con un botón, para no escribir comandos.
- CA1: Dadas 3 apps seleccionadas, cuando toco "Aplicar", entonces veo un resumen (app, acción, cómo se revierte) y nada se ejecuta hasta confirmar.
- CA2: Dada una app que acepta `disable-user`, cuando confirmo, entonces queda desactivada y la lista la muestra como "Desactivada".
- CA3: Dada una app protegida por whitelist ("is in whitelist"), cuando confirmo, entonces la app aplica `pm suspend` + `RUN_ANY_IN_BACKGROUND ignore` y lo informa.
- CA4: Dado un lote, las acciones se ejecutan de a una y cada una muestra OK o el error del deco.
- CA5: Dado un paquete Crítico que llega a la lista por cualquier vía, cuando se intenta aplicar, entonces se rechaza con "Paquete protegido".
- Detalles: RNF-01, RNF-02, RNF-07, RNF-08. Criterios en D-24.

**HU-06 · Deshacer acciones** (Ref. RU-03) · E3 · Técnico
Como técnico, quiero deshacer una acción o todas las de un deco, para recuperar algo si se rompió.
- CA1: Dada una app desactivada por la app, cuando toco "Deshacer" en su fila del historial, entonces se ejecuta su inverso y queda activa.
- CA2: Dado un deco con 10 acciones, cuando toco "Restaurar todo", entonces se ejecutan los 10 inversos en orden inverso y se informa el resultado de cada uno.
- CA3: Dada una app quitada con `uninstall --user 0`, su inverso es `cmd package install-existing <paquete>`.
- Detalles: RNF-01.

**HU-07 · Buscar apps abriendo puertos raros** (Ref. RU-05) · E4 · Técnico
Como técnico, quiero un botón que me muestre qué apps tienen conexiones o puertos raros, para encontrar agentes como `core.rss`.
- CA1: Dada una salida de `/proc/net/tcp` y `tcp6` con conexiones ESTABLISHED, cuando toco "Puertos raros", entonces veo las conexiones agrupadas por app (uid → paquete) con IP:puerto remoto.
- CA2: Dada una app con 3 o más conexiones permanentes a puertos fuera de 80/443/853/5228-5230 (y sin que sea ADB), entonces se marca "sospechosa" con el motivo.
- CA3: Dado un puerto en LISTEN que no es el de ADB, entonces se marca con la app dueña.
- CA4: Dada una conexión del uid `system` (1000), se muestra como "sistema (varias apps)" y se marca para revisar.
- Detalles: fixture con el patrón de TV BOX-3 (puertos 142–180).

**HU-08 · Señales de riesgo por app** (Ref. RU-04, RU-05) · E4 · Técnico
Como técnico, quiero ver por qué una app es riesgosa, para decidir con datos.
- CA1: Dada una app con `INSTALL_PACKAGES`, `DELETE_PACKAGES` o `WRITE_SECURE_SETTINGS` concedidos, entonces muestra esa señal.
- CA2: Dada una app en `enabled_accessibility_services`, entonces muestra "accesibilidad activa".
- CA3: Dada una app de sistema con actualización en `/data/app` o instalada por otra app que no es Play Store, entonces muestra esa señal y quién la instaló.
- CA4: Las apps se pueden ordenar por cantidad de señales.

**HU-09 · Configurar la API key** (Ref. RU-06) · E5 · Técnico
Como técnico, quiero cargar mi API key de Anthropic, para usar el asistente con mi cuenta.
- CA1: Dada una key válida, cuando toco "Probar", entonces veo "Key válida".
- CA2: Dada una key inválida, cuando toco "Probar", entonces veo "Key rechazada" y no se guarda.
- CA3: Dada una key guardada, cuando toco "Borrar", entonces desaparece y los botones de Claude muestran "Configurá tu key".
- Detalles: RNF-05.

**HU-10 · Claude: recomendar qué borrar** (Ref. RU-06) · E5 · Técnico
Como técnico, quiero que Claude analice el escaneo y me recomiende qué borrar, para resolver los desconocidos sin investigar a mano.
- CA1: Dado un escaneo, cuando toco "Recomendar", entonces primero veo el costo estimado y recién al confirmar se consulta.
- CA2: Dada la respuesta, entonces veo por app: acción sugerida, motivo y confianza (alta/media/baja), y puedo "Aceptar sugerencias" para preseleccionarlas (sin ejecutar).
- CA3: Dada una sugerencia sobre un paquete Crítico, entonces se descarta y se muestra "La IA sugirió un paquete protegido: ignorado".
- CA4: El prompt enviado no contiene serie, MAC, SSID ni cuentas (test sobre el generador de prompt).
- Detalles: RNF-03, RNF-04, RNF-09.

**HU-11 · Claude: analizar conexiones raras** (Ref. RU-05, RU-06) · E5 · Técnico
Como técnico, quiero que Claude me explique las conexiones y señales sospechosas, para saber si una app es un agente remoto.
- CA1: Dada la pantalla de puertos con apps sospechosas, cuando toco "Preguntarle a Claude", entonces veo por app un veredicto (probable agente / dudosa / normal) con la explicación.
- CA2: Cuando el veredicto es "probable agente", entonces ofrece "Agregar a la limpieza" (preselecciona, no ejecuta).
- CA3: Si Claude rechaza la consulta o falla la red, entonces se muestra el motivo y el resto de la app sigue funcionando.
- Detalles: RNF-03, RNF-04.

**HU-12 · Instalar JGX Launcher como Home** (Ref. RU-07) · E6 · Técnico
Como técnico, quiero instalar mi launcher y dejarlo como Home, para reemplazar el de fábrica.
- CA1: Cuando toco "Instalar JGX Launcher", entonces baja el último release de `jtapiaa22/launcher_TvBox`, lo instala y muestra la versión.
- CA2: Antes de desactivar, veo la lista de apps que responden a HOME y elijo el launcher original; `FallbackHome` de ajustes no se ofrece.
- CA3: Después de fijarlo, la app envía HOME y comprueba con `dumpsys activity` que se abrió `com.jgx.launcher`; si no, lo informa.
- CA4: Dado un launcher ya instalado con otra firma (`INSTALL_FAILED_UPDATE_INCOMPATIBLE`), entonces se avisa y se ofrece desinstalar y reinstalar (con confirmación).
- CA5: Dado un deco con SDK < 25, entonces se informa que el launcher no es compatible y no se instala.

**HU-13 · Instalar Descargol** (Ref. RU-08) · E6 · Técnico
Como técnico, quiero instalar Descargol con un botón, para poder pasar archivos y bajar apps por código.
- CA1: Cuando toco "Instalar Descargol", entonces baja `Descargol.apk` del último release de `jtapiaa22/Descargol`, lo instala y muestra la versión.
- CA2: Si ya está instalado en la misma versión, se informa y no se reinstala.

**HU-14 · Actualizar el catálogo** (Ref. RU-04, RU-09) · E3 · Técnico (Should)
- CA1: Dado un catálogo remoto con versión mayor, cuando abro la app con red, entonces se descarga y se usa.
- CA2: Dado un JSON remoto inválido o sin red, entonces se sigue usando el local y se avisa.

**HU-15 · Cierre de ADB** (Ref. RU-09) · E7 · Técnico (Should)
- CA1: Cuando toco "Terminar", entonces veo los pasos para apagar la depuración y un botón "Comprobar" que intenta conectar y dice "Cerrado" o "Sigue abierto".

**HU-19 · Acerca de / autoría** (Ref. RU-10) · E7 · Técnico
Como autor, quiero que la app muestre que es de TADevStudio, para que quede claro de quién es.
- CA1: La pantalla de inicio muestra al pie "© 2027 TADevStudio".
- CA2: "Acerca de" muestra nombre de la app, versión, "© 2027 TADevStudio. Todos los derechos reservados." y las licencias de terceros.

### 3.6 Chequeo INVEST
Todas las HU entran en un sprint (≤ 5 CA) y son testeables con un shell falso. HU-05 y HU-06 dependen del journal (T-XX dentro del
sprint 3). HU-10/HU-11 dependen de HU-09. Las cosas de "desarrollador" (esqueleto, spike, fixtures, catálogo) quedaron como tareas T-XX.

## 4. Verificación
- Cada CA tiene un test automático con el código en el nombre: `` `HU-04 CA2 systemui es critico y no seleccionable` ``.
- La lógica (parseos, clasificación, acciones, prompt) vive en `:core` y se prueba con `FakeShell` alimentado con salidas reales.
- Lo que solo se ve en el aparato (autorización RSA, HOME) se prueba a mano contra un deco real y se anota en el PR.

## 5. Apéndices

### 5.1 Supuestos y dependencias
- `dadb` funciona en Android y soporta la autenticación RSA de ADB por TCP (se verifica en T-02).
- Los decos objetivo exponen ADB por TCP sin pairing (visto en todas las cajas documentadas, Flow incluido).
- GitHub Releases de launcher y Descargol siguen publicando un APK como asset.
- El técnico tiene cuenta en la Consola de Anthropic y una API key con saldo.

### 5.2 Planilla de trazabilidad
| RU | RF | HU | Módulo | Test |
|---|---|---|---|---|
| RU-01 | RF-01, RF-02, RF-19 | HU-01, HU-20 | `:adb` AdbConnector, `:core` descubrimiento, `:core` diagnostico, `:app` Conexión | SaludoAdbTest, SubredTest, SocketDescubridorTest, InicioTest, RecientesTest, IdentidadTest |
| RU-02 | RF-03 | HU-02 | `:core` diagnostico, `:app` Ficha | FichaTest, FichaTextosTest, InicioTest |
| RU-03 | RF-04, RF-08 | HU-03, HU-06 | `:core` respaldo, acciones/journal; `:app` RespaldoArchivos, Inicio | RespaldosTest, RespaldoArchivosTest, InicioTest, EjecutorTest, JournalArchivoTest |
| RU-04 | RF-05, RF-06, RF-10, RF-16 | HU-04, HU-05, HU-08, HU-14 | `:core` catalogo, acciones, riesgo; `:app` Escaneo, Limpieza, PantallaApps | CatalogoTest, EscaneoTest, EjecutorTest, LimpiezaTest, RiesgoTest |
| RU-05 | RF-09, RF-10, RF-13 | HU-07, HU-08, HU-11 | `:core` red, riesgo; `:app` asistente | ProcNetTcpTest, RedTest |
| RU-06 | RF-11, RF-12, RF-13 | HU-09, HU-10, HU-11 | `:core` asistente (prompt), `:app` ClaudeAsistente | PromptTest, RecomendacionTest |
| RU-07 | RF-14 | HU-12 | `:core` instalador, `:adb` | LauncherInstallTest |
| RU-08 | RF-15 | HU-13 | `:core` instalador | ReleaseTest |
| RU-09 | RF-07, RF-17 | HU-05 CA5, HU-15 | `:core` acciones | EjecutorTest, LimpiezaTest |
| RU-11 | RF-20, RF-21, RF-22, RF-23 | HU-04 CA5-6, HU-21, HU-22, HU-23 | `:core` acciones, red, agentes | EjecutorTest, VerificacionTest, AgentesTest, RootTest |
| RU-10 | RF-18 | HU-19 | `:app` AcercaDe | AcercaDeTest |
