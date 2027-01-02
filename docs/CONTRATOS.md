# Contratos de módulos

Cada sesión de IA respeta estas firmas. **Cambiar un contrato es una tarea T-XX propia, en su propia rama.**
Todo lo de `:core` es Kotlin/JVM puro (sin `android.*`), para testearlo en la PC y reusarlo en una futura versión PC.

## §1 Shell del deco (`:core`, `core/shell`)
```kotlin
interface DeviceShell {
    /** Ejecuta un comando en `adb shell`. No lanza por exit != 0; lanza ShellException solo si se cortó la conexión. */
    suspend fun exec(cmd: String, timeoutMs: Long = 15_000): ShellResult
}
data class ShellResult(val exitCode: Int, val stdout: String, val stderr: String) {
    val ok: Boolean get() = exitCode == 0
}
class ShellException(msg: String, cause: Throwable? = null) : Exception(msg, cause)
```
- Los tests usan `FakeShell(respuestas: Map<String, ShellResult>)`; un comando no previsto falla el test.
- Ejemplo: `exec("getprop ro.build.version.sdk")` → `ShellResult(0, "25\n", "")`.

## §2 Conexión ADB (`:adb`)
```kotlin
interface AdbConnector {
    suspend fun connect(host: String, port: Int, timeoutMs: Long = 5_000): Result<AdbSession>  // error: ConexionError
}
interface AdbSession : DeviceShell, AutoCloseable {
    val host: String; val port: Int
    suspend fun install(apk: java.io.File, reemplazar: Boolean = true): ShellResult
}
sealed class ConexionError(msg: String) : Exception(msg) {
    object PuertoCerrado : ConexionError("Puerto cerrado")
    object Timeout : ConexionError("Sin respuesta")
    object NoAutorizado : ConexionError("Falta aceptar la autorización en la tele")
    class Otro(val detalle: String) : ConexionError(detalle)
}
```
- La clave RSA del celular se genera una vez y se guarda en el almacenamiento privado de la app (`AdbKeyStore`).

## §3 Diagnóstico (`:core`, `core/diagnostico`)
```kotlin
data class FichaDeco(
    val modelo: String, val fabricante: String, val fingerprint: String,
    val sdkReal: Int, val versionDeclarada: String, val versionDeclaradaFalsa: Boolean,
    val ramRealMb: Int, val ramDeclaradaMb: Int, val ramFalsa: Boolean,
    val abi: String, val resolucion: String?, val densidad: Int?,
    val adbSeguro: Boolean,              // ro.adb.secure == "1"
    val launchersHome: List<String>,     // componentes que responden a HOME
)
data class IdentidadDeco(val modelo: String, val fabricante: String)   // HU-01 CA1: lo mínimo para nombrar al deco
object Diagnostico {
    suspend fun leerIdentidad(shell: DeviceShell): IdentidadDeco   // getprop ro.product.model / manufacturer; sin modelo, "Deco"
    suspend fun leerFicha(shell: DeviceShell): FichaDeco   // sin getprop lanza ShellException; otro comando que falla deja 0/null/vacío (D-20)
}
// funciones puras testeables:
fun ramRealMbDesdeZoneinfo(zoneinfo: String): Int   // suma de "present" × 4 KB
fun versionPorSdk(sdk: Int): String                  // 25 -> "7.1"
```

## §4 Respaldo (`:core`, `core/respaldo`)
```kotlin
data class Respaldo(val id: String, val fecha: java.time.Instant, val fingerprint: String,
                    val serie: String,                  // SHA-256 de ro.serialno (HU-03 CA3); nunca sale del celular
                    val archivos: Map<String, String>)
interface RespaldoStore { fun guardar(r: Respaldo); fun ultimo(fingerprint: String, serie: String): Respaldo? }
data class RespaldoAsegurado(val respaldo: Respaldo, val reutilizado: Boolean)
object Respaldos {
    suspend fun crear(shell: DeviceShell, ficha: FichaDeco): Respaldo                  // si falla un comando, lanza (no hay respaldo a medias)
    suspend fun asegurar(shell: DeviceShell, ficha: FichaDeco, store: RespaldoStore): RespaldoAsegurado  // reutiliza o crea (D-22)
    fun serieLocal(serialno: String): String
}
```
- Claves de `archivos`: `packages-f.txt`, `packages-disabled.txt`, `packages-3.txt`, `getprop.txt`, `settings-system.txt`, `settings-secure.txt`, `settings-global.txt` (mismos nombres que `tv-backup-*`).

