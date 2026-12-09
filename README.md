# CRECONF — Sistema de Control de Pedidos y Producción Textil

Proyecto de la Universidad Autónoma Gabriel René Moreno. Gestión de pedidos
de uniformes: clientes, catálogo, pedidos, pagos, diseño, producción,
inventario y despacho.

## Estructura

```
creconf_sistema/
├── backend/    Entidades JPA, repositorios, servicios, migraciones SQL (Flyway)
├── frontend/   Aplicación Vaadin (vistas) + arranque de Spring Boot
├── docker/     Scripts de inicialización de Postgres
├── docs/       DESPLIEGUE.md (la app en la nube), DISENO_RESPONSIVO.md (celular, tablet y PC) y DISENO_VISUAL.md (paleta y tema claro/oscuro)
├── docker-compose.yml   Postgres 16 + pgAdmin + Mailpit (correo de prueba) para desarrollo local
├── Dockerfile  Imagen de la app para la nube (JRE 21, pensada para 512 MB)
├── render.yaml Blueprint de Render (servicio web, variables sin secretos)
└── .github/workflows/pruebas.yml   Pruebas automáticas en cada push y Pull Request
```

Stack: Java 21 · Spring Boot 3.4 · Vaadin 24 · PostgreSQL 16 · Flyway · Maven · Spring Security.

## Levantar en local

```powershell
docker compose up -d                          # Postgres :5433 + pgAdmin :5050 + Mailpit :8025
mvn -pl backend -am install -DskipTests       # instala el pom padre + el backend (repetir cada vez que cambie el backend)
mvn -pl frontend spring-boot:run              # la app en http://localhost:8080
```

Flyway aplica solo las migraciones pendientes al arrancar.

Docker Desktop tiene que estar abierto antes del primer comando. La app está lista cuando la
terminal muestra `Started CreconfApplication`; se abre en http://localhost:8080.

### Detener en local

```powershell
# 1. La app: en la terminal donde corre, pulsa Ctrl + C (y responde S si pregunta)
docker compose stop                           # 2. Postgres, pgAdmin y Mailpit (los datos se conservan)
```

Para volver a levantar, repite los comandos de arriba (`docker compose up -d` y `spring-boot:run`).
`docker compose down` también borra los contenedores pero conserva los datos; **nunca** uses
`docker compose down -v`, porque borra la base de desarrollo.

> **Puerto 5433, no 5432:** el 5432 suele estar ocupado por un PostgreSQL
> instalado en Windows. Desde tu PC (Java, DBeaver, pgAdmin de escritorio)
> conecta a `localhost:5433`. Desde el pgAdmin de Docker (localhost:5050) el
> servidor es host `postgres`, puerto `5432` (red interna de Docker).

| Qué | Dónde | Usuario | Contraseña |
|---|---|---|---|
| Base de datos | localhost:**5433** / `creconf` | `creconf_user` | `creconf_pass` |
| pgAdmin | http://localhost:5050 | `admin@creconf.com` | `admin123` |
| Mailpit (correos de prueba) | http://localhost:8025 | — | — |
| App — Gerencia (Administrador) | http://localhost:8080 | `admin@creconf.com` | `Admin123` |
| App — Ventas (Asesor) | http://localhost:8080 | `ventas@creconf.com` | `Ventas123` |
| App — Diseño (Diseñador) | http://localhost:8080 | `diseno@creconf.com` | `Diseno123` |
| App — Producción | http://localhost:8080 | `produccion@creconf.com` | `Produccion123` |
| App — Almacén | http://localhost:8080 | `almacen@creconf.com` | `Almacen123` |

