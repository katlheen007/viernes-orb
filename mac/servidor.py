#!/usr/bin/env python3
"""Servidor de Viernes Orb: deja que la app del móvil hable con tu asistente en este ordenador.

Uso:  python3 mac/servidor.py [carpeta-de-tu-asistente]   (por defecto, la carpeta de arriba de mac/)

- Solo escucha por Tailscale (tu red privada). Si no hay Tailscale, solo en este ordenador.
- Solo responde si el móvil trae la contraseña (se crea sola en .viernes/token.txt).
- Piensa con `claude -p` (tu suscripción de Claude) o, si en .viernes/config.json pones "cerebro": "gemini",
  con Antigravity CLI (`agy -p`, gratis con tu cuenta de Google). Siempre dentro de la carpeta de tu asistente.
"""
import json
import os
import re
import secrets
import shutil
import subprocess
import sys
import threading
import time
import urllib.parse
import uuid
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer

AQUI = os.path.dirname(os.path.abspath(__file__))
CARPETA = os.path.realpath(sys.argv[1] if len(sys.argv) > 1 else os.path.join(AQUI, ".."))
PRIVADO = os.path.join(CARPETA, ".viernes")          # contraseña, ajustes y registro: nunca a GitHub
TOKEN_FILE = os.path.join(PRIVADO, "token.txt")
CONFIG_FILE = os.path.join(PRIVADO, "config.json")
LOG = os.path.join(PRIVADO, "servidor.log")
ENTRADA = os.path.join(CARPETA, "entrada")
PATH = os.pathsep.join([os.path.expanduser("~/.local/bin"), "/opt/homebrew/bin", "/usr/local/bin", "/usr/bin", "/bin", "/usr/sbin", "/sbin"])
SESION_MINUTOS = 10
MAX_SUBIDA = 4 * 1024 ** 3
PROHIBIDAS = {"entrada", "papelera", "mac", "android"}   # lo que el móvil no puede pedir por /archivo


def config():
    try:
        with open(CONFIG_FILE) as f:
            return json.load(f)
    except Exception:
        return {}


def nombre():
    return config().get("nombre") or "Viernes"


def token():
    os.makedirs(PRIVADO, exist_ok=True)
    if not os.path.exists(TOKEN_FILE):
        with open(TOKEN_FILE, "w") as f:
            f.write(secrets.token_urlsafe(32))
        os.chmod(TOKEN_FILE, 0o600)
    with open(TOKEN_FILE) as f:
        return f.read().strip()


def log(msg):
    os.makedirs(PRIVADO, exist_ok=True)
    with open(LOG, "a") as f:
        f.write(time.strftime("%Y-%m-%d %H:%M:%S ") + msg + "\n")


def ip_tailscale():
    for cli in ("tailscale", "/Applications/Tailscale.app/Contents/MacOS/Tailscale"):
        exe = shutil.which(cli) or (cli if os.path.exists(cli) else None)
        if not exe:
            continue
        try:
            r = subprocess.run([exe, "ip", "-4"], capture_output=True, text=True, timeout=5)
            ip = r.stdout.strip().splitlines()[0] if r.returncode == 0 and r.stdout.strip() else ""
            if ip:
                return ip
        except Exception:
            pass
    return None


def prompt():
    return f"""
Te llamas {nombre()}. Estás respondiendo desde la app del MÓVIL de la persona; tú estás en su ordenador.
Tu respuesta se leerá en voz alta: texto plano, natural y breve, sin markdown, sin viñetas, sin emojis y sin rutas.
Para charla o dudas rápidas, dos a seis frases. Si te piden explicar algo o ideas, hasta unas doce.
Tienes internet: usa WebSearch (y WebFetch si hace falta) para datos recientes o que no sepas seguro.
DOCUMENTOS (guiones, textos largos, listas largas): no los dictes. Escríbelos en un .md (AAAA-MM-DD_proyecto_descripcion.md):
guiones en guiones/, lo demás en documentos/<proyecto>/. Responde con una o dos frases y termina con [[DOC: ruta/relativa.md]].
Puedes leer y editar notas.md, pendientes.md, guiones/ y documentos/; nada más.
"Recuerda que…" va a notas.md con la fecha; las tareas a pendientes.md. Añade líneas, no reescribas.
Cosas DEL MÓVIL (las hace el móvil): música o vídeo en YouTube → responde SOLO [[YOUTUBE: lo que buscar]].
Abrir una app del móvil → responde SOLO [[APP: nombre]]. Apuntar en el calendario → SOLO [[EVENTO: título | AAAA-MM-DD HH:MM | minutos]].
Si te piden algo muy largo (programar, ordenar muchos archivos), di que eso mejor en la terminal del ordenador.
"""


