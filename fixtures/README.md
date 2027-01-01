# Fixtures (datos de prueba)

Salidas reales de decos, **saneadas** con `tools/capturar-fixtures.py` (serie, MAC, IPs privadas → `192.168.0.x`, DNS, SSID,
Bluetooth y cuentas tachados). Solo se capturan comandos de lectura. Los `settings` de los respaldos no se usan porque tienen
datos de la casa del cliente. `FixturesPrivacidadTest` falla si se cuela algo.

| Carpeta | Origen | Qué sirve para probar |
|---|---|---|
| `tb009ka-hisilicon/` | Captura en vivo 2027-01-01 (deco ya optimizado) | Versión falsa (dice 12.1, SDK 28), RAM por zoneinfo (262144 páginas = 1024 MB), HOME, paquetes desactivados, `hiRMService` en accesibilidad, ADB en 3222 por tcp6, un LISTEN root en 40000 |
| `d9pro-hisilicon/` | Respaldo `tv-backup-d9pro` (2026-11-17, antes de optimizar) | `getprop` y `pm list packages -f` de la D9 PRO 5G |
| `sintetico-tvbox3-infeccion/` | **Sintético**, armado con los datos de `devices/tvbox-3-rk322x/README.md` | Patrón de `com.core.rss`: 6 conexiones permanentes de un uid a puertos 142–180; ADB (5555) y Play Services (443) como conexiones normales |

Agregar una caja: `python -I tools/capturar-fixtures.py capturar <ip:puerto> <modelo-chip> --adb <ruta adb>` y revisar el diff.