Se entra con el **correo** y la contraseña (V13). El correo no distingue mayúsculas
(`Ventas@creconf.com` y `ventas@creconf.com` son la misma cuenta) y es único; la
**contraseña sí distingue mayúsculas**. El rol del usuario decide el menú y las
pantallas. Los clientes **no** inician sesión: se registran como datos, sin usuario.
El rol *Cliente* existe, sin usuarios, para un posible portal futuro. El rol **Coordinador de
listas** (V22) no trae cuenta inicial: el administrador la crea desde *Administración → Usuarios*. Cambia estas
contraseñas iniciales en la app publicada (sigue pendiente, ver «En la nube»).

### Seguridad del login

- **Límite de intentos:** 5 contraseñas incorrectas seguidas bloquean la cuenta 15 minutos.
  El bloqueo vence solo; un login correcto pone el contador en 0. El administrador puede
  desbloquear antes desde *Administración → Usuarios*.
- **Mensajes:** "Correo o contraseña incorrectos" (el mismo exista o no el correo),
  "Demasiados intentos fallidos. Intenta de nuevo en N minutos o recupera tu contraseña." y
  "Tu cuenta está deshabilitada. Contacta al administrador."
- **Contraseñas:** mínimo 8 caracteres, con al menos una letra y un número.
- **Bitácora:** cada login correcto o fallido, bloqueo, desbloqueo, cambio de contraseña y
  cambio en los usuarios queda en *Administración → Bitácora* con la acción `SEGURIDAD`.
  Nunca se guardan contraseñas ni enlaces.

Los valores se ajustan en `frontend/src/main/resources/application.properties`:

| Propiedad | Valor | Qué es |
|---|---|---|
| `creconf.seguridad.max-intentos` | 5 | Intentos fallidos seguidos que bloquean la cuenta |
| `creconf.seguridad.minutos-bloqueo` | 15 | Minutos que dura el bloqueo |
| `creconf.seguridad.minutos-validez-enlace` | 30 | Minutos que vale el enlace para restablecer la contraseña |
| `creconf.seguridad.max-solicitudes-por-hora` | 3 | Veces por hora que se puede pedir el enlace para un mismo correo |
| `creconf.seguridad.horas-validez-invitacion` | 48 | Horas que vale la invitación de un usuario nuevo |
| `creconf.seguridad.url-base` | `http://localhost:8080` | Dirección de la app, para armar el enlace del correo |
| `creconf.seguridad.remitente` | `no-responder@creconf.com` | Remitente de los correos |

### Recuperar o cambiar la contraseña

**Si olvidaste la contraseña:**

1. En la pantalla de inicio de sesión, clic en **¿Olvidaste tu contraseña?**
2. Escribe tu correo y pulsa **Enviar enlace**. La respuesta es siempre "Si el correo está
   registrado, te enviamos un enlace", exista o no (para no revelar qué correos existen).
