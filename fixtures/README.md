# Fixtures (datos de prueba)

Salidas reales de decos, **saneadas** con `tools/capturar-fixtures.py` (serie, ID del chip, MAC, IPs privadas → `192.168.0.x`, IPv6 nativas →
`2001:db8::1`, DNS, SSID, Bluetooth y cuentas tachados; el loopback `127.x` se deja). Solo se capturan comandos de lectura. **Las apps de terceros que no están en el catálogo se quitan** de todos los
archivos: dicen qué usa el cliente y no sirven para probar nada (quedan las que instala la optimización y los malware conocidos). Los `settings` de los respaldos no se usan porque tienen
datos de la casa del cliente. `FixturesPrivacidadTest` falla si se cuela algo.

| Carpeta | Origen | Qué sirve para probar |
|---|---|---|
| `tb009ka-hisilicon/` | Captura en vivo 2027-01-01 (deco ya optimizado) | Versión falsa (dice 12.1, SDK 28), RAM por zoneinfo (262144 páginas = 1024 MB), HOME, paquetes desactivados, `hiRMService` en accesibilidad, ADB en 3222 por tcp6, un LISTEN root en 40000. `dumpsys-packages.txt` y `packages-s.txt` sumados en HU-04 (versión, fechas, permisos) |
| `d9pro-hisilicon/` | Respaldo `tv-backup-d9pro` (2026-11-17, antes de optimizar) | `getprop` y `pm list packages -f` de la D9 PRO 5G. Ojo: su `ro.product.name` dice `TB009KA` (misma familia de hardware rebrandeada, ver `devices/tb009ka-hisilicon`); las apps del fabricante se llaman `com.hisilicon.*` y no `com.hivendor.*` |
| `flowbox-f1-amlogic/` | Captura en vivo 2027-01-01 (Flow de SkyworthDigital, Amlogic, Android 12 / SDK 31) | Un Android TV **honesto**: versión y RAM verdaderas (`MemTotal` 1938 MB contra 2048 MB en `zoneinfo`), `ro.adb.secure=1`, HOME con el JGX Launcher y `FallbackHome`, paquetes de sistema de Flow y Skyworth |
| `sintetico-mbox-rk322x/` | **Sintético**, armado con los datos de `devices/mbox-rk322x/README.md` | Datos falseados: declara 14.0 con SDK 25 y `MemTotal` de 8 GB contra ~1 GB en `zoneinfo`; `ro.adb.secure=0`. Solo `getprop`, `meminfo`, `zoneinfo` y `wm` |
| `sintetico-tvbox3-infeccion/` | **Sintético**, armado con los datos de `devices/tvbox-3-rk322x/README.md` | Patrón de `com.core.rss`: 6 conexiones permanentes de un uid a puertos 142–180; ADB (5555) y Play Services (443) como conexiones normales |

La MBOX real no tiene respaldo: si aparece una caja así, se captura y reemplaza al sintético.

Agregar una caja: `python -I tools/capturar-fixtures.py capturar <ip:puerto> <modelo-chip> --adb <ruta adb>` y revisar el diff.
