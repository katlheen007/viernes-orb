#!/bin/bash
# Conecta la app del móvil con tu asistente: arranca el servidor y muestra un código QR para escanear.
# Uso: ./conectar-movil.sh
set -e
cd "$(dirname "$0")"
CARPETA="$PWD"
mkdir -p .viernes && chmod 700 .viernes

# 1) Nombre de tu asistente (solo la primera vez)
if [ ! -f .viernes/config.json ]; then
  read -r -p "¿Cómo se llama tu asistente? [Viernes] " NOMBRE
  NOMBRE="${NOMBRE:-Viernes}"
  python3 -c 'import json,sys; json.dump({"nombre":sys.argv[1],"puerto":8766},open(".viernes/config.json","w"),ensure_ascii=False,indent=1)' "$NOMBRE"
fi
NOMBRE=$(python3 -c 'import json; print(json.load(open(".viernes/config.json")).get("nombre","Viernes"))')
PUERTO=$(python3 -c 'import json; print(json.load(open(".viernes/config.json")).get("puerto",8766))')

# 2) Tailscale: la red privada entre tu ordenador y tu móvil
TS=$(command -v tailscale || true)
[ -z "$TS" ] && [ -x /Applications/Tailscale.app/Contents/MacOS/Tailscale ] && TS=/Applications/Tailscale.app/Contents/MacOS/Tailscale
IP=$([ -n "$TS" ] && "$TS" ip -4 2>/dev/null | head -1 || true)
if [ -z "$IP" ]; then
  echo
  echo "Falta Tailscale (o no está activada)."
  echo "  1. Instálala: https://tailscale.com/download"
  echo "  2. Ábrela y entra con tu cuenta (la misma que usarás en el móvil)."
  echo "  3. Vuelve a ejecutar ./conectar-movil.sh"
  open "https://tailscale.com/download" 2>/dev/null || true
  exit 1
fi

# 3) Contraseña del móvil (se crea sola) y servidor en marcha
[ -f .viernes/token.txt ] || { python3 -c 'import secrets; print(secrets.token_urlsafe(32))' > .viernes/token.txt; chmod 600 .viernes/token.txt; }
TOKEN=$(cat .viernes/token.txt)
URL="http://$IP:$PUERTO"
if ! curl -s -m 3 -H "Authorization: Bearer $TOKEN" "$URL/estado" | grep -q '"ok"'; then
  echo "Arrancando a $NOMBRE…"
  nohup python3 mac/servidor.py "$CARPETA" >> .viernes/servidor.log 2>&1 &
  for i in 1 2 3 4 5 6 7 8 9 10; do
    sleep 0.5
    curl -s -m 2 -H "Authorization: Bearer $TOKEN" "$URL/estado" | grep -q '"ok"' && break
  done
fi

# 4) El QR: todo lo que la app necesita, para no escribir nada a mano
DATOS=$(python3 -c 'import json,sys,os
d={"v":1,"nombre":sys.argv[1],"url":sys.argv[2],"token":sys.argv[3]}
try: c=json.load(open(".viernes/config.json"))
except Exception: c={}
for k in ("repo","github"):
    if c.get(k): d[k]=c[k]
print(json.dumps(d,ensure_ascii=False,separators=(",",":")))' "$NOMBRE" "$URL" "$TOKEN")
swift mac/qr.swift "$DATOS" .viernes/qr.png 2>/dev/null
B64=$(base64 -i .viernes/qr.png)
cat > .viernes/conectar.html <<HTML
<!doctype html><html lang="es"><meta charset="utf-8"><title>Conectar el móvil con $NOMBRE</title>
<body style="margin:0;font-family:system-ui;background:#0d0b1a;color:#f3eefe;display:grid;place-items:center;min-height:100vh;text-align:center">
<main><h1>Conecta tu móvil con $NOMBRE</h1>
<p>Abre la app <b>Viernes Orb</b> en tu móvil → <b>Con mi ordenador</b> → <b>Escanear código</b>.</p>
<img src="data:image/png;base64,$B64" style="background:#fff;padding:24px;border-radius:18px;width:320px;image-rendering:pixelated">
<p style="opacity:.7;font-size:14px">Este código lleva la contraseña de tu asistente: no lo compartas ni le hagas captura.</p></main></body></html>
HTML
open .viernes/conectar.html
echo "Listo: escanea el código que se abrió en tu navegador."
