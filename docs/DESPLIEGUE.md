# Despliegue de CRECONF en la nube

La aplicación está publicada en **https://creconf.onrender.com**. Este documento explica cómo
está armado el despliegue, qué variables usa, cómo publicar una versión nueva, cómo ver los
logs y qué límites tiene el plan gratis.

## Pendientes de seguridad

- [ ] **Cambiar las 5 contraseñas demo en producción.** `Admin123`, `Ventas123`, `Diseno123`,
  `Produccion123` y `Almacen123` están escritas en este repositorio y siguen activas en la app
  publicada: cualquiera que las lea puede entrar. Ver [Cambiar las contraseñas demo](#cambiar-las-contraseñas-demo).
- [ ] **Activar los avisos de GitHub:** en el repositorio → **Settings** → **Advanced Security** (o *Code security*),
  enciende **Dependabot alerts**, **Dependabot security updates** y **Secret scanning** con **Push protection**.
  `.github/dependabot.yml` ya está en el repositorio; esto hace que GitHub avise y bloquee si se sube una clave.
- [ ] **Poner `MFA_CLAVE` en Render y activar la verificación en dos pasos del Administrador** (V28). Ver
  [Verificación en dos pasos](#verificación-en-dos-pasos).
- [ ] **Activar el respaldo semanal** (gratis): ver [Respaldo automático](#respaldo-automático).
- [ ] **Monitor de caída** (gratis): ver [Monitoreo gratis](#monitoreo-gratis).
- [ ] Cuando sea para una empresa: **usuario limitado de la base** para la app. Ver
  [Usuario limitado de la base](#usuario-limitado-de-la-base).
- [x] Permisos revisados también en los servicios, sesiones que se cierran al cambiar una cuenta, límite de
  intentos por IP y autor de cada cambio en la bitácora (V29, rama `feature/robustez`).
- [x] Cabeceras de seguridad (CSP, HSTS, Referrer-Policy, Permissions-Policy), sesión que vence a los 30 minutos
  sin uso y Row Level Security en todas las tablas (V27), hecho el 2026-11-15.
- [x] Rastro de pagos, bitácora inalterable, precio bajo catálogo con motivo, contraseñas de 10 caracteres y
  verificación en dos pasos (V28, rama `feature/ventas-y-control`).

## Arquitectura

```
  Tu PC ── git push / Pull Request ──▶ GitHub (rama main)
                                          │
                 ┌────────────────────────┼─────────────────────────┐
                 ▼                        ▼                         │
        GitHub Actions             Render (Oregon)                  │
        corre las pruebas          construye la imagen Docker       │
        en cada push y PR          y publica la app (un solo jar)   │
                                          │                         │
                          ┌───────────────┴──────────────┐          │
                          ▼                              ▼          │
               Supabase (Oregon)                 Brevo (API HTTP)   │
               PostgreSQL 17                     correos de         │
               migraciones Flyway V1–V15         invitación y       │
               por el session pooler             recuperación       │
```

| Pieza | Servicio | Para qué | Archivo que lo define |
|---|---|---|---|
| Aplicación | Render, Web Service con Docker, plan Free | Frontend Vaadin + backend en un solo jar | `render.yaml`, `Dockerfile` |
| Base de datos | Supabase, PostgreSQL, plan Free | Datos; Flyway aplica las migraciones al arrancar | `application-prod.properties` |
| Correo | Brevo, API HTTP, plan Free | Invitaciones y recuperación de contraseña | `CorreoBrevoServiceImpl` |
| Pruebas | GitHub Actions | 188 pruebas en cada push y Pull Request; Render solo despliega si pasan | `.github/workflows/pruebas.yml` |

Decisiones que conviene recordar:

- **Render y Supabase están en la misma región (Oregon, `us-west-2`).** Cada pantalla hace
  muchas consultas; con la base en otra región la app se vuelve lenta.
- **Session pooler de Supabase (puerto 5432), no el transaction pooler (6543).** Hibernate usa
  *prepared statements* y el modo transacción no los soporta. La conexión directa es solo IPv6
  y Render no la alcanza.
- **Correo por API HTTP y no por SMTP.** El plan gratis de Render bloquea los puertos 25, 465 y
  587. En la PC se sigue usando Mailpit por SMTP. Se elige con `creconf.correo.proveedor`
  (`smtp` o `brevo`); los servicios de recuperación e invitación no saben cuál se usa.
- **pgcrypto.** Las migraciones usan `crypt` y `gen_salt`, que en Supabase viven en el esquema
  `extensions`. El perfil `prod` agrega ese esquema a la conexión
  (`currentSchema=public,extensions`). No se editó ninguna migración.
- **Data API de Supabase apagada.** La app se conecta por JDBC; la API REST automática de
  Supabase no se usa y debe quedar deshabilitada (Integrations → Data API), porque las tablas
  no tienen reglas RLS.
- **Health check:** `GET /actuator/health` responde `200 {"status":"UP"}` sin iniciar sesión.
  Es la única ruta de Actuator publicada y no consulta la base.

## Variables de entorno

Ningún secreto está en el repositorio. Los valores reales se cargan en Render
(servicio **creconf** → **Environment**). `.env.example` trae la lista con valores de ejemplo.

| Variable | Obligatoria | Qué es | Ejemplo |
|---|---|---|---|
| `SPRING_PROFILES_ACTIVE` | sí | Activa la configuración de la nube | `prod` |
| `DB_URL` | sí | URL JDBC del session pooler, sin usuario ni contraseña | `jdbc:postgresql://aws-1-us-west-2.pooler.supabase.com:5432/postgres?sslmode=require&stringtype=unspecified` |
| `DB_USER` | sí | Usuario del pooler: `postgres.` + identificador del proyecto | `postgres.abcdefghijklmnopqrst` |
| `DB_PASSWORD` | sí | Contraseña de la base de Supabase | — |
| `BREVO_API_KEY` | sí | Clave de API de Brevo (empieza con `xkeysib-`) | — |
| `MAIL_FROM` | sí | Remitente de los correos, verificado en Brevo | `correo@ejemplo.com` |
| `APP_URL` | no | Dirección pública para los enlaces de los correos. Si falta se usa `RENDER_EXTERNAL_URL`, que Render pone solo | `https://creconf.onrender.com` |
| `PORT` | no | Puerto; Render lo pone solo | `10000` |
| `JAVA_OPTS` | no | Opciones de la JVM; el `Dockerfile` trae las ajustadas para 512 MB | — |
| `MAIL_PROVIDER` | no | `brevo` (por defecto en `prod`) o `smtp`, solo para probar en la PC | `smtp` |
| `ARCHIVOS_PROVEEDOR` | sí* | `supabase` guarda las imágenes en Supabase Storage. *Sin ella van al disco del contenedor y **se borran en cada despliegue** | `supabase` |
| `SUPABASE_URL` | sí* | Dirección del proyecto de Supabase | `https://abcdefghijklmnopqrst.supabase.co` |
| `SUPABASE_STORAGE_KEY` | sí* | Clave **secreta** del proyecto (`sb_secret_…`, o la antigua `service_role`) | — |
| `SUPABASE_BUCKET` | no | Nombre del bucket privado | `creconf-archivos` |
| `MFA_OBLIGATORIA_ADMIN` | no | `true`: el Administrador debe activar la verificación en dos pasos para usar el sistema. Ponla en `true` recién cuando ya la tenga activa | `false` |
| `DB_APP_USER` / `DB_APP_PASSWORD` | no | Usuario **limitado** con que entra la app (las migraciones siguen con `DB_USER`). Agrégalas solo cuando exista el usuario; nunca vacías | `creconf_app.abcdefghijklmnopqrst` |
| `MFA_CLAVE` | sí* | Clave para cifrar los secretos de la verificación en dos pasos (Base64 de 32 bytes). *Sin ella no se puede activar | — |

`DB_URL` siempre lleva `sslmode=require` y `stringtype=unspecified` (sin lo segundo fallan las
consultas sobre los ENUM de Postgres).

Si cambias una variable en Render, pulsa **Save, rebuild, and deploy** para que la app la tome.

## Archivos en Supabase Storage (comprobantes, muestras, pautas, listas)

**Qué hace la app sola (no hay que configurar nada de esto):**

- **Comprime las imágenes antes de subirlas:** endereza las fotos del celular, achica el lado más largo a 2000 px,
  guarda JPEG de calidad 0,85 (o PNG si tiene transparencia) y quita los metadatos (ubicación GPS de la foto).
  Una foto de 4–9 MB queda en ~0,3–0,8 MB. Se aceptan hasta 10 MB al subir; hojas de cálculo hasta 5 MB.
- **Reintenta** (3 veces) si Supabase falla un momento; los errores de configuración no se reintentan.
- **Guarda en memoria** las últimas imágenes vistas (24 MB): menos espera y menos descarga del plan.
- **Al arrancar revisa el bucket** y avisa en los logs: `Supabase Storage listo: bucket privado 'creconf-archivos'`
  si todo está bien, o el motivo si falta el bucket, la clave no sirve o el bucket es público.
- Si la operación falla después de subir, borra el archivo (no quedan huérfanos).

**Configurarlo (una sola vez):**

1. **Crear el bucket.** https://supabase.com/dashboard → proyecto **creconf** → **Storage** → **New bucket**:
   - Name: `creconf-archivos`
   - **Public bucket: apagado** (privado: son datos de clientes; la app los muestra solo a quien tiene permiso).
   - En las opciones adicionales: **Restrict file upload size** = `12 MB` y **Allowed MIME types** =
     `image/jpeg, image/png, image/webp, text/csv, application/vnd.ms-excel,
     application/vnd.openxmlformats-officedocument.spreadsheetml.sheet, application/vnd.oasis.opendocument.spreadsheet`
     (una segunda barrera por si algo raro llegara). → **Create bucket**.
   - **No** crees políticas (policies) de acceso: la app entra con la clave secreta y nadie más debe poder.
2. **Copiar la URL y la clave secreta.** **Project Settings** → **API Keys**:
   - La URL del proyecto (`https://xxxx.supabase.co`, también en **Data API** / **Connect**).
   - En **Secret keys**, la clave `sb_secret_…` (pulsa el ojo para verla). Si tu proyecto no la tiene, usa la
     antigua: pestaña **Legacy API keys** → `service_role`. **Nunca** la `anon`/`publishable`, ni la pongas en el
     repositorio, en un chat o en una captura.
3. **Cargar las variables en Render.** https://dashboard.render.com → servicio **creconf** → **Environment** →
   **Add Environment Variable**:
   `ARCHIVOS_PROVEEDOR` = `supabase`, `SUPABASE_URL` = la URL, `SUPABASE_STORAGE_KEY` = la clave secreta
   (`SUPABASE_BUCKET` solo si el bucket se llama distinto) → **Save, rebuild, and deploy**.
4. **Verificar.** En **Logs** de Render, al arrancar, debe aparecer `Supabase Storage listo: bucket privado
   'creconf-archivos'`. Luego registra un pago con una foto de comprobante y ábrelo: en Supabase → Storage →
   `creconf-archivos` → `comprobantes/AAAA/MM/` aparece el archivo (pesa menos de 1 MB).

**Cuidados a futuro:**

- **Cambiar la clave** (si se filtró): en Supabase crea otra Secret key, ponla en Render, despliega y recién
  entonces borra la vieja. Los archivos no se pierden.
- **Espacio usado:** Supabase → **Storage** muestra el total; en **Usage** del proyecto ves el consumo del mes.
- **Proyecto en pausa:** si Supabase pausa el proyecto por inactividad, la base y los archivos vuelven al
  restaurarlo (ver «Apagar y volver a encender»).
- **Respaldo:** el plan gratis no respalda los archivos. Para guardar una copia, en Storage → `creconf-archivos`
  selecciona las carpetas y **Download** (hazlo, por ejemplo, una vez al mes o antes de cambios grandes).
- Las imágenes subidas **antes** de configurar esto vivían en el disco del contenedor y ya se borraron con los
  despliegues: hay que volver a cargarlas si hacen falta.

## Verificación en dos pasos

Desde la V28, cada persona puede pedir, además de la contraseña, un código de 6 dígitos de una app del
celular (Google Authenticator, Microsoft Authenticator…). Es muy recomendable para el Administrador.

**Configurarla (una sola vez):**

1. Genera la clave en tu PC (PowerShell):
   ```powershell
   [Convert]::ToBase64String((1..32 | ForEach-Object { Get-Random -Maximum 256 }))
   ```
   Verás 44 caracteres que terminan en `=`. No la pegues en el repositorio, en un chat ni en una captura.
2. Render → servicio **creconf** → **Environment** → **Add Environment Variable**: `MFA_CLAVE` = esa clave →
   **Save, rebuild, and deploy**.
3. Entra como Administrador → **Mi cuenta** → **Verificación en dos pasos** → **Activar**, escanea el QR con
   la app del celular y escribe el código que muestra.
4. Cierra sesión y vuelve a entrar: después de la contraseña te pedirá el código.

**Cuidados:**

- **No cambies `MFA_CLAVE`**: si cambia, los secretos guardados ya no se pueden leer y quien la tenía activa
  debe volver a activarla (el Administrador se la quita desde **Usuarios** → «Quitar verificación en dos pasos»).
- **Si alguien pierde el celular**: el Administrador le quita la verificación desde **Usuarios** y la persona la
  vuelve a activar en Mi cuenta. Si es el propio Administrador y no hay otro, se apaga en Supabase → SQL Editor:
  `UPDATE usuario SET mfa_activo = false, mfa_secreto = NULL WHERE email = 'correo-del-admin';`
- Los códigos equivocados cuentan como intentos fallidos: a los 5 la cuenta se bloquea 15 minutos.

## Respaldo automático

El workflow `.github/workflows/respaldo.yml` copia la base de la nube cada domingo (03:00 de Bolivia), la
**cifra** y la guarda 30 días en GitHub (repositorio privado). Es gratis. Activarlo una vez:

1. Genera una clave para cifrar (PowerShell) y **guárdala en tu gestor de contraseñas**: sin ella no se puede
   abrir el respaldo.
   ```powershell
   [Convert]::ToBase64String((1..32 | ForEach-Object { Get-Random -Maximum 256 }))
   ```
2. En Supabase → **Connect** → **Session pooler**, copia la cadena tipo `postgresql://postgres.xxxx:CONTRASEÑA@aws-1-…pooler.supabase.com:5432/postgres`
   (con la contraseña de la base puesta).
3. GitHub → repositorio → **Settings** → **Secrets and variables** → **Actions** → **New repository secret**:
   `RESPALDO_DB_URL` = esa cadena; `RESPALDO_CLAVE` = la clave del paso 1.
4. Pruébalo: pestaña **Actions** → **Respaldo de la base** → **Run workflow**. Al terminar, abajo aparece el
   artefacto `respaldo-N` (un archivo `.dump.enc`).

**Restaurar** (en tu PC, con Docker abierto):
```powershell
# 1) descargar el artefacto desde GitHub y descomprimir el .zip; 2) descifrar:
openssl enc -d -aes-256-cbc -pbkdf2 -iter 200000 -in creconf-AAAA-MM-DD.dump.enc -out respaldo.dump -pass pass:TU_CLAVE
# 3) cargarlo en una base nueva y revisar que esté todo:
docker exec creconf-db-local createdb -U creconf_user creconf_restaurada
docker cp respaldo.dump creconf-db-local:/tmp/respaldo.dump
docker exec creconf-db-local pg_restore -U creconf_user -d creconf_restaurada --no-owner /tmp/respaldo.dump
```
Haz una restauración de prueba una vez al mes: un respaldo que nunca se probó no se sabe si sirve.

## Monitoreo gratis

Para enterarte si la app se cae (hoy nadie avisa): crea una cuenta gratis en un servicio de monitoreo (por
ejemplo UptimeRobot o Better Stack), agrega un monitor **HTTP(s)** a `https://creconf.onrender.com/actuator/health`
cada 5 minutos y pon tu correo para los avisos. Ojo: en el plan gratis de Render la app se duerme a los 15
minutos; el monitor la mantiene despierta (dentro de las horas gratis del mes).

## Usuario limitado de la base

Hoy la app entra a la base con el **dueño** de las tablas: podría (si alguien tomara el control de la app)
apagar los triggers de la bitácora o saltarse el Row Level Security. Para una empresa, la app debe entrar con
un usuario **limitado**. Ya está todo preparado (V29: `otorgar_permisos_app()`, que se aplica sola en cada
arranque); solo falta crear el usuario:

1. Supabase → **SQL Editor** (con una contraseña larga y nueva, que no esté en ningún archivo):
   ```sql
   CREATE ROLE creconf_app LOGIN PASSWORD 'una-contrasena-larga-y-nueva';
   SELECT otorgar_permisos_app();
   ```
2. Render → **Environment**: `DB_APP_USER` = `creconf_app.` + el identificador del proyecto (igual que
   `DB_USER` pero con `creconf_app` delante del punto) y `DB_APP_PASSWORD` = esa contraseña → **Save, rebuild,
   and deploy**. `DB_USER`/`DB_PASSWORD` se quedan: con ellos corren las migraciones.
3. Verifica en **Logs** que arranque normal y prueba entrar. Si algo falla, borra `DB_APP_USER` y
   `DB_APP_PASSWORD` y vuelve a desplegar: la app entra otra vez con el dueño.

Con esto, el usuario de la app **no puede** modificar ni borrar la bitácora, ni apagar sus triggers, ni tocar el
historial de migraciones (lo comprueba `AutorYRolDeLaAppIT`).

## Publicar una versión nueva

1. Trabaja en una rama (`feature/<tema>`) y haz tus commits.
2. Publica la rama con GitHub Desktop (**Push origin**) y crea el Pull Request.
3. Espera el visto verde de **Pruebas** (GitHub Actions, unos 5 minutos).
4. Pulsa **Merge pull request**. GitHub Actions vuelve a correr las pruebas sobre el commit que
   llegó a `main` y **Render despliega solo si pasan** (`autoDeployTrigger: checksPass` en
   `render.yaml`): construye la imagen (10 a 15 minutos la primera vez, menos con caché) y
   reemplaza la versión anterior cuando el health check responde.
5. Si una prueba falla en `main`, Render **no despliega** y sigue la versión anterior (en
   Render → **Events** no aparece un deploy nuevo). Si la versión nueva no arranca, Render
   también deja funcionando la anterior.

Cambios en `render.yaml`: el servicio se creó desde el Blueprint, y Render los aplica solo al
llegar a `main` si el Blueprint tiene **Auto Sync: Yes** (Render → **Blueprints** → *creconf* →
**Settings**). Si está en *No*, entra al Blueprint y pulsa **Manual Sync**. Para comprobar la
opción de despliegue: servicio **creconf** → **Settings** → **Auto-Deploy** debe decir
**After CI Checks Pass**.

Las migraciones nuevas (`V16__...sql`) se aplican solas al arrancar. Una migración ya aplicada
nunca se edita.

Para volver a una versión anterior: Render → servicio **creconf** → **Events** → en el
despliegue bueno, **Rollback**.

## Ver los logs

Render → servicio **creconf** → pestaña **Logs**. Un arranque correcto muestra, en orden:

1. `The following 1 profile is active: "prod"`
2. `Schema "public" is up to date. No migration necessary.` (o las migraciones aplicadas)
3. `Vaadin is running in production mode.`
4. `Started CreconfApplication in … seconds`
5. Render marca el servicio como **Live**.

| Lo que aparece | Causa | Qué hacer |
|---|---|---|
| `Out of memory (used over 512Mi)` o reinicios sin error de Java | Memoria | Bajar el heap con `JAVA_OPTS` (por ejemplo `-XX:MaxRAMPercentage=40` más el resto de opciones del `Dockerfile`) |
| `password authentication failed` | `DB_PASSWORD` incorrecta | Corregirla en Environment |
| `tenant/user … not found` | `DB_USER` o el host de `DB_URL` incorrectos | Copiarlos de Supabase → Connect → Session pooler |
| `Network is unreachable` hacia la base | Se usó la conexión directa (IPv6) | Usar el host `…pooler.supabase.com` |
| `Could not resolve placeholder` | Falta una variable | Agregarla en Environment |
| `Timed out` en el health check | La app no arrancó a tiempo | Leer el error anterior; si solo fue lenta, **Manual Deploy** |
| `Brevo rechazó el correo (HTTP 401)` | Clave de Brevo inválida o IP bloqueada | Revisar la clave y Brevo → Security → Authorized IPs |
| `Brevo rechazó el correo (HTTP 400)` | Remitente no verificado | Verificar `MAIL_FROM` en Brevo → Senders |

Los logs nunca incluyen contraseñas, tokens ni el cuerpo de los correos.

La pestaña **Metrics** muestra la memoria y el CPU. En las pruebas locales con 512 MB la app
usó 274 MB en reposo y 350 MB de pico.

## Apagar y volver a encender el sistema

**Apagar** (nadie puede abrir el link; los datos no se borran):

1. Render → servicio **creconf** → **Settings** → al final, **Suspend Web Service** → confirma.
2. Opcional, Supabase → proyecto **creconf** → **Project Settings** → **General** →
   **Pause project**. Con Render suspendido ya nadie llega a la base; esto solo la deja detenida.

**Encender**, primero la base y después la aplicación:

1. Supabase (si estaba en pausa): abre el proyecto → **Resume project** (puede decir **Restore project**) y espera a que esté activo.
2. Render → servicio **creconf** → **Settings** → **Resume Web Service**. En **Logs** debe
   aparecer `Started CreconfApplication` y el estado **Live**.
3. Abre https://creconf.onrender.com.

Mientras el servicio está suspendido, Render no despliega los cambios que lleguen a `main`; al
reanudarlo, si hubo cambios, pulsa **Manual Deploy → Deploy latest commit**. Un proyecto de
Supabase en pausa se puede restaurar desde el panel durante 90 días.

## Límites del plan gratis

| Servicio | Límite | Efecto |
|---|---|---|
| Render | Se duerme tras 15 minutos sin visitas | La primera visita tarda cerca de un minuto y medio en responder |
| Render | 512 MB de memoria y 0,1 CPU | Las pantallas tardan 2 a 4 segundos |
| Render | 750 horas de instancia al mes | Alcanza para un servicio encendido todo el mes |
| Render | Puertos SMTP bloqueados | Por eso el correo va por la API de Brevo |
| Supabase | Pausa el proyecto tras cerca de una semana sin actividad | Hay que entrar al panel y pulsar **Restore**; los datos se conservan |
| Supabase | 500 MB de base y 2 proyectos gratis | Sobra para la demostración |
| Supabase Storage | Espacio y descarga mensual limitados (1 GB de archivos en el plan gratis al escribir esto; revisa supabase.com/pricing) | Por eso cada foto se achica y comprime a ~0,3–0,8 MB antes de subirla: caben miles |
| Brevo | 300 correos por día | Sobra para invitaciones y recuperaciones |
| Brevo | Con remitente Gmail el correo sale firmado por `brevosend.com` | Puede caer en *Spam*; se evita con un dominio propio |

## El día de la defensa

Sin pagar:

1. Uno o dos días antes, entra al panel de Supabase y comprueba que el proyecto no esté en pausa.
2. Diez minutos antes, abre https://creconf.onrender.com para despertar la app y déjala abierta.

Para que no se duerma y responda más rápido, se puede pasar Render a un plan pago solo por esos días:

1. Render → servicio **creconf** → **Settings** → **Instance Type**.
2. Elige **Starter** (0,5 CPU, no se duerme) y confirma. Pide una tarjeta; se cobra por el
   tiempo usado.
3. Después de la defensa, vuelve a **Free** en el mismo lugar.

Los precios cambian: revísalos en https://render.com/pricing antes de decidir. Supabase no
necesita plan pago para la defensa si el proyecto está activo.

## Cambiar las contraseñas demo

Para cada cuenta (`admin@`, `ventas@`, `diseno@`, `produccion@`, `almacen@creconf.com`):

1. Entra en https://creconf.onrender.com con la cuenta y su contraseña demo.
2. Arriba a la derecha, **Cambiar contraseña**: escribe la actual y la nueva dos veces
   (mínimo 8 caracteres, con al menos una letra y un número).
3. **Cerrar sesión** y repite con la siguiente.

Esos correos `@creconf.com` no son buzones reales, así que esas cuentas no pueden recuperar la
contraseña por correo: guarda las nuevas en un lugar seguro. Conviene tener además una cuenta
de Administrador con un correo real (Administración → Usuarios → Agregar usuario).

Esto solo cambia la base de Supabase; en la PC siguen las contraseñas demo.

## Probar el perfil `prod` en la PC

```powershell
docker build -t creconf:local .
Copy-Item .env.example .env        # y completar los valores; .env nunca se sube
docker run --rm --memory=512m -p 8090:8080 --env-file .env creconf:local
```

Para usar el Postgres y el Mailpit de Docker en vez de Supabase y Brevo, en `.env`:

```
DB_URL=jdbc:postgresql://host.docker.internal:5433/creconf_e2e?stringtype=unspecified
DB_USER=creconf_user
DB_PASSWORD=creconf_pass
APP_URL=http://localhost:8090
MAIL_PROVIDER=smtp
SPRING_MAIL_HOST=host.docker.internal
SPRING_MAIL_PORT=1025
```

Usa una copia de la base (`creconf_e2e`), no la de desarrollo.
