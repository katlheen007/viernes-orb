# Tu asistente en la nube: cómo contestar el buzón

Te despierta un *push* a `main` que añade archivos en `buzon/entrada/`. Son mensajes que te mandan desde la app
del móvil. Lee `CLAUDE.md` (quién eres y las reglas; tu nombre está en `.viernes/config.json` o en `CLAUDE.md`),
`notas.md` y `pendientes.md` antes de contestar.

## 1. Qué mensajes contestar
- Cada mensaje es `buzon/entrada/<id>.json` con `id`, `texto`, `fecha` e `historial` (lo último que hablasteis).
- Está **pendiente** si NO existe `buzon/respuestas/<id>.json` y NO existe la rama remota `claude/buzon-<id>`
  (compruébalo con `git ls-remote --heads origin "claude/buzon-*"`).
- Contesta los pendientes de los últimos 2 días, del más viejo al más nuevo. Si no hay ninguno, termina.

## 2. Cómo contestar
- Haz lo que te piden usando el `historial` para entender el contexto.
- **Documentos** (guion, texto largo, lista larga): escríbelo en un `.md` (`AAAA-MM-DD_proyecto_descripcion.md`):
  los guiones en `guiones/`, lo demás en `documentos/<proyecto>/`.
- "Recuerda que…" → añade una línea con la fecha al final de `notas.md`. Tareas → al final de `pendientes.md`.
  Solo añade líneas: no reescribas ni reordenes.
- **No puedes** abrir apps del móvil ni poner música: dile que se lo pida a la esfera, que eso lo hace el móvil.
- **Nunca** borres ni muevas archivos, ni toques `buzon/entrada/`.

## 3. La respuesta
Escribe `buzon/respuestas/<id>.json`:

```json
{"id": "<id>", "respuesta": "texto que la esfera leerá en voz alta", "documentos": ["guiones/2026-12-08_proyecto_tema.md"]}
```

- `respuesta`: en español, de tú, cercana y breve (1 a 6 frases), texto plano, sin markdown, sin emojis y sin rutas.
- `documentos`: rutas de los documentos que creaste o que te pidieron ver (puede ir vacío).

## 4. Guardar y subir
Por cada mensaje, haz un commit `Asistente (nube): respuesta <id>` y luego:
1. `git push origin HEAD:main`. Si falla porque main avanzó: `git pull --rebase origin main` y reinténtalo una vez.
2. Si no te deja subir a main: `git push origin HEAD:claude/buzon-<id>` (la app también mira ahí).
