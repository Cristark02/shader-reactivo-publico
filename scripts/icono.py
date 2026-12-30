#!/usr/bin/env python3
"""Genera el icono de la app: un disco cortado por dos ondas (sol arriba, agua abajo).

    python3 scripts/icono.py

Escribe los dibujos vectoriales (icono adaptativo y monocromo, Android 8 o posterior), los .webp
para Android 7 y la imagen de 512 px. Para cambiar el icono, tocar los números de aquí y repetir.
Necesita inkscape y convert (ImageMagick).
"""
import math, pathlib, subprocess, tempfile

RES = pathlib.Path(__file__).resolve().parent.parent / "app/src/main/res"
C, R = 54, 27            # centro y radio en un lienzo de 108; lo seguro llega a 33 del centro
ALTO, LARGO = 3.6, 46    # altura y longitud de las ondas
CORTES = [(53, 57), (65, 69)]  # hueco de cada onda: borde de arriba y de abajo
FONDO = ("#1C2658", "#0A0F26")
PIEZAS = [("#FFD166", "#FF7A59"), ("#7BE8E0", "#35B6D9"), ("#3F8CFF", "#5B4BE0")]


def onda(x, base):
    return base + ALTO * math.sin(2 * math.pi * (x - C) / LARGO)


def pendiente(x):
    return ALTO * 2 * math.pi / LARGO * math.cos(2 * math.pi * (x - C) / LARGO)


def extremo(base, lado):
    """Punto donde la onda corta el disco, a la izquierda (-1) o a la derecha (1)."""
    dentro, fuera = C, C + lado * R
    for _ in range(60):
        x = (dentro + fuera) / 2
        if math.hypot(x - C, onda(x, base) - C) < R:
            dentro = x
        else:
            fuera = x
    return dentro


def curva(base, x0, x1, n=6):
    h = (x1 - x0) / n
    texto = ""
    for i in range(n):
        a, b = x0 + i * h, x0 + (i + 1) * h
        texto += (f"C{a + h / 3:.2f},{onda(a, base) + pendiente(a) * h / 3:.2f} "
                  f"{b - h / 3:.2f},{onda(b, base) - pendiente(b) * h / 3:.2f} {b:.2f},{onda(b, base):.2f}")
    return texto


def pieza(arriba, abajo):
    """Trozo de disco entre dos ondas; None es el borde del disco."""
    if arriba is None:
        i, d = extremo(abajo, -1), extremo(abajo, 1)
        grande = int(onda(i, abajo) + onda(d, abajo) > 2 * C)
        return f"M{i:.2f},{onda(i, abajo):.2f}A{R},{R} 0 {grande} 1 {d:.2f},{onda(d, abajo):.2f}{curva(abajo, d, i)}Z"
    i, d = extremo(arriba, -1), extremo(arriba, 1)
    texto = f"M{i:.2f},{onda(i, arriba):.2f}{curva(arriba, i, d)}"
    if abajo is None:
        return texto + f"A{R},{R} 0 0 1 {i:.2f},{onda(i, arriba):.2f}Z"
    i2, d2 = extremo(abajo, -1), extremo(abajo, 1)
    return (texto + f"A{R},{R} 0 0 1 {d2:.2f},{onda(d2, abajo):.2f}{curva(abajo, d2, i2)}"
            f"A{R},{R} 0 0 1 {i:.2f},{onda(i, arriba):.2f}Z")


trazos = [pieza(None, CORTES[0][0]), pieza(CORTES[0][1], CORTES[1][0]), pieza(CORTES[1][1], None)]
# De dónde a dónde va el degradado de cada pieza, en vertical
tramos = [(C - R, 57), (53, 69), (65, C + R)]


def vector(cuerpo):
    return ('<?xml version="1.0" encoding="utf-8"?>\n<!-- Generado por scripts/icono.py -->\n'
            '<vector xmlns:android="http://schemas.android.com/apk/res/android"\n'
            '    xmlns:aapt="http://schemas.android.com/aapt"\n'
            '    android:width="108dp"\n    android:height="108dp"\n'
            '    android:viewportWidth="108"\n    android:viewportHeight="108">\n' + cuerpo + "</vector>\n")


def relleno(trazo, y0, y1, colores):
    return (f'    <path android:pathData="{trazo}">\n        <aapt:attr name="android:fillColor">\n'
            f'            <gradient android:type="linear" android:startX="0" android:startY="{y0}" android:endX="0" android:endY="{y1}"\n'
            f'                android:startColor="{colores[0]}" android:endColor="{colores[1]}" />\n'
            '        </aapt:attr>\n    </path>\n')


CUADRO = "M0,0h108v108h-108z"
dibujables = RES / "drawable"
(dibujables / "ic_launcher_background.xml").write_text(vector(relleno(CUADRO, 0, 108, FONDO)))
(dibujables / "ic_launcher_foreground.xml").write_text(
    vector("".join(relleno(t, *y, c) for t, y, c in zip(trazos, tramos, PIEZAS))))
(dibujables / "ic_launcher_monochrome.xml").write_text(
    vector("".join(f'    <path android:fillColor="#FFFFFFFF" android:pathData="{t}" />\n' for t in trazos)))


def svg(forma):
    """Lo mismo para las imágenes: solo el centro (72 de 108), que es lo que enseña Android."""
    partes = [(forma, (0, 108), FONDO)] + list(zip([f'<path d="{t}"' for t in trazos], tramos, PIEZAS))
    grados = "".join(f'<linearGradient id="g{n}" gradientUnits="userSpaceOnUse" x1="0" y1="{y[0]}" x2="0" y2="{y[1]}">'
                     f'<stop offset="0" stop-color="{c[0]}"/><stop offset="1" stop-color="{c[1]}"/></linearGradient>'
                     for n, (_, y, c) in enumerate(partes))
    cuerpo = "".join(f'{f} fill="url(#g{n})"/>' for n, (f, _, _) in enumerate(partes))
    return f'<svg xmlns="http://www.w3.org/2000/svg" viewBox="18 18 72 72" width="72" height="72"><defs>{grados}</defs>{cuerpo}</svg>'


FORMAS = {"ic_launcher": '<rect x="21" y="21" width="66" height="66" rx="15"',
          "ic_launcher_round": '<circle cx="54" cy="54" r="33"',
          "tienda": '<rect x="18" y="18" width="72" height="72"'}
with tempfile.TemporaryDirectory() as tmp:
    for nombre, forma in FORMAS.items():
        origen, grande = f"{tmp}/{nombre}.svg", f"{tmp}/{nombre}.png"
        pathlib.Path(origen).write_text(svg(forma))
        subprocess.run(["inkscape", origen, "-w", "1024", "-h", "1024", "-o", grande], check=True, capture_output=True)
        if nombre == "tienda":
            salidas = [(512, RES.parent / "ic_launcher-playstore.png")]
        else:
            salidas = [(48 * k // 2, RES / f"mipmap-{d}/{nombre}.webp")
                       for d, k in dict(mdpi=2, hdpi=3, xhdpi=4, xxhdpi=6, xxxhdpi=8).items()]
        for lado, salida in salidas:
            subprocess.run(["convert", grande, "-resize", f"{lado}x{lado}", "-strip", "-define", "webp:lossless=true", str(salida)], check=True)