## §5 Paquetes y catálogo (`:core`, `core/catalogo`)
```kotlin
data class PaqueteInstalado(
    val paquete: String, val uid: Int?, val codePath: String?, val esSistema: Boolean, val habilitado: Boolean,
    val versionName: String?, val instaladoPor: String?, val primeraInstalacion: String?, val ultimaActualizacion: String?,
    val actualizadoEnData: Boolean, val permisosConcedidos: Set<String>, val accesibilidadActiva: Boolean,
)
enum class Categoria { CRITICO, MALICIOSO, BLOAT, PREGUNTAR, DESCONOCIDO }
enum class AccionSugerida { NINGUNA, DESACTIVAR, DESINSTALAR_USUARIO0, PREGUNTAR }
data class EntradaCatalogo(val paquete: String /* exacto o prefijo con '*' final */, val categoria: Categoria,
                           val accion: AccionSugerida, val motivo: String, val fuente: String)
data class Catalogo(val version: Int, val entradas: List<EntradaCatalogo>) {
    fun clasificar(p: PaqueteInstalado): AppClasificada   // exacto gana sobre prefijo; sin match -> DESCONOCIDO
    companion object { fun desdeJson(json: String): Catalogo }  // lanza CatalogoInvalido
}
data class AppClasificada(val paquete: PaqueteInstalado, val categoria: Categoria, val accion: AccionSugerida, val motivo: String?)
object Inventario { suspend fun leer(shell: DeviceShell): List<PaqueteInstalado> }  // sin `pm list packages -f` lanza ShellException (D-23)
class CatalogoInvalido(mensaje: String, causa: Throwable? = null) : Exception(mensaje, causa)
// HU-04 / RF-20 (#53): qué se puede marcar y en qué orden se muestra
fun motivoNoSeleccionable(app: AppClasificada, modoAvanzado: Boolean): String?  // null = se puede marcar
fun seleccionable(app: AppClasificada, modoAvanzado: Boolean): Boolean
fun ordenParaMostrar(apps: List<AppClasificada>): List<AppClasificada>           // MALICIOSO, PREGUNTAR, BLOAT, DESCONOCIDO, CRITICO
```
JSON (`catalogo/catalogo.json`):
```json
{ "version": 1, "entradas": [
  { "paquete": "com.core.rss", "categoria": "MALICIOSO", "accion": "DESINSTALAR_USUARIO0",
    "motivo": "Proxy/relay TCP: usa la conexión del cliente como salida de terceros", "fuente": "devices/tvbox-3-rk322x" } ] }
```

## §6 Red y riesgo (`:core`, `core/red`, `core/riesgo`)
```kotlin
enum class EstadoTcp { ESTABLISHED, LISTEN, TIME_WAIT, CLOSE_WAIT, SYN_SENT, OTRO }
data class ConexionTcp(val ipLocal: String, val puertoLocal: Int, val ipRemota: String, val puertoRemoto: Int,
                       val estado: EstadoTcp, val uid: Int)
fun parseProcNetTcp(texto: String, ipv6: Boolean): List<ConexionTcp>   // puro
data class ConexionesApp(val paquetes: List<String> /* varios si el uid es compartido */, val uid: Int,
                         val conexiones: List<ConexionTcp>, val sospechosa: Boolean, val motivos: List<String>)
object Red { suspend fun conexionesPorApp(shell: DeviceShell, inventario: List<PaqueteInstalado>): List<ConexionesApp> }
enum class Senal { PERMISO_INSTALAR, PERMISO_BORRAR, PERMISO_AJUSTES_SEGUROS, ACCESIBILIDAD, SISTEMA_ACTUALIZADA,
                   INSTALADA_POR_OTRA_APP, CONEXIONES_SOSPECHOSAS }
fun senalesDeRiesgo(p: PaqueteInstalado, red: ConexionesApp?): Set<Senal>   // puro
```

