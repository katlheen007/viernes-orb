# Viernes Orb ✨

**Una asistente con voz que vive en una esfera**, en tu móvil Android y en tu ordenador.
La llamas, le hablas o le escribes, y te ayuda: guiones, notas, pendientes, calendario, música, alarmas…
Gratis y de código abierto: úsala, cámbiala y mejórala.

> 🧪 **Versión de prueba (0.1).** Va a fallar en cosas. Si encuentras algo, [cuéntanoslo](../../issues).

---

## Elige cómo la quieres

| | Qué necesitas | Qué hace |
|---|---|---|
| 💻 **Con tu ordenador** (recomendado) | Mac, Claude Pro o Max, Tailscale | Todo: piensa con Claude en tu ordenador, lee tus documentos, escribe guiones, recibe tus vídeos |
| ☁️ **Solo móvil con tu Claude Pro** | GitHub (gratis), Claude Pro o Max | Charla e ideas desde cualquier sitio. Contesta en 1 o 2 minutos |
| ⚡ **Solo móvil con la API de Claude** | Una clave de la API (se paga por uso) | Charla e ideas al momento |
| 📱 **Solo móvil, básico** | Nada | Hora, alarmas, linterna, abrir apps, música en YouTube, calendario |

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
2. **Descárgalo en tu Mac** (Terminal):
   ```bash
   git clone https://github.com/TU-USUARIO/TU-ASISTENTE.git ~/MiAsistente
   cd ~/MiAsistente
   ```
3. **Instala Claude Code** y entra con tu cuenta Pro o Max: [instrucciones oficiales](https://docs.claude.com/en/docs/claude-code/setup).
4. **Instala Tailscale** en el Mac y en el móvil, con la misma cuenta: [tailscale.com/download](https://tailscale.com/download).
5. **Conecta el móvil:**
   ```bash
   ./conectar-movil.sh
   ```
   Te pregunta el nombre de tu asistente y abre un **código QR**. En la app: **Con mi ordenador → Escanear código**. ¡Listo!

Para hablar con ella en el ordenador, abre la Terminal en su carpeta y escribe `claude`.

## 3 · (Opcional) Tu asistente en la nube, con tu Claude Pro

Para que te conteste desde el móvil aunque el ordenador esté apagado, sin pagar nada más:
👉 **[Guía: activar tu asistente en la nube](docs/NUBE.md)**

---

## Qué hay aquí

```
android/          la app del móvil (Kotlin)
mac/              servidor para el móvil y generador del QR
conectar-movil.sh conecta el móvil con un QR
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
- Tus claves (contraseña, llave de GitHub, clave de la API) se guardan solo en tu móvil y tu ordenador, nunca en GitHub.

## Mejóralo

¿Una idea o un fallo? Abre un [issue](../../issues). ¿Lo arreglaste tú? Manda un *pull request*.
Para compilar la app: `cd android && ./gradlew assembleDebug` (necesitas JDK 17 y el SDK de Android).

Licencia [MIT](LICENSE).
