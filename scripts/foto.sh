#!/usr/bin/env bash
# Captura un shader en la pantalla de pruebas y la guarda en capturas/<shader>/<nombre>.png
#
#   scripts/foto.sh balatro original t=12
#   scripts/foto.sh balatro noche t=12 u_dark=1 u_charging=1
#
# Sin «t» la animación corre. Los estados que no se pasen quedan en reposo.
# Shaders rotos a propósito: _roto_compila y _roto_enlaza. Con ellos hace falta ADMITE_FALLO=1.
# El shader _estado enseña en color los valores que recibe (ver PruebaShaderActivity).
# El shader _sol enseña la noche, la altura y la dirección del sol, y la hora.
# El shader _reacciones enseña los colores y el ritmo que aplica el motor.
# RECREAR=1 tira y rehace el contexto de OpenGL antes de la captura.
# ANIMAR=1 pasa el estado por el motor, como en el fondo: arranca en reposo, cambia al pedido y
# captura con la transición ya terminada. Con u_unlock_age=0 arranca bloqueado y desbloquea entonces.
# REAL=1 no simula nada: usa el estado de verdad del móvil.
# APAGADAS=dark,torch apaga esas reacciones, como con sus interruptores.
# AJUSTES=1 carga los ajustes guardados en la app, igual que hace el fondo.
# PALETA=aero pone esa paleta ya hecha (aero, azul, bosque… ver Paletas.kt), en claro y en oscuro.
# COLORES=water_color:AA0000,light_color:FFFFFF cambia colores sueltos, también en los dos.
# ESCALA=0.5 dibuja a esa parte de la resolución en vez de a la del .json.
# FPS=45 limita las imágenes por segundo, como el fondo.
# ANCHO=1080 guarda la captura entera, para ver el detalle fino (por defecto, 400).
# DESTINO=carpeta guarda en otro sitio.
#
# Sale con error, y sin guardar nada, si el móvil está bloqueado, el shader falla,
# la pantalla de pruebas no está delante o la imagen es de un solo color.
set -uo pipefail
cd "$(dirname "$0")/.." || exit 1

[ $# -ge 2 ] || { sed -n '2,26p' "$0"; exit 2; }
shader=$1 nombre=$2; shift 2
ACTIVIDAD=com.example.shaderwallpaper.PruebaShaderActivity
error() { echo "foto.sh: $*" >&2; exit 1; }

[[ $shader =~ ^[A-Za-z0-9_]+$ ]] || error "nombre de shader no válido: $shader"
[[ $nombre =~ ^[A-Za-z0-9_-]+$ ]] || error "nombre de captura no válido: $nombre"
extras=()
for par in "$@"; do
  [[ $par =~ ^([a-z_]+)=(-?[0-9]+(\.[0-9]+)?)$ ]] || error "se esperaba clave=número: $par"
  extras+=(--ef "${BASH_REMATCH[1]}" "${BASH_REMATCH[2]}")
done
[ "${RECREAR:-0}" = 1 ] && extras+=(--ez recrear true)
[ "${ANIMAR:-0}" = 1 ] && extras+=(--ez animar true)
[ "${REAL:-0}" = 1 ] && extras+=(--ez real true)
[ "${AJUSTES:-0}" = 1 ] && extras+=(--ez ajustes true)
[ -n "${ESCALA:-}" ] && extras+=(--ef escala "$ESCALA")
[ -n "${FPS:-}" ] && extras+=(--ei fps "$FPS")
[ -n "${PALETA:-}" ] && extras+=(--es paleta "$PALETA")
[ -n "${COLORES:-}" ] && extras+=(--es colores "$COLORES")
[ -n "${APAGADAS:-}" ] && extras+=(--es apagadas "$APAGADAS")

# Se guarda la salida antes de buscar: con pipefail, «adb … | grep -q» puede fallar al azar
foco() { adb shell dumpsys window | grep 'mCurrentFocus='; }
libre() {
  local energia ventanas
  energia=$(adb shell dumpsys power); ventanas=$(adb shell dumpsys window)
  [[ $energia == *mWakefulness=Awake* && $ventanas == *isKeyguardShowing=false* ]]
}
delante() { [[ $(foco) == *"dev.shaderreactivo/$ACTIVIDAD"* ]]; }

for _ in $(seq 12); do libre && break; sleep 5; done
libre || error "el móvil está bloqueado o con la pantalla apagada"

# Tras instalar con la app abierta, Android muestra un aviso y luego la relanza por su cuenta,
# tapando la pantalla de pruebas. Se espera a que acabe y, si aun así la tapa, se reintenta.
for _ in $(seq 20); do [[ $(foco) == *PackageUpdateActivity* ]] || break; sleep 0.5; done

# Sin «-S»: cerrar la app a la fuerza puede quitar el fondo si es el que está puesto.
# 0x10008000 vacía la tarea y abre una pantalla nueva.
aviso=""
for intento in 1 2 3; do
  ficha="f$$-$RANDOM"
  adb shell am start -W -f 0x10008000 -n "dev.shaderreactivo/$ACTIVIDAD" \
    --es shader "$shader" --es ficha "$ficha" ${extras[@]+"${extras[@]}"} >/dev/null || error "no se abre la pantalla de pruebas"
  for i in $(seq 40); do
    aviso=$(adb logcat -d -s PruebaShader | grep -E "(LISTO|FALLO) $ficha" | tail -1)
    [ -n "$aviso" ] && break
    [ "$i" -gt 4 ] && ! delante && break
    sleep 0.5
  done
  [ -n "$aviso" ] && delante && break
  echo "foto.sh: otra pantalla ha tapado la de pruebas o no hay imagen (intento $intento)" >&2
done
[ -n "$aviso" ] || error "$shader no ha dibujado nada"
if [[ $aviso == *FALLO* ]]; then
  echo "foto.sh: ${aviso#*: }" >&2
  [ "${ADMITE_FALLO:-0}" = 1 ] || exit 1
fi

sleep 1  # que termine la animación de apertura
[ "${ANIMAR:-0}" = 1 ] && sleep 4
tmp=$(mktemp --suffix=.png); trap 'rm -f "$tmp"' EXIT
delante || error "la pantalla de pruebas no está en primer plano"
adb exec-out screencap -p >"$tmp"
delante || error "la pantalla de pruebas ha dejado de estar en primer plano"

variacion=$(convert "$tmp" -colorspace Gray -format '%[fx:standard_deviation]' info:) || error "la captura no es una imagen"
awk -v v="$variacion" 'BEGIN { exit !(v > 0.002) }' || error "$shader sale de un solo color"

salida=${DESTINO:-capturas/$shader}/$nombre.png
mkdir -p "$(dirname "$salida")"
convert "$tmp" -resize "${ANCHO:-400}x" -strip "$salida" || error "no se puede guardar $salida"
echo "$salida"
