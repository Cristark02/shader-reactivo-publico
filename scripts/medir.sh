#!/usr/bin/env bash
# Compara lo que tarda la gráfica del móvil en dibujar cada shader con lo que tarda el original.
#
#   scripts/medir.sh                      todos
#   scripts/medir.sh balatro bubbles      solo esos
#   RONDAS=15 scripts/medir.sh balatro    más rondas: menos ruido
#   ESTADO=linterna scripts/medir.sh x    la columna «activo» mide solo esa reacción: oscuro (y
#                                         noche), cargador, linterna, medias o todo (por defecto)
#   ESCALA=0.6 scripts/medir.sh x         la versión nueva, a esa escala y no a la de su .json
#   COMPARAR=1 ORIGINAL=HEAD scripts/medir.sh balatro
#       no cronometra: compara punto a punto el shader instalado con el de ese commit, en 6 estados
#       y 4 instantes. Columnas: la mayor diferencia (de 0 a 255), la media y los puntos que se
#       separan más de 4, cada una en su peor caso
#   BASE=/tmp/x scripts/medir.sh xmb      para un fondo que no está en ese commit, el original se
#                                         coge de esa carpeta (por defecto, el actual)
#
# Hay que tener instalada la versión de depuración. Los originales salen del historial de
# ShaderWallpaper, que hay que traer antes una vez:
#   git fetch https://github.com/dimitris-nik/ShaderWallpaper main
# Columnas: ms por fotograma (mediana) y diferencia con el original (mediana de las diferencias de
# cada ronda). «control» es el original medido otra vez: dice cuánto se equivoca la medida.
set -uo pipefail
cd "$(dirname "$0")/.." || exit 1
ORIGINAL=${ORIGINAL:-1aa2c30} # último commit del autor
CARPETA=app/src/main/assets/shaders
PAQUETE=dev.shaderreactivo
error() { echo "medir.sh: $*" >&2; exit 1; }

shaders=("$@")
[ $# -gt 0 ] || for f in "$CARPETA"/*.json; do shaders+=("$(basename "$f" .json)"); done

energia=$(adb shell dumpsys power); ventanas=$(adb shell dumpsys window)
[[ $energia == *mWakefulness=Awake* && $ventanas == *isKeyguardShowing=false* ]] || error "el móvil está bloqueado"

registro=$(mktemp)
limpiar() {
  [ -n "${oyente:-}" ] && kill "$oyente" 2>/dev/null
  # Nada de force-stop: puede quitar el fondo puesto. La pantalla de medida se cierra sola al salir
  [[ $(adb shell dumpsys window | grep mCurrentFocus=) == *MedidaActivity* ]] && adb shell input keyevent HOME
  adb shell run-as $PAQUETE rm -rf files/medida
  rm -f "$registro"
}
trap limpiar EXIT

adb shell run-as $PAQUETE mkdir -p files/medida || error "no está instalada la versión de depuración"
git cat-file -e "$ORIGINAL^{commit}" 2>/dev/null || [ -n "${BASE:-}" ] || error "faltan los originales: git fetch https://github.com/dimitris-nik/ShaderWallpaper main"
for s in "${shaders[@]}"; do
  [[ $s =~ ^[A-Za-z0-9_]+$ ]] || error "nombre no válido: $s"
  # Los fondos añadidos después no están en ese commit: se comparan con lo que haya en BASE
  for ext in json glsl; do
    { git show "$ORIGINAL:$CARPETA/$s.$ext" 2>/dev/null || cat "${BASE:-$CARPETA}/$s.$ext"; } | adb shell "run-as $PAQUETE sh -c 'cat > files/medida/$s.$ext'" || error "sin original: $s"
  done
done

adb logcat -T 1 -s MedidaShader WallpaperRenderer >"$registro" & oyente=$!
lista=$(IFS=,; echo "${shaders[*]}")
adb shell am start -W -f 0x10008000 -n $PAQUETE/com.example.shaderwallpaper.MedidaActivity \
  ${ESCALA:+--ef escala "$ESCALA"} --es shaders "$lista" --es estado "${ESTADO:-todo}" --ei rondas "${RONDAS:-7}" --ez comparar "$([ "${COMPARAR:-0}" = 1 ] && echo true || echo false)" >/dev/null || error "no se abre"
for _ in $(seq 600); do
  grep -q ' FIN' "$registro" && break
  sleep 1
  [[ $(adb shell dumpsys window | grep mCurrentFocus=) == *MedidaActivity* ]] || { sleep 2; grep -q ' FIN' "$registro" || error "la medida ha dejado de estar en pantalla"; }
done
grep -q ' FIN' "$registro" || error "no ha terminado"
grep -E 'FALLO|ERROR_GL|Falla' "$registro" >&2
[ -n "${GUARDAR:-}" ] && cp "$registro" "$GUARDAR"

python3 - "$registro" <<'P'
import re, sys, statistics as e
c = {}
for l in open(sys.argv[1], errors='replace'):
    m = re.search(r'COMPARA (\S+) (\S+) (\S+) (\S+) (\S+) (\S+)', l)
    if m: c.setdefault(m[1], []).append((int(m[4]), float(m[5]), float(m[6]), f'{m[2]} t={m[3]}'))
if c:
    print(f"{'shader':24}{'máxima':>7}{'media':>8}{'>4':>8}  peor caso (por media)")
    for s, v in c.items():
        print(f"{s:24}{max(x[0] for x in v):7}{max(x[1] for x in v):8.3f}{max(x[2] for x in v):7.2f}%  {max(v, key=lambda x: x[1])[3]}")
    sys.exit()
d = {}
for l in open(sys.argv[1], errors='replace'):
    m = re.search(r'MEDIDA (\S+) (\S+) (\d+) (\S+)', l)
    if m: d.setdefault(m[1], {}).setdefault(m[2], {})[int(m[3])] = float(m[4])
print(f"{'shader':24}{'original':>9}{'reposo':>9}{'activo':>9}{'reposo':>9}{'activo':>8}{'control':>9}")
for s, v in d.items():
    o = v['original']
    dif = lambda n: (e.median(v[n][r] / o[r] for r in o) - 1) * 100
    print(f"{s:24}" + ''.join(f"{e.median(v[n].values()):9.2f}" for n in ('original', 'reposo', 'activo'))
          + f"{dif('reposo'):+8.0f}%{dif('activo'):+7.0f}%{dif('control'):+8.0f}%")
P
adb shell dumpsys thermalservice | grep -m1 'Thermal Status'