3. Abre el correo (en desarrollo, en Mailpit: http://localhost:8025) y haz clic en el enlace.
4. Escribe la contraseña nueva dos veces y guarda. El enlace vale 30 minutos y sirve una sola
   vez; al usarlo se quita el bloqueo por intentos fallidos, si lo había.

**Si estás conectado:** botón **Cambiar contraseña** de la barra superior (pide la actual y la
nueva dos veces).

### Mailpit: el correo en desarrollo

En tu PC la app no envía correos de verdad: todo llega a **Mailpit**, que `docker compose up -d`
levanta junto con la base. Abre http://localhost:8025 (sin usuario ni contraseña) y verás cada
correo que la app envió, sea a la dirección que sea. No hay que instalar nada.

En la nube (perfil `prod`) los correos salen de verdad, por la API HTTP de **Brevo**: la clave va
en la variable de entorno `BREVO_API_KEY` y el remitente en `MAIL_FROM`. El envío se elige con
`creconf.correo.proveedor` (`smtp` en local, `brevo` en la nube).

### Administrar usuarios (solo el Administrador)

En *Administración → Usuarios*:

- **Agregar usuario:** correo, nombre y rol. El área del empleado sale del rol
  (Administrador → Gerencia, Asesor → Ventas, Diseñador → Diseño, Producción → Producción,
  Almacén → Almacén, Coordinador de listas → Coordinación de listas). El administrador **no escribe la contraseña**: al usuario le llega una
  invitación por correo (vale 48 horas) para crearla.
- **Cambiar rol** (cambia también el área), **desbloquear**, **reenviar el enlace** de contraseña,
  **habilitar / deshabilitar**.
- **Eliminar:** si el usuario tiene historial (pedidos, cotizaciones, diseños, etapas,
  reposiciones, compras, movimientos, despachos o acciones en la bitácora) se **deshabilita**
  en vez de borrarse; si no tiene, se borra.
- El administrador no puede deshabilitarse, eliminarse ni quitarse el rol a sí mismo, y siempre
  queda al menos un Administrador activo.

### Acceso y roles

Abre http://localhost:8080 e inicia sesión con el correo y la contraseña de la tabla anterior. Arriba a la derecha
verás la **campana**, el botón de **tema claro/oscuro** y tu avatar (con *Cambiar contraseña* y *Cerrar sesión*).
El menú de la izquierda se agrupa por secciones y cada cuenta ve solo las de su rol; el administrador las ve
todas y puede hacer todo. Una cuenta no puede entrar si el usuario o su empleado están deshabilitados.

| Sección | Pantallas | Quién la ve (además del admin) |
|---|---|---|
| Inicio | Indicadores del rol y **Recordatorios**; para el admin, gráficos y últimas acciones | todos |
| Ventas | Clientes (cumpleaños, ficha, alianza), Proformas (personalizada o STRIVO, PDF), Pedidos (nuevo y detalle con pestañas), Pagos por verificar, Facturas | ventas |
| STRIVO | Ventas STRIVO (por unidad), Stock STRIVO | ventas; almacen: stock |
| Diseño | Bandeja de diseño (pautas del asesor, muestras como imagen con versiones, control mensual) | diseno, ventas |
| Listas | Listas confirmadas (por versiones, hoja de trabajo en PDF, tallas editables) | coordinador de listas |
| Producción | Tablero por áreas (control de calidad: entrada/salida, metas, bajada a ATC, métricas), Reposiciones, Salidas del taller (muestras y tallajes prestados) | produccion; salidas: almacen y ventas |
| Inventario | Insumos, Kardex, Compras, Lista de compras, Ficha técnica, Stock de productos | almacen (produccion: ficha técnica) |
| Catálogo | Tipos de producto, Productos (precio por talla), Proveedores, Promociones, Alianzas | almacen: proveedores |
| Despacho | Despacho y entregas: seguimiento (en espera, sin recoger, en ruta, envíos nacionales, con retraso, entregados), agenda semanal, constancia de entrega | almacen, ventas (ATC) |
| Reportes | Ranking de asesores, ventas por mes, producción, rentabilidad, estancados; Unidades por talla | solo admin; tallas: coordinador y produccion |
| Administración | Usuarios (agregar por invitación, rol, desbloquear, eliminar), Bitácora | solo admin |
| Mi cuenta | Perfil y contraseña | todos |

**La campana** (arriba a la derecha) reúne lo pendiente de hoy, calculado en el momento, y los avisos
personales: muestras de diseño por coordinar, listas por cargar, tallajes que vencen, pedidos listos sin
recoger, pagos QR por verificar, cumpleaños del día, pedidos sin cambio de estado por más de 3 días, entregas
con retraso y más. Cada persona ve solo lo de su rol; tocar una fila abre la pantalla ya filtrada. El número
se pone rojo si hay algo vencido o atrasado.

**Tema claro u oscuro:** el botón de la luna/sol lo cambia y queda guardado en tu usuario (se aplica en
cualquier equipo). Sin sesión, la pantalla de ingreso usa lo último elegido en ese navegador o el tema del
sistema operativo. Paleta y reglas en [docs/DISENO_VISUAL.md](docs/DISENO_VISUAL.md).

Los números con decimales se escriben con **coma** (por ejemplo `2,5`), como se usa en Bolivia.

### Desde el celular o la tablet

Todo el sistema se usa desde el navegador del celular (desde 360 px de ancho) o de una tablet, con
la misma dirección y las mismas cuentas. En el celular el menú se abre con ☰, abajo hay una barra
con las 3-4 pantallas más usadas del rol, las listas se ven como tarjetas (las acciones de cada fila
en el botón ⋯) y los formularios ocupan toda la pantalla con los botones fijos abajo. En la PC todo
se ve como siempre. También se puede **instalar como app** (PWA) desde Chrome en Android o desde
Safari en iPhone ("Agregar a pantalla de inicio"), con la dirección https de la nube. Cómo probarlo
(Chrome con F12 o tu celular por Wi-Fi), cómo instalarla y cómo hacer responsiva una pantalla
nueva: **[docs/DISENO_RESPONSIVO.md](docs/DISENO_RESPONSIVO.md)**.

## En la nube

La app está publicada en **https://creconf.onrender.com**: la aplicación en Render (Docker), la
base en Supabase (PostgreSQL) y el correo en Brevo. GitHub Actions corre las pruebas en cada push y Pull
Request, y Render despliega cada cambio que llega a `main` solo si esas pruebas pasan.

Todo lo de la nube vive en el perfil `prod` y se configura con variables de entorno (lista en
`.env.example`); ningún secreto está en el repositorio. El desarrollo local no cambia.

Arquitectura, variables, cómo publicar una versión, logs y límites del plan gratis:
**[docs/DESPLIEGUE.md](docs/DESPLIEGUE.md)**.

> **Pendiente:** las contraseñas demo de la tabla de «Levantar en local» siguen activas en la app
> publicada. Hay que cambiarlas desde la propia app (ver docs/DESPLIEGUE.md).

### Apagar el sistema en la nube

Mientras está apagado, nadie puede abrir el link. Los datos no se borran.

1. **Render (la aplicación):** entra a https://dashboard.render.com → servicio **creconf** →
   **Settings** → al final de la página, **Suspend Web Service** → confirma.
   Desde ese momento https://creconf.onrender.com deja de responder.
2. **Supabase (la base de datos), opcional:** entra a https://supabase.com/dashboard → proyecto
   **creconf** → **Project Settings** → **General** → **Pause project** → confirma.
   No hace falta para que el sistema deje de estar accesible (con Render suspendido nadie llega
   a la base); sirve para dejarla detenida del todo.

Brevo no se apaga: sin la aplicación no envía nada.

### Volver a encender el sistema en la nube

Primero la base y después la aplicación:

1. **Supabase** (solo si la pausaste, o si se pausó sola tras una semana sin uso): abre el
   proyecto y pulsa **Resume project** (puede decir **Restore project**). Espera a que el estado vuelva a estar activo (unos minutos).
2. **Render:** servicio **creconf** → **Settings** → **Resume Web Service**. Mira la pestaña
   **Logs** hasta ver `Started CreconfApplication` y el estado **Live** (de 2 a 5 minutos).
3. Abre https://creconf.onrender.com e inicia sesión.

Un proyecto de Supabase en pausa se puede restaurar desde el panel durante 90 días; no lo dejes
pausado más tiempo. «Dormirse» no es lo mismo que apagar: en el plan gratis Render duerme la app
a los 15 minutos sin visitas, pero el link la despierta solo (tarda cerca de un minuto y medio).

## Ver la base de datos en pgAdmin

1. Abre http://localhost:5050 e ingresa con `admin@creconf.com` / `admin123`.
2. Clic derecho en **Servers → Register → Server…**
3. Pestaña *General*: Name = `CRECONF local`.
4. Pestaña *Connection*: Host = `postgres` · Port = `5432` · Maintenance database = `creconf` ·
   Username = `creconf_user` · Password = `creconf_pass` (marca *Save password*).
5. Las tablas están en **CRECONF local → Databases → creconf → Schemas → public → Tables**.

(El host es `postgres` y el puerto 5432 porque pgAdmin corre dentro de Docker, en la misma red que la base.)

## Pruebas

```powershell
mvn -pl backend test                                                    # unitarias (sin BD)
mvn -pl backend test "-Dtest=*IT" "-Dsurefire.failIfNoSpecifiedTests=false"   # integración (Postgres)
# todas (backend + frontend), como antes de cada commit:
mvn -pl backend,frontend -am install "-Dtest=*Test,*IT" "-Dsurefire.failIfNoSpecifiedTests=false"
```

`LoginIT` hace un login real contra la base de pruebas: las 5 cuentas entran con su
correo y contraseña, el correo no distingue mayúsculas y la contraseña sí.
`BloqueoLoginIT` (límite de intentos), `RecuperacionIT` (enlace por correo) y
`GestionUsuariosIT` (administración de usuarios) cubren el login seguro. En las pruebas no
se envía correo de verdad (`BuzonDePrueba`) y el tiempo se puede adelantar (`RelojDePrueba`).
`CorreoBrevoTest` prueba el envío por Brevo contra un servidor HTTP de mentira (sin internet).
Hoy son 308 pruebas del backend y 12 del frontend; todas deben pasar. GitHub Actions las corre
solas en cada push y Pull Request.

Las de integración (`*IT.java`) usan una base **aparte**, `creconf_test`, y cada
prueba se deshace al terminar: nunca tocan tus datos de desarrollo. Docker la
crea sola la primera vez; si tu contenedor ya existía de antes, créala una vez:

```powershell
docker exec creconf-db-local psql -U creconf_user -d creconf -c "CREATE DATABASE creconf_test"
```

## Migraciones (backend/src/main/resources/db/migration)

| Versión | Contenido |
|---|---|
| V1 | Tipos ENUM, 24 tablas, constraints, índices |
| V2 | Triggers (bitácora, estados, stock, horas de producción) |
| V3 | Procedimientos, funciones de reporte y vistas del dashboard |
| V4 | Roles y usuario administrador |
| V5 | Datos demo (opcional: bórrala para una entrega "limpia") |
| V6 | Pagos con verificación (el QR solo cuenta al verificarse, reversión al rechazar, anticipo solo desde pagos) |
| V7 | La validación de fecha de entrega ya no congela pedidos atrasados |
| V8 | Flujo de diseño y producción: rechazar un diseño ya no cancela el pedido; "Listo para Despacho" exige las 5 etapas; sin stock ficticio |
| V9 | Seguridad (contraseñas fuera de la bitácora, BCrypt costo 10) e inventario (trazabilidad de movimientos, total de compra por BD, compras que no se duplican, costo ponderado en Bs) |
| V10 | Despacho (no se entrega con saldo; agenda en español con semana ISO), facturas anulables y reemitibles, reportes corregidos (ranking sin cancelados, producción real del período, ventas vs. cobros) |
| V11 | Cuentas por área: exactamente 5 usuarios (Gerencia, Ventas, Diseño, Producción, Almacén) con contraseñas iniciales distintas; los clientes ya no tienen usuario (`cliente.id_usuario` opcional). Renombra las cuentas demo en vez de borrarlas, para no romper los pedidos demo |
| V12 | Login por **usuario** (`username`, único sin distinguir mayúsculas, índice sobre `lower(username)`); las 5 cuentas reciben usuario, nombre corto y contraseña nueva |
| V13 | Login por **correo**: correos únicos sin distinguir mayúsculas (índice sobre `lower(email)`) y guardados siempre normalizados. `username` se conserva pero ya no sirve para entrar |
| V14 | Límite de intentos: `usuario.intentos_fallidos`, `bloqueado_hasta` y `ultimo_acceso`; acción `SEGURIDAD` en la bitácora; el trigger de bitácora de usuario ignora los cambios que solo tocan esas columnas |
| V15 | `token_restablecimiento`: enlaces de un solo uso para crear o restablecer la contraseña (solo se guarda el hash SHA-256 del token) |
| V16 | `usuario.tema_preferido` ('claro' u 'oscuro') |
| V17 | Clientes: fecha de nacimiento, "cliente desde" y quién lo registró (de solo lectura) |
| V18 | Seis tipos de pago (los viejos migrados), % del total, detalle e imagen del comprobante; tabla `archivo`; descripción de la factura |
| V19 | Dos marcas: CRECONF y STRIVO; código de producto (COM-001…), venta por unidad, precio por talla; stock y ventas STRIVO |
| V20 | Proformas con líneas reales, promociones (con vigencia) y alianzas por club |
| V21 | Diseño: pautas del asesor con imágenes, muestras como imagen con versiones; avisos (`notificacion`) |
| V22 | Rol Coordinador de listas, lista confirmada por versiones (molde × talla × tipo de prenda), Nº de hoja de trabajo |
| V23 | Tallas editables por molde (`talla_lista`) |
| V24 | Producción por áreas: flujo editable (`area_taller`), recorrido de cada pedido (`pedido_area`), bajada a ATC |
| V25 | Salidas del taller (muestras, tallajes y otros) con devolución |
| V26 | Despacho propio: repartidor, hora de salida, Nº de guía, quién recibe y constancia de entrega (CE-AAAA-NNNN) |
| V27 | Seguridad en Supabase: Row Level Security en todas las tablas y sin permisos para los roles públicos de la Data API |
| V28 | Prospectos (cliente nuevo con su primer depósito, aún no es pedido), rastro de cada pago (quién registró y verificó), bitácora inalterable, motivo del precio bajo catálogo y verificación en dos pasos |
| V29 | Autor de cada cambio en la bitácora y usuario limitado de la base para la app (preparado) |
| V30 | Rendimiento: índice en todas las llaves foráneas y en los pedidos por estado (las listas, la campana y el Inicio responden rápido con muchos datos) |
| V31 | Sexto ciclo: asistencia de empleados (entrada y salida por día, con RLS y bitácora) |

**Regla de oro:** una migración que ya se aplicó **no se edita nunca** (Flyway
guarda su checksum y la app no arranca). Los cambios van en una versión nueva.

## Flujo del pedido

```
Registrado ──asignar diseñador──▶ Coordinando Diseño ──aprobar diseño──▶ Diseño Aprobado
                                   ▲        │ (el cliente rechaza: vuelve a trabajarse, +1 revisión)
                                   └────────┘
Diseño Aprobado ──(a mano)──▶ Coordinando Lista ──lista confirmada + entrar a la 1ª área (≥50% pagado)──▶ En Producción
En Producción: áreas del flujo del taller (Corte → Impresión → Confección → Plancha → Terminado, editable por el admin)
               con entrada y salida de control de calidad ──bajada completa a ATC──▶ Listo para Despacho
Listo para Despacho ──programar──▶ salió (repartidor o guía) / recojo en oficina ──confirmar, saldo 0──▶ Entregado (+ constancia)
Cancelar: solo a mano y antes de producir.
```

Solo dos cambios de estado se hacen a mano (cancelar, y Diseño Aprobado → Coordinando
Lista). Los demás los provoca la acción real (asignar, aprobar, iniciar/completar etapas),
así el estado siempre refleja algo que pasó.

## Reglas de negocio

**Pedidos y pagos (Ciclo 2)**
- El total y las prendas se calculan desde las líneas; sin precio, se usa el de catálogo.
- El anticipo **solo** existe como suma de pagos verificados (la BD lo garantiza por trigger).
- Efectivo entra verificado; QR entra pendiente hasta revisar el comprobante. Un comprobante QR no se carga dos veces.
- No se puede pagar más de lo que falta, contando los QR aún en verificación.

**Diseño y producción (Ciclo 3)**
- Solo empleados de Diseño diseñan y solo los de Producción son responsables de etapas.
- No se aprueba un diseño sin muestra cargada; un diseño aprobado ya no cambia.
- Las etapas van en orden, sin saltos ni repeticiones; las prendas a rehacer se registran como **reposición**.
- No se da por terminado un pedido con reposiciones abiertas.

**Inventario y compras (Ciclo 4)**
- Las existencias de un insumo **solo** cambian con movimientos; la BD rechaza salidas sin stock.
- Una compra ingresa sus insumos al inventario en la misma operación (no se puede olvidar ni duplicar). Compras en USD exigen tipo de cambio.
- Al iniciar el Corte se descuenta el material según la **ficha técnica** (con merma). Si no alcanza, el Corte no empieza y el sistema dice qué falta.
- *Necesidades de compra*: lo que piden los pedidos aún sin cortar más el stock mínimo de cada insumo.
- Los sobrantes de producción se registran contados a mano y ligados a su pedido.

**Despacho, facturación y reportes (Ciclo 5)**
- Solo se programa la entrega de un pedido *Listo para Despacho* y sin reposiciones abiertas; un envío nacional exige empresa de transporte.
- **No se entrega sin cobrar el saldo**; al confirmar la entrega el pedido pasa solo a *Entregado*.
- Se factura un pedido pagado en su totalidad, por su total. Una sola factura emitida por pedido; para corregirla se anula con motivo y se emite otra. El CUF es **simulado** (la facturación electrónica real requiere integración con el SIN).
- Las cotizaciones (proformas) calculan el precio con las mismas reglas que un pedido.
- Panel gerencial: pedidos por estado, vendido y cobrado del mes, saldo por cobrar, atrasados, estancados, pagos por verificar, diseños pendientes, reposiciones, alertas de stock y entregas de la semana; más ranking de asesores, ventas mensuales, producción del período y rentabilidad por producto.

## Avance

- [x] Ciclo 1 — Usuarios, clientes, empleados, catálogo, proveedores, insumos, bitácora
- [x] Ciclo 2 — Pedidos (con personalización por prenda) y pagos
- [x] Ciclo 3 — Diseño (con revisiones del cliente), producción por etapas y reposiciones
- [x] Ciclo 4 — Compras, kardex, consumo por ficha técnica, necesidades de compra y stock de producto terminado
- [x] Ciclo 5 — Despacho, facturación, cotizaciones y panel gerencial
- [x] Fase 0 — Login por usuario, menú por secciones según rol, manejador global de errores
- [x] Fase 1 — Ventas: clientes, cotizaciones, pedidos (nuevo y detalle), pagos
- [x] Fase 2 — Diseño y producción: bandeja de diseño, tablero de etapas, reposiciones
- [x] Fase 3 — Inventario, compras y catálogo
- [x] Fase 4 — Despachos y facturación
- [x] Fase 5 — Panel con gráficos, reportes, cuentas, bitácora y mi cuenta
- [x] Login seguro — por correo, límite de intentos con bloqueo, recuperación por correo y administración de usuarios
- [x] Subir a la nube — Render (Docker) + Supabase + Brevo + GitHub Actions (ver docs/DESPLIEGUE.md)
- [x] Responsivo — celular (desde 360 px), tablet y PC (ver docs/DISENO_RESPONSIVO.md)
- [x] Rediseño 2026 — tema claro/oscuro, nueva guía visual (Figma) y pantallas de acceso
- [x] Mejoras operativas (Fases 3.1–3.9) — clientes con cumpleaños, pagos y factura, STRIVO y proformas,
      diseño con muestras por versiones, Coordinador de listas, producción por áreas, salidas del taller,
      despacho propio con constancia y recordatorios en la campana (V17–V26)
- [ ] Cambiar las contraseñas demo en la app publicada
