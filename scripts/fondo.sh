#!/usr/bin/env bash
# Mide la fluidez en el fondo de verdad, si Shader Reactivo ya está puesto. No lo pone ni lo quita.
#
#   scripts/fondo.sh water_turbulence:30 auroras:45     shader:límite de imágenes por segundo
#
# Cada caso enseña la pantalla de inicio unos segundos (SEGUNDOS=5), sin hacer capturas, y luego
# tapa el fondo 2 s. Columnas: imágenes por segundo a la vista, imágenes dibujadas con el fondo
# tapado y segundos que ha avanzado la animación mientras tanto (tienen que ser 0).
# Al acabar, también si falla, deja el shader y el límite que hubiera.
set -uo pipefail
PAQUETE=dev.shaderreactivo
error() { echo "fondo.sh: $*" >&2; exit 1; }
[ $# -gt 0 ] || { sed -n '2,10p' "$0"; exit 2; }
fondo=$(adb shell dumpsys wallpaper)
[[ $fondo == *"mWallpaperComponent=ComponentInfo{$PAQUETE/"* ]] || error "Shader Reactivo no está puesto de fondo"
energia=$(adb shell dumpsys power); ventanas=$(adb shell dumpsys window)
[[ $energia == *mWakefulness=Awake* && $ventanas == *isKeyguardShowing=false* ]] || error "el móvil está bloqueado"

ajustes=$(adb shell run-as $PAQUETE cat shared_prefs/wallpaper_prefs.xml)
previo=$(sed -n 's|.*name="active_wallpaper_id">\([^<]*\)<.*|\1|p' <<<"$ajustes")
limite=$(sed -n 's|.*name="limite_fps" value="\([0-9]*\)".*|\1|p' <<<"$ajustes")
[ -n "$previo" ] || error "no se sabe qué shader hay puesto"
poner() {
  adb shell am start -W -f 0x10008000 -n $PAQUETE/com.example.shaderwallpaper.FondoActivity \
    --es fondo "$1" --ei limite "$2" >/dev/null
}
registro=$(mktemp)
adb logcat -T 1 -s LiveWallpaperService FondoActivity WallpaperRenderer >"$registro" & oyente=$!
restaurar() {
  poner "$previo" "${limite:-0}"; sleep 1; adb shell input keyevent HOME
  kill "$oyente" 2>/dev/null; rm -f "$registro"
}
trap restaurar EXIT

printf '%-26s%6s%9s%9s%9s\n' shader límite fps tapado avance
for caso in "$@"; do
  s=${caso%:*} l=${caso#*:}
  [[ $s =~ ^[A-Za-z0-9_]+$ && $l =~ ^(30|45|60)$ ]] || error "caso no válido: $caso"
  poner "$s" "$l"; sleep 1.5
  adb shell input keyevent HOME; sleep "${SEGUNDOS:-5}"
  poner "$s" "$l"; sleep 2
  adb shell input keyevent HOME; sleep 1
  grep -E 'Falla|sin imagen' "$registro" >&2
  python3 - "$registro" "$s" "$l" <<'P'
import re, sys
v = [(m[1], float(m[2]), int(m[3]), int(m[4])) for m in
     re.finditer(r'(VISIBLE|OCULTO) fase=(\S+) imagenes=(\d+) ms=(\d+)', open(sys.argv[1], errors='replace').read())]
if len(v) < 2 or v[-2][0] != 'OCULTO' or v[-1][0] != 'VISIBLE':
    sys.exit(f'fondo.sh: registro inesperado: {v[-3:]}')
o, w = v[-2:]
print(f'{sys.argv[2]:26}{sys.argv[3]:>6}{o[2] * 1000 / o[3]:9.1f}{w[2]:9}{w[1] - o[1]:9.3f}')
P
done
