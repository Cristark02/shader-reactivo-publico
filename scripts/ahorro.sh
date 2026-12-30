#!/usr/bin/env bash
# Prueba el ahorro de batería en el fondo de verdad, si Shader Reactivo ya está puesto, y enseña el
# registro. Dura unos 20 s y no hace capturas.
#
#   scripts/ahorro.sh lento      15 imágenes por segundo
#   scripts/ahorro.sh parar      se para («QUIETO») y al final sigue
#   FONDO=cristal scripts/ahorro.sh parar  con otro fondo, y al final vuelve el que había
#   SEGUNDOS=40 scripts/ahorro.sh parar    empezando 20 s antes de un cuarto de hora, se ve también
#                                          que redibuja (dos «QUIETO»)
#
# Simula que se desenchufa el móvil y activa el ahorro. Al acabar, también si falla, restaura el
# cable, el ahorro, el modo oscuro (Android lo fuerza en ahorro) y los ajustes de la app. No se ejecuta si el ahorro ya estaba
# activado.
set -uo pipefail
cd "$(dirname "$0")/.." || exit 1
error() { echo "ahorro.sh: $*" >&2; exit 1; }
[[ ${1:-} =~ ^(parar|lento)$ ]] || { sed -n '2,14p' "$0"; exit 2; }
leer() { adb shell settings get global "$1" | tr -d '\r'; }
[ "$(leer low_power)$(leer low_power_sticky)" = 00 ] || error "el ahorro de batería ya está activado"
[[ $(adb shell dumpsys wallpaper) == *"mWallpaperComponent=ComponentInfo{dev.shaderreactivo/"* ]] || error "Shader Reactivo no está puesto de fondo"
energia=$(adb shell dumpsys power); ventanas=$(adb shell dumpsys window)
[[ $energia == *mWakefulness=Awake* && $ventanas == *isKeyguardShowing=false* ]] || error "el móvil está bloqueado"
modo=$(adb shell cmd uimode night | sed 's/.*: //' | tr -d '\r')
ajustes=$(adb shell run-as dev.shaderreactivo cat shared_prefs/wallpaper_prefs.xml)
previo=$(sed -n 's|.*name="active_wallpaper_id">\([^<]*\)<.*|\1|p' <<<"$ajustes")
limite=$(sed -n 's|.*name="limite_fps" value="\([0-9]*\)".*|\1|p' <<<"$ajustes")
ahorro=$(sed -n 's|.*name="modo_ahorro">\([^<]*\)<.*|\1|p' <<<"$ajustes")
[ -n "$previo" ] || error "no se sabe qué shader hay puesto"
tapar() {
  adb shell am start -W -f 0x10008000 -n dev.shaderreactivo/com.example.shaderwallpaper.FondoActivity \
    --es fondo "${2:-$previo}" --ei limite "${limite:-0}" --es ahorro "$1" >/dev/null
  sleep 1.5
}
registro=$(mktemp)
adb logcat -T 1 -s LiveWallpaperService LectorMovil >"$registro" & oyente=$!
restaurar() {
  # El ahorro se quita antes de volver a enchufar: si no, Android lo reactiva al desenchufar
  adb shell "cmd power set-mode 0; sleep 1; dumpsys battery reset; cmd uimode night $modo" >/dev/null
  tapar "${ahorro:-olvidar}"; adb shell input keyevent HOME
  kill "$oyente" 2>/dev/null
  cat "$registro"; rm -f "$registro"
  echo "ahorro: $(leer low_power)$(leer low_power_sticky) (tiene que ser 00) · $(adb shell cmd uimode night)"
}
trap restaurar EXIT
adb shell 'dumpsys battery unplug; sleep 1; cmd power set-mode 1'
tapar "$1" "${FONDO:-}"; adb shell input keyevent HOME; sleep "${SEGUNDOS:-6}"
tapar "$1" "${FONDO:-}" # cierra la cuenta de imágenes antes de quitar el ahorro
adb shell input keyevent HOME; sleep 2