## §7 Acciones y journal (`:core`, `core/acciones`)
```kotlin
sealed class Accion { abstract val paquete: String
    data class Desactivar(override val paquete: String) : Accion()            // pm disable-user --user 0
    data class Reactivar(override val paquete: String) : Accion()             // pm enable
    data class DesinstalarUsuario0(override val paquete: String) : Accion()   // pm uninstall --user 0
    data class Reinstalar(override val paquete: String) : Accion()            // cmd package install-existing
    data class Suspender(override val paquete: String) : Accion()             // pm suspend + appops RUN_ANY_IN_BACKGROUND ignore
    data class Dessuspender(override val paquete: String) : Accion()          // pm unsuspend + appops ... allow
}
fun Accion.comandos(): List<String>        // lanza IllegalArgumentException si el nombre no pasa ^[a-zA-Z0-9_.]+$
fun Accion.inversa(): Accion
fun accionPara(app: AppClasificada): Accion?  // la del catálogo; PREGUNTAR y DESCONOCIDO -> Desactivar; CRITICO -> null (#55)
data class EntradaJournal(val id: Long, val fingerprint: String, val accion: Accion, val inversa: Accion,
                          val estado: EstadoAccion, val salida: String, val fecha: java.time.Instant)
enum class EstadoAccion { PENDIENTE, OK, FALLO, RECHAZADA_PROTEGIDO, REEMPLAZADA_POR_SUSPENDER }
interface Journal { fun registrar(e: EntradaJournal): Long; fun actualizar(id: Long, estado: EstadoAccion, salida: String)
                    fun deDeco(fingerprint: String): List<EntradaJournal> }
class Ejecutor(private val catalogo: Catalogo, private val journal: Journal, private val respaldos: RespaldoStore) {
    /** Registra PENDIENTE con su inversa ANTES de ejecutar. Rechaza CRITICO. Exige respaldo (lo busca por fingerprint y
     *  `getprop ro.serialno`, como HU-03). Si el deco responde "is in whitelist", reemplaza por Suspender. Emite cada
     *  entrada PENDIENTE al empezar y con su estado final; si se corta la conexión, la que estaba en curso queda PENDIENTE. */
    fun aplicar(shell: DeviceShell, ficha: FichaDeco, acciones: List<Accion>): kotlinx.coroutines.flow.Flow<EntradaJournal>
    fun deshacer(shell: DeviceShell, ficha: FichaDeco, ids: List<Long>): kotlinx.coroutines.flow.Flow<EntradaJournal>
}
class SinRespaldo : Exception("No hay respaldo de este deco")
object FormatoJournal {   // D-24: líneas JSON que solo se agregan; una cortada se saltea
    fun registro(e: EntradaJournal): String; fun cambio(id: Long, estado: EstadoAccion, salida: String): String
    fun reconstruir(lineas: Sequence<String>): List<EntradaJournal>
}
```
`deshacer` llega con HU-06.

## §8 Asistente IA (`:core` define, `:app` implementa)
```kotlin
enum class Confianza { ALTA, MEDIA, BAJA }
data class ItemRecomendado(val paquete: String, val accion: AccionSugerida, val motivo: String, val confianza: Confianza)
data class RecomendacionLimpieza(val resumen: String, val items: List<ItemRecomendado>)
enum class Veredicto { PROBABLE_AGENTE, DUDOSA, NORMAL }
data class AnalisisApp(val paquete: String, val veredicto: Veredicto, val explicacion: String)
data class AnalisisRed(val resumen: String, val apps: List<AnalisisApp>)

interface Asistente {
    suspend fun recomendarLimpieza(ficha: FichaDeco, apps: List<AppClasificada>): Result<RecomendacionLimpieza>
    suspend fun analizarConexiones(ficha: FichaDeco, red: List<ConexionesApp>, senales: Map<String, Set<Senal>>): Result<AnalisisRed>
    fun costoEstimadoUsd(prompt: String): Double
}
sealed class AsistenteError(msg: String) : Exception(msg) {
    object SinApiKey : AsistenteError("Configurá tu API key"); object KeyInvalida : AsistenteError("Key rechazada")
    class Rechazado(val categoria: String?) : AsistenteError("Claude no respondió esta consulta")
    class Red(cause: Throwable) : AsistenteError("Sin conexión con Claude")
}
object PromptBuilder {   // puro, en :core; es lo único que arma lo que sale del celular
    fun limpieza(ficha: FichaDeco, apps: List<AppClasificada>): String
    fun conexiones(ficha: FichaDeco, red: List<ConexionesApp>, senales: Map<String, Set<Senal>>): String
}
/** Filtra lo que devolvió la IA: descarta paquetes CRITICO o que no estén instalados. Puro. */
fun sanear(r: RecomendacionLimpieza, catalogo: Catalogo, instalados: Set<String>): Pair<RecomendacionLimpieza, List<String>>
```
- `ClaudeAsistente` (`:app`): SDK oficial de Anthropic (Java), modelo `claude-opus-5-5`, salida estructurada (`output_config.format` con
  el esquema de `RecomendacionLimpieza`/`AnalisisRed`), `fallbacks: "default"` ante rechazos, chequear `stop_reason` antes de leer.

