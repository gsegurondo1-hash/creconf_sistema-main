# Diseño visual de CRECONF (2026)

Plantillas en Figma: **CRECONF – Rediseño 2026**
https://www.figma.com/design/RcUmtKX7I27WGxG35mBelV

Página "Plantillas": Inicio de sesión e Inicio del Administrador, cada una en tema claro y oscuro.
Las variables de color están en las colecciones "Tema Claro" y "Tema Oscuro" (el plan gratis de Figma
admite un solo modo por colección; por eso son dos).

## Inicio de sesión (diseño del usuario, actualizado en Figma)

Una sola columna centrada de 360 px sobre el fondo, sin panel de marca ni tarjeta:
isotipo suave (72 px, esquinas de 12 px, morado `#A271C1`) → "CRECONF" en Barlow Condensed 32 →
"Iniciar sesión" en Inter Medium 22 → campos blancos con borde (48 px, radio 8, icono a la izquierda) →
"¿Olvidaste tu contraseña?" a la derecha, gris, 13 px → botón "Ingresar" de 48 px en morado suave
(`#80669E` con texto blanco en claro; `#AA96C5` con texto oscuro en oscuro). Recuperar y restablecer la
contraseña usan el mismo marco.

## Reglas

- Interfaz **neutra**. El único color de marca es el morado del logo `#6C0087`.
- El morado protagoniza solo el inicio de sesión (isotipo y botón en morado suave).
- Dentro del sistema el morado aparece solo en: botón principal, indicador del menú activo, anillo de
  foco y enlaces. Nada de fondos, encabezados ni tarjetas de color.
- Estados (pagado, pendiente, retrasado…): tonos apagados y **siempre con texto**.
- Contraste mínimo 4.5:1 en texto; botones y controles de al menos 44 px de alto.
- Tipografía: **Inter** para todo; títulos de página en **Barlow Condensed** (combina con el logo).
- Sin degradados, sin sombras fuertes, sin emojis. Iconos de línea (los de Vaadin).

## Paleta

| Token | Claro | Oscuro |
|---|---|---|
| Fondo | `#F7F7F8` | `#0F0F11` |
| Superficie | `#FFFFFF` | `#18181B` |
| Superficie elevada / sutil | `#F4F4F5` | `#222226` |
| Borde | `#E4E4E7` | `#2E2E33` |
| Texto principal | `#18181B` | `#F4F4F5` |
| Texto secundario | `#52525B` | `#A1A1AA` |
| Botón principal | `#6C0087` (texto blanco) | `#6C0087` (texto blanco) |
| Enlaces, menú activo, foco | `#6C0087` | `#C4A3E0` |
| Estado OK (texto / fondo) | `#166534` / `#F0FDF4` | `#86EFAC` / `#10241A` |
| Estado aviso | `#92400E` / `#FFFBEB` | `#FCD34D` / `#2A2108` |
| Estado error | `#991B1B` / `#FEF2F2` | `#FCA5A5` / `#2D1215` |
| Estado neutro | `#3F3F46` / `#F4F4F5` | `#D4D4D8` / `#27272A` |

En el código estos valores viven como variables de Lumo en
`frontend/src/main/frontend/themes/creconf/styles.css` (claro en `html`, oscuro en `[theme~="dark"]`).

## Logo

`docs/marca/logo-creconf.jpg`: logo completo sobre negro (inicio de sesión). En el menú lateral se usa
solo el isotipo (el cuadrado morado con la doble C).
