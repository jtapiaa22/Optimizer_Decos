# Copyright (c) 2027 TADevStudio. Todos los derechos reservados.
"""
Captura salidas reales de un deco (solo comandos de LECTURA) y las guarda saneadas en fixtures/<nombre>/,
para usarlas en los tests de :core. También sanea respaldos viejos (tv-backup-*).

Uso:
  python -I tools/capturar-fixtures.py capturar <ip:puerto> <nombre> [--adb <ruta adb>] [--solo a.txt,b.txt]
  python -I tools/capturar-fixtures.py sanear <carpeta-respaldo> <nombre>

Qué se tacha (RNF-04): números de serie, MAC, IPs privadas (se reemplazan por 192.168.0.x), SSID, nombres de
Bluetooth, android_id, ID del chip, DNS/gateway y cuentas. Las apps de terceros que no están en el catálogo se quitan de
todos los archivos: dicen qué usa el cliente (cámaras, servicios), no sirven para probar nada. Revisá igual el resultado
antes de commitear.

--solo captura y escribe solo esos archivos (para sumar uno a un fixture sin pisar los demás). Igual lee
`pm list packages -3` para saber qué apps del cliente quitar.
"""

import json
import os
import re
import subprocess
import sys

RAIZ = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))

# Comandos de solo lectura. Nombre de archivo -> comando de adb shell.
COMANDOS = {
    "getprop.txt": "getprop",
    "packages-f.txt": "pm list packages -f",
    "packages-disabled.txt": "pm list packages -d",
    "packages-3.txt": "pm list packages -3",
    "packages-U.txt": "pm list packages -U",
    "packages-i.txt": "pm list packages -i",
    "packages-s.txt": "pm list packages -s",
    "dumpsys-packages.txt": "dumpsys package packages",
    "zoneinfo.txt": "cat /proc/zoneinfo",
    "meminfo.txt": "cat /proc/meminfo",
    "net-tcp.txt": "cat /proc/net/tcp",
    "net-tcp6.txt": "cat /proc/net/tcp6",
    "accesibilidad.txt": "settings get secure enabled_accessibility_services",
    "home.txt": "cmd package query-activities -a android.intent.action.MAIN -c android.intent.category.HOME",
    "wm-size.txt": "wm size",
    "wm-density.txt": "wm density",
}

CLAVES_PRIVADAS = re.compile(
    # "mac" solo como palabra (wifi.mac, mac_address, macaddr), para no tachar ro.dolby.dmacert ni wlan.driver.*
    r"serial|(?:^|[._\[])mac(?:addr|_address)?(?=[._\]]|$)|macaddr|ssid|bssid|imei|meid|android_id|bluetooth_(address|name)|"
    r"bt\.name|net\.bt|ethaddr|wifiaddr|hostname|\.dns|dhcp|gateway|ipaddress|ipv6addr|account|password|token|chipid|cpuid|deviceid|device_id",
    re.I,
)
MAC = re.compile(r"\b[0-9a-f]{2}(?::[0-9a-f]{2}){5}\b", re.I)
# 127.x (loopback) no es dato privado: se deja como está.
IP_PRIVADA = re.compile(r"\b(?:10|192\.168|172\.(?:1[6-9]|2\d|3[01]))(?:\.\d{1,3}){2,3}\b")


def hex_le_a_ip(h):
    b = bytes.fromhex(h)
    return ".".join(str(x) for x in reversed(b))


def ip_a_hex_le(ip):
    return "".join(f"{int(x):02X}" for x in reversed(ip.split(".")))


def es_privada(ip):
    a, b = (int(x) for x in ip.split(".")[:2])
    return a == 10 or (a == 172 and 16 <= b <= 31) or (a == 192 and b == 168)


def tapar_ipv4_hex(h):
    """IPv4 en hex little-endian: si es privada pasa a 192.168.0.<último octeto>."""
    ip = hex_le_a_ip(h)
    return ip_a_hex_le("192.168.0." + ip.split(".")[-1]) if es_privada(ip) else h


# IPv6 en /proc/net/tcp6: 32 hex. Las nativas (globales o fe80::) pueden llevar la MAC adentro (EUI-64): se reemplazan
# por 2001:db8::1 (rango de documentación). Se dejan :: , ::1 y las IPv4 mapeadas (con la IPv4 saneada).
IPV6_CERO = "0" * 32
IPV6_LOOPBACK = "00000000000000000000000001000000"
IPV4_MAPEADA = "0000000000000000FFFF0000"
IPV6_DOC = "B80D0120000000000000000001000000"


def tapar_ipv6_hex(h):
    if h in (IPV6_CERO, IPV6_LOOPBACK):
        return h
    if h.startswith(IPV4_MAPEADA):
        return IPV4_MAPEADA + tapar_ipv4_hex(h[24:])
    return IPV6_DOC


def sanear_tcp(texto):
    # tcp: "0A04A8C0:0CD2" (IPv4 en hex little-endian); tcp6: 32 hex + ":" + puerto
    texto = re.sub(r"(?<![0-9A-F])([0-9A-F]{32}):", lambda m: tapar_ipv6_hex(m.group(1)) + ":", texto)
    return re.sub(r"(?<![0-9A-F])([0-9A-F]{8}):(?=[0-9A-F]{4}\b)", lambda m: tapar_ipv4_hex(m.group(1)) + ":", texto)