## §9 Instalación de apps propias (`:core`, `core/instalador`)
```kotlin
data class ReleaseApk(val repo: String, val version: String, val urlApk: String, val nombreAsset: String)
interface Releases { suspend fun ultimo(repo: String, asset: String? = null): Result<ReleaseApk> }   // GitHub API releases/latest
object AppsPropias {
    val LAUNCHER = "jtapiaa22/launcher_TvBox" to "com.jgx.launcher"
    val DESCARGOL = "jtapiaa22/Descargol" to "Descargol.apk"
}
object InstaladorLauncher {
    suspend fun candidatosHome(shell: DeviceShell): List<String>   // excluye FallbackHome de ajustes
    suspend fun fijarComoHome(shell: DeviceShell, original: String?): Result<Unit>  // set-home-activity + verificación con HOME + dumpsys
}
```

## §10 Descubrimiento en la red (`:core`, `core/descubrimiento`; sockets en `:adb`)
```kotlin
val PUERTOS_ADB_HABITUALES = listOf(5555, 3222, 5556, 5557, 5558, 5559, 5560, 5565, 5585, 4444, 4567, 9999, 8888, 7000, 6666)
val PUERTOS_ADB_REPASO = listOf(5555, 3222)            // se vuelven a probar al final (ARP frío, D-18)
enum class RespuestaAdb { CNXN, AUTH, STLS }
object SaludoAdb {                                   // puro
    fun paqueteCnxn(): ByteArray                     // "host::\0", versión 0x01000001, maxdata 256 KB, magic = cmd xor 0xFFFFFFFF
    fun respuesta(buf: ByteArray): RespuestaAdb?     // null si no es un adbd (valida magic)
    fun largoDatos(buf: ByteArray): Int              // uint32 LE en el byte 12
    fun nombreDesdeBanner(banner: String): String?   // ro.product.model > name > device; '_' -> ' '
}
data class Subred(val cidr: String, val hosts: List<String>)
fun esIpPrivada(ip: String): Boolean                 // 10/8, 172.16/12, 192.168/16
fun subred(ip: String, prefijo: Int): Subred?        // prefijo < 22 -> /24 propio; > 30 -> null
data class DecoEncontrado(val ip: String, val puerto: Int, val respuesta: RespuestaAdb?, val nombre: String?, val verificado: Boolean)
interface Descubridor {                              // `:adb` lo implementa con java.net.Socket
    fun buscar(subred: Subred, puertos: List<Int> = PUERTOS_ADB_HABITUALES): kotlinx.coroutines.flow.Flow<DecoEncontrado>
}
```
- La IP y el prefijo salen de la red **Wi‑Fi** del celular (`ConnectivityManager`, en `:app`); sin Wi‑Fi no se busca. Mientras
  hay Wi‑Fi, `:app` ata el proceso a esa red (`bindProcessToNetwork`), así los sockets no salen por los datos móviles (D-17).
- Orden: primero el 5555 en todos los hosts, después el resto de los puertos, **siempre en todos los hosts** (hay decos que no
  contestan en los puertos cerrados; D-16). Antes, un datagrama UDP a cada IP cada 4 ms para calentar el ARP sin ráfaga; al final,
  un repaso del 5555 y el 3222 (ARP frío; D-18). Timeout de conexión 600 ms, saludo 2 s, hasta 256 sockets a la vez (D-16).
