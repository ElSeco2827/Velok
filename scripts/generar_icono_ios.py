"""Genera el ícono de Velok para iOS (PNG de 1024x1024, sin transparencia).

Toma los trazos de docs/diseno/logo_velok.svg sin modificarlos, los rellena de verde lima sobre el
fondo oscuro de la app y sobrescribe:

    iosApp/iosApp/Assets.xcassets/AppIcon.appiconset/app-icon-1024.png

Qué necesita:
    - Python 3.10 o posterior.
    - Google Chrome (convierte el vector en imagen). Se busca en su carpeta habitual de Windows, Mac
      y Linux; si está en otra, indicarla en la variable de entorno CHROME.
    - Pillow (quita la transparencia):  python -m pip install pillow

Cómo ejecutarlo, desde la raíz del proyecto:
    Windows:  python scripts/generar_icono_ios.py
    Mac:      python3 scripts/generar_icono_ios.py

El ícono de Android no necesita este script: es un vector (ver CLAUDE.md).
"""

import os
import re
import shutil
import subprocess
import sys
import tempfile
from pathlib import Path

from PIL import Image

RAIZ = Path(__file__).resolve().parent.parent
LOGO = RAIZ / "docs/diseno/logo_velok.svg"
SALIDA = RAIZ / "iosApp/iosApp/Assets.xcassets/AppIcon.appiconset/app-icon-1024.png"

LADO = 1024
ANCHO_AGUILA = 780
COLOR_AGUILA = "#D3FA6E"
COLOR_FONDO = "#171819"

# Espacio que ocupa el águila dentro del SVG: izquierda, arriba, derecha, abajo.
CAJA = (0.24, 0.5, 301.0, 138.5)


def buscar_chrome() -> str:
    candidatos = [
        os.environ.get("CHROME"),
        r"C:\Program Files\Google\Chrome\Application\chrome.exe",
        r"C:\Program Files (x86)\Google\Chrome\Application\chrome.exe",
        "/Applications/Google Chrome.app/Contents/MacOS/Google Chrome",
        shutil.which("google-chrome"),
    ]
    for ruta in candidatos:
        if ruta and Path(ruta).is_file():
            return ruta
    sys.exit("No se encontró Google Chrome. Indica su ruta en la variable de entorno CHROME.")


def armar_pagina() -> str:
    trazos = re.findall(r'\sd="([^"]+)"', LOGO.read_text(encoding="utf-8"))
    if not trazos:
        sys.exit(f"No se encontraron trazos en {LOGO}")
    izquierda, arriba, derecha, abajo = CAJA
    escala = ANCHO_AGUILA / (derecha - izquierda)
    x = LADO / 2 - escala * (izquierda + derecha) / 2
    y = LADO / 2 - escala * (arriba + abajo) / 2
    paths = "".join(f'<path d="{trazo}"/>' for trazo in trazos)
    return (
        f'<!doctype html><body style="margin:0;background:{COLOR_FONDO}">'
        f'<svg style="display:block" width="{LADO}" height="{LADO}">'
        f'<rect width="{LADO}" height="{LADO}" fill="{COLOR_FONDO}"/>'
        f'<g transform="translate({x},{y}) scale({escala})" fill="{COLOR_AGUILA}">{paths}</g></svg>'
    )


def main() -> None:
    chrome = buscar_chrome()
    with tempfile.TemporaryDirectory(ignore_cleanup_errors=True) as temporal:
        carpeta = Path(temporal).resolve()
        pagina = carpeta / "icono.html"
        captura = carpeta / "icono.png"
        pagina.write_text(armar_pagina(), encoding="utf-8")
        subprocess.run(
            [
                chrome,
                "--headless=new",
                "--disable-gpu",
                "--hide-scrollbars",
                "--force-device-scale-factor=1",
                "--force-color-profile=srgb",
                f"--user-data-dir={carpeta / 'perfil'}",
                f"--window-size={LADO},{LADO}",
                f"--screenshot={captura}",
                pagina.as_uri(),
            ],
            check=True,
            capture_output=True,
            timeout=90,
        )
        with Image.open(captura) as imagen:
            if imagen.size != (LADO, LADO):
                sys.exit(f"Chrome generó una imagen de {imagen.size}; se esperaba {LADO}x{LADO}.")
            # Apple rechaza los íconos con transparencia: se guarda en RGB, sin canal alfa.
            imagen.convert("RGB").save(SALIDA, optimize=True)
    print(f"Ícono generado: {SALIDA}")


if __name__ == "__main__":
    main()
