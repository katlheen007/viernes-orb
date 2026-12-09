#!/bin/bash
# Instalador guiado de Viernes Orb para Mac.
# Uso: ./instalar.sh   (en la carpeta de tu asistente)
# Comprueba lo que hace falta, te pregunta antes de instalar nada y al final conecta tu móvil con un QR.

cd "$(dirname "$0")" || exit 1

V=$'\033[0;32m'; A=$'\033[1;33m'; R=$'\033[0;31m'; M=$'\033[1;35m'; N=$'\033[1m'; X=$'\033[0m'
ok()    { echo "      ${V}✓${X} $*"; }
aviso() { echo "      ${A}!${X} $*"; }
mal()   { echo "      ${R}✗${X} $*"; }
paso()  { echo; echo "  ${N}[$1/5] $2${X}"; }
si()    { read -r -p "      $1 [S/n] " r; [[ -z "$r" || "$r" =~ ^[sSyY] ]]; }
enter() { read -r -p "      Pulsa Enter cuando esté listo… " _; }

clear
echo
echo "  ${M}        ●  ${X}"
echo "  ${M}     ●     ●${X}      ${N}Viernes Orb${X}"
echo "  ${M}        ●  ${X}       tu asistente, paso a paso"
echo
echo "  Te voy a guiar en 5 pasos. No instalo nada sin preguntarte."

# ── 1. Herramientas básicas del Mac ─────────────────────────────────────────
paso 1 "Herramientas del Mac"
if [[ "$(uname)" != "Darwin" ]]; then mal "Este instalador es para Mac. (Windows: pronto)"; exit 1; fi
if xcode-select -p >/dev/null 2>&1; then ok "Herramientas de desarrollo de Apple"
else
  aviso "Faltan las herramientas de desarrollo de Apple (las usa el QR y git)."
  if si "¿Las instalo? Se abrirá una ventana de Apple"; then xcode-select --install; enter; else mal "Sin ellas no puedo seguir."; exit 1; fi
fi
command -v python3 >/dev/null && ok "Python $(python3 -V 2>&1 | cut -d' ' -f2)" || { mal "Falta Python 3 (viene con las herramientas de Apple)."; exit 1; }

# ── 2. El cerebro: Claude o Gemini ──────────────────────────────────────────
paso 2 "El cerebro"
export PATH="$HOME/.local/bin:/opt/homebrew/bin:/usr/local/bin:$PATH"
echo "      ¿Con qué IA va a pensar tu asistente?"
echo "        ${N}1${X}) Claude  — necesitas Claude Pro o Max (la más completa)"
echo "        ${N}2${X}) Gemini  — gratis con tu cuenta de Google (con límite semanal)"
read -r -p "      Elige 1 o 2 [1] " CEREBRO
if [[ "$CEREBRO" == "2" ]]; then
  CEREBRO=gemini
  if command -v agy >/dev/null; then ok "Antigravity CLI (Gemini) instalado"
  else
    aviso "Falta Antigravity CLI, la herramienta oficial de Google para usar Gemini en la terminal."
    if si "¿Abro la página oficial para instalarlo?"; then open "https://antigravity.google/product/antigravity-cli"; fi
    echo "      Sigue sus pasos de instalación y vuelve aquí."; enter
    command -v agy >/dev/null && ok "Antigravity CLI instalado" || { mal "Todavía no lo encuentro. Abre una terminal nueva y vuelve a ejecutar ./instalar.sh"; exit 1; }
  fi
  echo "      Ahora entra con tu cuenta de Google: se abrirá Gemini; inicia sesión y luego sal (Ctrl+C) para volver aquí."
  if si "¿Lo abro para comprobarlo?"; then agy; fi
else
  CEREBRO=claude
  if command -v claude >/dev/null; then ok "Claude Code instalado"
  else
    aviso "Claude Code no está instalado. Necesitas una cuenta Claude Pro o Max."
    if si "¿Lo instalo con el instalador oficial de Anthropic?"; then
      curl -fsSL https://claude.ai/install.sh | bash || { mal "No se pudo instalar. Mira https://docs.claude.com/en/docs/claude-code/setup"; exit 1; }
      export PATH="$HOME/.local/bin:$PATH"; ok "Claude Code instalado"
    else mal "Sin Claude Code tu asistente no puede pensar en el ordenador."; exit 1; fi
  fi
  echo "      Ahora comprueba que has entrado con tu cuenta:"
  echo "      se abrirá Claude; si te pide iniciar sesión, hazlo. Luego escribe ${N}/exit${X} para volver aquí."
  if si "¿Abro Claude para comprobarlo?"; then claude; fi
