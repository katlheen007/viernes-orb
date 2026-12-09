# Viernes Orb ✨

**Una asistente con voz que vive en una esfera**, en tu móvil Android y en tu ordenador.
La llamas, le hablas o le escribes, y te ayuda: guiones, notas, pendientes, calendario, música, alarmas…
Gratis y de código abierto: úsala, cámbiala y mejórala.

> 🧪 **Versión de prueba (0.3).** Va a fallar en cosas. Si encuentras algo, [cuéntanoslo](../../issues).

---

## Elige cómo la quieres

| | Qué necesitas | Qué hace |
|---|---|---|
| 💻 **Con tu ordenador** (recomendado) | Mac, Tailscale y Claude Pro/Max **o** Gemini gratis | Todo: piensa con la IA de tu ordenador, lee tus documentos, escribe guiones, recibe tus vídeos |
| ☁️ **Solo móvil con tu Claude Pro** | GitHub (gratis), Claude Pro o Max | Charla e ideas desde cualquier sitio. Contesta en 1 o 2 minutos |
| ✨ **Solo móvil con Gemini** | Tu cuenta de Google (gratis) | Charla e ideas al momento, con un límite diario |
| ⚡ **Solo móvil con la API de Claude** | Una clave de la API (se paga por uso) | Charla e ideas al momento |
| 📱 **Solo móvil, básico** | Nada | Hora, alarmas, linterna, música, el tiempo, cuentas, abrir apps, calendario, recordar cosas |

En todos los casos, la app del móvil hace sola lo del móvil (linterna, alarmas, YouTube…), aunque no haya IA.

---

## 1 · Instala la app en tu móvil

1. Descarga **`ViernesOrb.apk`** desde [Releases](../../releases/latest) en tu móvil Android.
2. Ábrelo. Android te pedirá permiso para instalar apps de esa fuente: acéptalo.
3. Abre **Viernes Orb**: te guía paso a paso.

## 2 · (Opcional) Conéctala a tu ordenador

Así piensa con Claude en tu ordenador y puede trabajar con tus archivos.

1. **Crea tu asistente:** pulsa **Use this template → Create a new repository** (arriba en esta página).
   Hazlo **privado**: ahí se guardará su memoria.
2. **Descárgalo en tu Mac y ejecuta el instalador** (Terminal):
   ```bash
   git clone https://github.com/TU-USUARIO/TU-ASISTENTE.git ~/MiAsistente
   cd ~/MiAsistente && ./instalar.sh
   ```
   El instalador te guía en 5 pasos y **no instala nada sin preguntarte**: comprueba las herramientas del Mac,
   instala Claude Code (necesitas Claude Pro o Max), le pone nombre a tu asistente, te ayuda con
   [Tailscale](https://tailscale.com/download) y al final muestra un **código QR**.
3. En la app del móvil: **Con mi ordenador → Escanear código**. ¡Listo!

Para hablar con ella en el ordenador, escribe su nombre en la Terminal (el instalador crea ese comando) o `claude` en su carpeta.

## 3 · (Opcional) Tu asistente en la nube, con tu Claude Pro

Para que te conteste desde el móvil aunque el ordenador esté apagado, sin pagar nada más:
👉 **[Guía: activar tu asistente en la nube](docs/NUBE.md)**

---

## Enséñale cosas nuevas 🧠

Las habilidades de tu asistente son archivos de texto en `.claude/skills/`. Ya trae dos de ejemplo
(`guiones-reels` y `ordenar-entrada`). Para crear una, copia una carpeta, cambia el nombre y escribe en
`SKILL.md` qué tiene que hacer y cuándo. Si te sale una buena, ¡compártela con un *pull request*!

## Qué sabe hacer sin IA (en el móvil)

Hora y fecha · alarmas y temporizadores · linterna («enciende la luz») · abrir apps · música en YouTube,
pausar y pasar de canción · volumen · el tiempo · cuentas («cuánto es 15 por 3») · «llévame a…» ·
buscar en Google · tu calendario · «recuerda que…» · chistes · cambiar de color y estilo.

## Qué hay aquí

```
android/          la app del móvil (Kotlin)
mac/              servidor para el móvil y generador del QR
instalar.sh       instalador guiado para Mac
conectar-movil.sh conecta el móvil con un QR
.claude/skills/   habilidades de tu asistente (añade las tuyas)
buzon/            mensajes del móvil para tu asistente en la nube
docs/             la web y las guías
CLAUDE.md         quién es tu asistente y sus reglas (¡edítalo a tu gusto!)
notas.md          lo que le pides recordar
pendientes.md     tus tareas
```

## Privacidad

- **Tu asistente es tuyo:** su memoria vive en *tu* repositorio privado y en *tu* ordenador.
- El ordenador solo escucha por **Tailscale** (tu red privada) y pide contraseña.
- La palabra para llamarla («Oye …») se detecta **dentro del móvil**: el audio no sale de ahí.
- Con Gemini gratis, Google puede usar tus conversaciones para mejorar sus productos (lo dice en su plan gratis). Si no quieres eso, usa Claude.
- El tiempo se consulta en [wttr.in](https://wttr.in) (servicio libre, sin cuenta), y las canciones en YouTube.
- Tus claves (contraseña, llave de GitHub, clave de la API) se guardan solo en tu móvil y tu ordenador, nunca en GitHub.

## Mejóralo

¿Una idea o un fallo? Abre un [issue](../../issues). ¿Lo arreglaste tú? Manda un *pull request*.
Para compilar la app: `cd android && ./gradlew assembleDebug` (necesitas JDK 17 y el SDK de Android).

Licencia [MIT](LICENSE).
