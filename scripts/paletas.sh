#!/usr/bin/env bash
# Dibuja fondos con las paletas ya hechas, en claro (c) y en oscuro (o), y las trae al PC.
#
#   scripts/paletas.sh /tmp/p                     todos los fondos con colores, todas las paletas
#   scripts/paletas.sh /tmp/p balatro aero        solo esos fondos
#   PALETAS=original,azul scripts/paletas.sh /tmp/p balatro
#
# Deja /tmp/p/<fondo>_<c|o>_<paleta>.jpg y una hoja por fondo, /tmp/p/hoja_<fondo>.jpg: arriba en
# claro y abajo en oscuro, con las paletas en el orden del menú.
set -uo pipefail
cd "$(dirname "$0")/.." || exit 1
PAQUETE=dev.shaderreactivo
error() { echo "paletas.sh: $*" >&2; exit 1; }
[ $# -ge 1 ] || { sed -n '2,10p' "$0"; exit 2; }
destino=$1; shift
shaders=("$@")
[ $# -gt 0 ] || for f in $(grep -lE '"type": "(color|tint)"' app/src/main/assets/shaders/*.json); do shaders+=("$(basename "$f" .json)"); done
for s in "${shaders[@]}"; do [[ $s =~ ^[A-Za-z0-9_]+$ ]] || error "nombre no válido: $s"; done

energia=$(adb shell dumpsys power); ventanas=$(adb shell dumpsys window)
[[ $energia == *mWakefulness=Awake* && $ventanas == *isKeyguardShowing=false* ]] || error "el móvil está bloqueado"

registro=$(mktemp)
limpiar() {
  [ -n "${oyente:-}" ] && kill "$oyente" 2>/dev/null
  adb shell run-as $PAQUETE rm -rf files/paletas
  rm -f "$registro"
}
trap limpiar EXIT
adb shell run-as $PAQUETE rm -rf files/paletas
adb logcat -T 1 -s HojaPaletas >"$registro" & oyente=$!
lista=$(IFS=,; echo "${shaders[*]}")
adb shell am start -W -f 0x10008000 -n $PAQUETE/com.example.shaderwallpaper.HojaPaletasActivity \
  --es shaders "$lista" --es paletas "${PALETAS:-,}" >/dev/null || error "no se abre"
for _ in $(seq 400); do
  grep -q ' FIN' "$registro" && break
  sleep 1
  [[ $(adb shell dumpsys window | grep mCurrentFocus=) == *HojaPaletasActivity* ]] || { sleep 2; grep -q ' FIN' "$registro" || error "ha dejado de estar en pantalla"; }
done
grep -q ' FIN' "$registro" || error "no ha terminado"
grep FALLO "$registro" >&2 && exit 1

mkdir -p "$destino" || exit 1
adb exec-out run-as $PAQUETE tar -c -C files/paletas . | tar -x -m -C "$destino" || error "no se pueden traer"
todas=(original aero dorfic noche azul cielo oceano hielo atardecer melocoton fuego arena verde menta bosque lima rosa lavanda vino neon grafito cafe perla tinta)
hoja() {
  local s=$1 filas=0 hay modo p f imagenes=()
  for modo in c o; do
    hay=0
    for p in "${todas[@]}"; do
      f=$destino/${s}_${modo}_$p.jpg
      [ -f "$f" ] && [[ -z ${PALETAS:-} || ,${PALETAS,,}, == *,$p,* ]] && { imagenes+=("$f"); hay=1; }
    done
    filas=$((filas + hay))
  done
  montage -limit thread 1 "${imagenes[@]}" -depth 8 -tile "x$filas" -geometry 100x+3+3 "$destino/hoja_$s.jpg"
  echo "$destino/hoja_$s.jpg"
}
# Varias a la vez, dejando libre parte del ordenador
for s in "${shaders[@]}"; do
  while [ "$(jobs -rp | wc -l)" -gt $(($(nproc) / 2)) ]; do sleep 0.05; done
  hoja "$s" &
done
# No un «wait» a secas: también esperaría al que lee el registro
for t in $(jobs -rp); do [ "$t" = "$oyente" ] || wait "$t"; done