fi

# ── 3. Tu asistente ─────────────────────────────────────────────────────────
paso 3 "Tu asistente"
mkdir -p .viernes && chmod 700 .viernes
ACTUAL=$(python3 -c 'import json; print(json.load(open(".viernes/config.json")).get("nombre",""))' 2>/dev/null)
read -r -p "      ¿Cómo se llama tu asistente? [${ACTUAL:-Viernes}] " NOMBRE
NOMBRE="${NOMBRE:-${ACTUAL:-Viernes}}"
python3 - "$NOMBRE" "$CEREBRO" <<'PY'
import json, os, sys
p = ".viernes/config.json"
c = json.load(open(p)) if os.path.exists(p) else {}
c.update({"nombre": sys.argv[1], "cerebro": sys.argv[2]}); c.setdefault("puerto", 8766)
json.dump(c, open(p, "w"), ensure_ascii=False, indent=1)
PY
ok "Se llama ${N}$NOMBRE${X}. Puedes cambiar su forma de ser en ${N}CLAUDE.md${X}."
if ! grep -q "viernes-orb" "$HOME/.zshrc" 2>/dev/null; then
  if si "¿Creo el comando «$(echo "$NOMBRE" | tr '[:upper:]' '[:lower:]' | tr -cd 'a-z0-9')» para hablarle desde cualquier terminal?"; then
    CMD=$(echo "$NOMBRE" | tr '[:upper:]' '[:lower:]' | tr -cd 'a-z0-9'); CMD="${CMD:-viernes}"
    if [[ "$CEREBRO" == gemini ]]; then
      printf '\n# viernes-orb: abre tu asistente (Gemini)\n%s() { (cd "%s" && agy -i "Lee CLAUDE.md: son tus instrucciones. Preséntate en una frase."); }\n' "$CMD" "$PWD" >> "$HOME/.zshrc"
    else
      printf '\n# viernes-orb: abre tu asistente\n%s() { (cd "%s" && claude "$@"); }\n' "$CMD" "$PWD" >> "$HOME/.zshrc"
    fi
    ok "Listo: abre una terminal nueva y escribe ${N}$CMD${X}"
  fi
fi

# ── 4. Tailscale ────────────────────────────────────────────────────────────
paso 4 "Tailscale (el túnel privado hasta tu móvil)"
TS=$(command -v tailscale || true)
[ -z "$TS" ] && [ -x /Applications/Tailscale.app/Contents/MacOS/Tailscale ] && TS=/Applications/Tailscale.app/Contents/MacOS/Tailscale
if [ -z "$TS" ]; then
  aviso "Tailscale no está instalado. Es gratis y solo conecta TUS aparatos."
  if si "¿Abro la página de descarga?"; then open "https://tailscale.com/download/mac"; fi
  echo "      Instálala, ábrela y entra con tu cuenta (la misma que usarás en el móvil)."; enter
  [ -x /Applications/Tailscale.app/Contents/MacOS/Tailscale ] && TS=/Applications/Tailscale.app/Contents/MacOS/Tailscale
fi
if [ -n "$TS" ] && "$TS" ip -4 >/dev/null 2>&1; then ok "Tailscale activado"
else aviso "Tailscale no está activado todavía. Ábrela, entra y vuelve a ejecutar ./instalar.sh"; exit 1; fi

# ── 5. Conectar el móvil ────────────────────────────────────────────────────
paso 5 "Conectar tu móvil"
echo "      1. Instala la app ${N}Viernes Orb${X} en tu Android (y Tailscale, con la misma cuenta)."
echo "      2. En la app: ${N}Con mi ordenador → Escanear código${X}."
if si "¿Muestro el código QR?"; then ./conectar-movil.sh; fi

echo
echo "  ${V}${N}✓ ¡$NOMBRE está lista!${X}"
echo "  Para volver a conectar un móvil: ${N}./conectar-movil.sh${X}"
echo