def sanear(nombre, texto):
    texto = texto.replace("﻿", "").replace("\r\n", "\n")
    if nombre.startswith("net-tcp"):
        return sanear_tcp(texto)
    if nombre.startswith("dumpsys"):
        # Sin tachar por clave: los permisos (GET_ACCOUNTS, READ_PHONE_STATE…) no son datos privados. Sí MAC e IPs.
        return IP_PRIVADA.sub("192.168.0.1", MAC.sub("00:00:00:00:00:00", texto))
    lineas = []
    for l in texto.split("\n"):
        clave = l.split("]:")[0] if l.startswith("[") else l.split("=")[0]
        if CLAVES_PRIVADAS.search(clave) and not clave.startswith("package:"):
            l = (clave + "]: [REDACTADO]") if l.startswith("[") else (clave + "=REDACTADO")
        l = MAC.sub("00:00:00:00:00:00", l)
        l = IP_PRIVADA.sub("192.168.0.1", l)
        lineas.append(l)
    return "\n".join(lineas)


def catalogados():
    """Nombres exactos y prefijos (terminados en .*) del catálogo."""
    with open(os.path.join(RAIZ, "catalogo", "catalogo.json"), encoding="utf-8") as f:
        nombres = [e["paquete"] for e in json.load(f)["entradas"]]
    return {n for n in nombres if not n.endswith("*")}, [n[:-1] for n in nombres if n.endswith("*")]


def en_catalogo(paquete, exactos, prefijos):
    return paquete in exactos or any(paquete.startswith(p) for p in prefijos)


def quitar_apps_del_cliente(archivos):
    """Saca de todos los archivos las apps de terceros (pm list packages -3) que no están en el catálogo."""
    terceros = re.findall(r"^package:(\S+)", archivos.get("packages-3.txt", ""), re.M)
    exactos, prefijos = catalogados()
    quitar = {p for p in terceros if not en_catalogo(p, exactos, prefijos)}
    if not quitar:
        return archivos
    patron = re.compile(r"(?<![\w.])(" + "|".join(re.escape(p) for p in sorted(quitar, key=len, reverse=True)) + r")(?![\w.])")
    limpio = {}
    for nombre, texto in archivos.items():
        if nombre.startswith("packages-"):
            texto = "\n".join(l for l in texto.split("\n") if not patron.search(l))
        elif nombre.startswith("dumpsys"):
            texto = quitar_bloques(texto, patron)
        elif nombre == "accesibilidad.txt":
            texto = ":".join(s for s in texto.strip().split(":") if s and not patron.search(s)) + "\n"
        limpio[nombre] = texto
    print(f"{len(quitar)} apps de terceros fuera del catálogo quitadas")
    return limpio


BLOQUE = re.compile(r"^  Package \[([^\]]+)\]")


def quitar_bloques(texto, patron):
    """dumpsys package: saca el bloque "  Package [x]" de cada app quitada y cualquier otra línea que la nombre."""
    salida, saltando = [], False
    for l in texto.split("\n"):
        m = BLOQUE.match(l)
        if m:
            saltando = bool(patron.fullmatch(m.group(1)))
        elif saltando and (l.startswith("   ") or not l.strip()):
            continue
        else:
            saltando = False
        if not saltando and not patron.search(l):
            salida.append(l)
    return "\n".join(salida)


def guardar(nombre_fixture, archivos, solo=None):
    archivos = quitar_apps_del_cliente(archivos)
    if solo:
        archivos = {k: v for k, v in archivos.items() if k in solo}
    destino = os.path.join(RAIZ, "fixtures", nombre_fixture)
    os.makedirs(destino, exist_ok=True)
    for nombre, texto in archivos.items():
        with open(os.path.join(destino, nombre), "w", encoding="utf-8", newline="\n") as f:
            f.write(sanear(nombre, texto))
    print(f"{len(archivos)} archivos en {destino}")


def capturar(destino_adb, nombre, adb, solo=None):
    archivos = {}
    for archivo, cmd in COMANDOS.items():
        if solo and archivo not in solo and archivo != "packages-3.txt":
            continue
        r = subprocess.run([adb, "-s", destino_adb, "shell", cmd], capture_output=True, text=True, encoding="utf-8", errors="replace")
        archivos[archivo] = r.stdout if r.returncode == 0 else f"# exit {r.returncode}\n{r.stdout}{r.stderr}"
    guardar(nombre, archivos, solo)


def sanear_respaldo(carpeta, nombre):
    archivos = {}
    for f in sorted(os.listdir(carpeta)):
        if f.endswith(".txt") and not f.startswith("settings-"):  # los settings tienen datos de la casa: no se usan
            with open(os.path.join(carpeta, f), encoding="utf-8", errors="replace") as fh:
                archivos[f] = fh.read()
    guardar(nombre, archivos)


if __name__ == "__main__":
    a = sys.argv[1:]
    adb = a[a.index("--adb") + 1] if "--adb" in a else "adb"
    if len(a) >= 3 and a[0] == "capturar":
        solo = set(a[a.index("--solo") + 1].split(",")) if "--solo" in a else None
        capturar(a[1], a[2], adb, solo)
    elif len(a) >= 3 and a[0] == "sanear":
        sanear_respaldo(a[1], a[2])
    else:
        print(__doc__)
        sys.exit(1)