def permitidas():
    return ",".join(["Read(./**)", "Glob", "Grep", "WebSearch", "WebFetch",
                     "Edit(./notas.md)", "Edit(./pendientes.md)",
                     "Edit(./guiones/**)", "Write(./guiones/**)",
                     "Edit(./documentos/**)", "Write(./documentos/**)"])


class Sesion:
    lock = threading.Lock()
    sid, empezada, ultima = None, False, 0.0
    charla = []

    @classmethod
    def actual(cls):
        if cls.sid is None or time.time() - cls.ultima > SESION_MINUTOS * 60:
            cls.sid, cls.empezada = str(uuid.uuid4()), False
        cls.ultima = time.time()
        return cls.sid, cls.empezada


def preguntar_gemini(texto):
    """Gemini con Antigravity CLI (agy). Le pasamos las reglas de CLAUDE.md y lo último de la charla en el propio mensaje."""
    agy = shutil.which("agy", path=PATH)
    if not agy:
        return "No encuentro Antigravity CLI en tu ordenador. Ejecuta ./instalar.sh y elige Gemini."
    try:
        reglas = open(os.path.join(CARPETA, "CLAUDE.md"), encoding="utf-8").read()
    except OSError:
        reglas = ""
    with Sesion.lock:
        sid, empezada = Sesion.actual()
        if not empezada:
            Sesion.charla = []
        charla = "\n".join(f"Persona: {p}\nTú: {r}" for p, r in Sesion.charla[-6:])
        mensaje = (f"{reglas}\n\n{prompt()}\n\n" + (f"Lo último que hablamos:\n{charla}\n\n" if charla else "")
                   + f"La persona dice ahora: {texto}")
        args = [agy, "-p", mensaje, "--output-format", "text"]
        if config().get("modelo_gemini"):
            args += ["--model", config()["modelo_gemini"]]
        try:
            r = subprocess.run(args, cwd=CARPETA, env=dict(os.environ, PATH=PATH), capture_output=True,
                               text=True, stdin=subprocess.DEVNULL, timeout=240)
        except subprocess.TimeoutExpired:
            return "Uy, he tardado demasiado pensando. Prueba otra vez."
        if r.returncode == 0 and r.stdout.strip():
            Sesion.empezada = True
            Sesion.charla.append((texto, r.stdout.strip()))
            return r.stdout.strip()
        log(f"agy falló ({r.returncode}): {r.stderr.strip()[:500]}")
        if "authentication" in r.stderr.lower():
            return "Tengo que iniciar sesión en Gemini. En tu ordenador abre la Terminal, escribe agy y entra con tu cuenta de Google."
        return "Uy, algo ha fallado al pensar. Inténtalo otra vez."


def preguntar(texto):
    if config().get("cerebro") == "gemini":
        return preguntar_gemini(texto)
    claude = shutil.which("claude", path=PATH)
    if not claude:
        return "No encuentro Claude Code en tu ordenador. Instálalo y vuelve a probar."
    with Sesion.lock:
        sid, empezada = Sesion.actual()
        args = [claude, "-p", texto, "--model", config().get("modelo", "sonnet"),
                "--allowedTools", permitidas(), "--append-system-prompt", prompt()]
        args += ["--resume", sid] if empezada else ["--session-id", sid]
        try:
            r = subprocess.run(args, cwd=CARPETA, env=dict(os.environ, PATH=PATH), capture_output=True,
                               text=True, stdin=subprocess.DEVNULL, timeout=240)
        except subprocess.TimeoutExpired:
            return "Uy, he tardado demasiado pensando. Prueba otra vez."
        if r.returncode == 0 and r.stdout.strip():
            Sesion.empezada = True
            return r.stdout.strip()
        log(f"claude falló ({r.returncode}): {r.stderr.strip()[:500]}")
        Sesion.sid = None
        return "Uy, algo ha fallado al pensar. Inténtalo otra vez."


