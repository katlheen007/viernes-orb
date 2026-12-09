# Tu asistente en la nube, con tu Claude Pro ☁️

Con esto tu asistente te contesta desde el móvil **aunque tu ordenador esté apagado**, usando tu suscripción
de Claude (Pro o Max), sin pagar nada más.

**Cómo funciona:** la app deja tu mensaje en tu repositorio de GitHub → Claude Code en la nube se despierta,
lo lee, contesta y guarda la respuesta → la app la recoge y te la dice. Tarda 1 o 2 minutos.

> Claude no permite usar la suscripción dentro de otras apps; esta es la vía oficial (Claude Code en la nube).
> Hay un límite de veces al día según tu plan.

---

## Paso 1 · Crea tu asistente en GitHub

1. En la página del proyecto pulsa **Use this template → Create a new repository**.
2. Ponle nombre (por ejemplo `mi-asistente`) y elige **Private**.
3. Abre `CLAUDE.md` en tu repositorio y cambia lo que quieras (cómo se llama, cómo te habla…).

## Paso 2 · Actívalo en Claude Code

1. Entra en **[claude.ai/code](https://claude.ai/code)** con tu cuenta Pro o Max y conecta tu GitHub si te lo pide.
2. Crea una **rutina** nueva (Routines → New):
   - **Repositorio:** el que creaste en el paso 1.
   - **Cuándo se ejecuta:** con un evento de GitHub → **push** a la rama `main`, solo cuando cambien archivos en `buzon/entrada/**`.
   - **Instrucciones:**
     ```
     Lee buzon/INSTRUCCIONES.md y contesta los mensajes pendientes del buzón siguiendo esas reglas.
     ```
   - Permite que pueda **hacer push** a tu repositorio.
3. Guárdala.

> Los nombres de los botones pueden cambiar un poco con el tiempo; busca «rutina» o «routine».

## Paso 3 · Crea la llave para la app

1. Abre **[GitHub → nueva llave de acceso](https://github.com/settings/personal-access-tokens/new)** (*fine-grained token*).
2. **Repository access:** *Only select repositories* → tu asistente.
3. **Permissions → Contents:** *Read and write*.
4. Crea la llave y **cópiala** (empieza por `github_pat_`). Solo se ve una vez.

## Paso 4 · Conéctalo en la app

En la app: **Solo en el móvil, con IA → Con mi Claude Pro o Max** → escribe `tu-usuario/tu-asistente`,
pega la llave y pulsa **Probar y seguir**.

¡Listo! Escríbele o háblale: en 1 o 2 minutos te llega la respuesta con una notificación. 💌