class Handler(BaseHTTPRequestHandler):
    def _json(self, code, data):
        body = json.dumps(data, ensure_ascii=False).encode()
        self.send_response(code)
        self.send_header("Content-Type", "application/json; charset=utf-8")
        self.send_header("Content-Length", str(len(body)))
        self.end_headers()
        self.wfile.write(body)

    def _autorizado(self):
        dado = self.headers.get("Authorization", "").removeprefix("Bearer ").strip()
        return secrets.compare_digest(dado, token())

    def do_GET(self):
        if not self._autorizado():
            return self._json(401, {"error": "no autorizado"})
        if self.path == "/estado":
            return self._json(200, {"ok": True, "nombre": nombre()})
        if self.path == "/avisos":
            return self._json(200, {"en_curso": 0, "listos": []})
        if self.path.startswith("/archivo?"):
            return self._archivo()
        self._json(404, {"error": "no existe"})

    def _archivo(self):
        q = urllib.parse.parse_qs(urllib.parse.urlparse(self.path).query)
        rel = (q.get("ruta") or [""])[0].strip().lstrip("/")
        ruta = os.path.realpath(os.path.join(CARPETA, rel))
        partes = os.path.relpath(ruta, CARPETA).split(os.sep)
        if (not rel or not ruta.startswith(CARPETA + os.sep) or partes[0] in PROHIBIDAS
                or any(x.startswith(".") for x in partes)):
            return self._json(403, {"error": "no permitido"})
        if not os.path.isfile(ruta) or os.path.getsize(ruta) > 40 * 1024 ** 2:
            return self._json(404, {"error": "no existe"})
        with open(ruta, "rb") as f:
            datos = f.read()
        self.send_response(200)
        self.send_header("Content-Type", "application/octet-stream")
        self.send_header("Content-Length", str(len(datos)))
        self.end_headers()
        self.wfile.write(datos)

    def do_POST(self):
        if not self._autorizado():
            log(f"intento sin contraseña desde {self.client_address[0]}")
            return self._json(401, {"error": "no autorizado"})
        if self.path == "/nueva":
            Sesion.sid = None
            return self._json(200, {"ok": True})
        if self.path == "/subir":
            return self._subir()
        if self.path != "/preguntar":
            return self._json(404, {"error": "no existe"})
        try:
            n = min(int(self.headers.get("Content-Length", 0)), 20000)
            texto = json.loads(self.rfile.read(n) or b"{}").get("texto", "").strip()
        except Exception:
            return self._json(400, {"error": "petición rara"})
        if not texto:
            return self._json(400, {"error": "texto vacío"})
        log(f"pregunta: {texto[:200]}")
        self._json(200, {"respuesta": preguntar(texto)})

    def _subir(self):
        """Un vídeo o foto compartido desde el móvil: se guarda en entrada/."""
        try:
            n = int(self.headers.get("Content-Length", "0"))
        except ValueError:
            n = 0
        if n <= 0 or n > MAX_SUBIDA:
            return self._json(400, {"error": "tamaño no válido"})
        nom = urllib.parse.unquote(self.headers.get("X-Nombre", "") or "video.mp4")
        nom = re.sub(r"[^\w.\- ]", "_", os.path.basename(nom)).strip(" .") or "video.mp4"
        os.makedirs(ENTRADA, exist_ok=True)
        base, ext = os.path.splitext(nom)
        destino, i = os.path.join(ENTRADA, nom), 2
        while os.path.exists(destino):
            destino = os.path.join(ENTRADA, f"{base}_{i}{ext}"); i += 1
        tmp = destino + ".subiendo"
        try:
            with open(tmp, "wb") as f:
                quedan = n
                while quedan > 0:
                    trozo = self.rfile.read(min(1024 * 1024, quedan))
                    if not trozo:
                        raise IOError("conexión cortada")
                    f.write(trozo); quedan -= len(trozo)
            os.replace(tmp, destino)
        except Exception as e:
            try: os.remove(tmp)
            except OSError: pass
            log(f"subida fallida {nom}: {e}")
            return self._json(500, {"error": "la subida se cortó"})
        self._json(200, {"ok": True, "nombre": os.path.basename(destino)})

    def log_message(self, *a):
        pass


if __name__ == "__main__":
    token()
    ip = ip_tailscale() or "127.0.0.1"
    puerto = int(config().get("puerto", 8766))
    log(f"arrancado en {ip}:{puerto} (carpeta {CARPETA})")
    print(f"{nombre()} escuchando en http://{ip}:{puerto}" + ("" if ip != "127.0.0.1" else "  (sin Tailscale: solo este ordenador)"))
    ThreadingHTTPServer((ip, puerto), Handler).serve_forever()
