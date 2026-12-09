# CRECONF — contexto para Claude

Sistema de gestión de pedidos y producción de uniformes para CRECONF (Santa Cruz, Bolivia).
Proyecto universitario (Universidad Autónoma Gabriel René Moreno). El dueño del repo está
aprendiendo: **explica en español, paso a paso, y di siempre qué comando correr y qué debería ver.**

## Git (reglas estrictas del usuario)

- **Nunca** agregar `Co-Authored-By:` ni mencionar a Claude, Anthropic o el modelo en commits, ramas o PRs.
  El único autor de código y commits es el usuario (Alex Copa).
- **Nunca** commitear directo a `main`: cada tarea en su propia rama (`feature/<tema>`) creada desde `main`.
- **No hacer push**: el usuario publica la rama y la une a `main` desde GitHub Desktop (Pull Request).
- Este archivo ya está en `main` (entró al unir `feature/mejoras-edicion-y-diseno`), así que cada rama nueva lo trae.
  Mantenerlo al día al cerrar cada tarea.

## Stack y estructura

- Java 21 · Spring Boot 3.5.16 · Vaadin 24.8.17 (Flow, UI en Java) · PostgreSQL 16 · Flyway · Maven multi-módulo · Lombok.
- `backend/`: entidades JPA, repositorios, DTOs (records), servicios, migraciones Flyway, y `seguridad/` (búsqueda de
  cuentas para el login: `CreconfUserDetailsService`, `CuentaCreconf`, `Roles`). Es una **librería**: no tiene `main`.
- `frontend/`: vistas Vaadin + `CreconfApplication` (el único `main`). Incluye al backend como dependencia: se levanta **una sola app**.
- `Dockerfile`, `render.yaml`, `.env.example`, `.github/workflows/pruebas.yml`, `docs/DESPLIEGUE.md`: despliegue en la nube (regla 9).
- `docs/DISENO_RESPONSIVO.md`: celular/tablet/PC, piezas comunes, cómo probar (Chrome y celular real) y lista por rol.
- `docker-compose.yml`: Postgres (**puerto 5433 en el host**, porque el 5432 lo ocupa un Postgres instalado en Windows) pgAdmin (5050) y Mailpit
  (correo de desarrollo: SMTP en 1025, bandeja web en http://localhost:8025; los correos no salen a internet).

## Comandos (PowerShell, desde D:\creconf_sistema)

```powershell
docker compose up -d                                  # Postgres + pgAdmin + Mailpit (Docker Desktop debe estar abierto)
mvn -pl backend -am install -DskipTests               # SIEMPRE con -am (instala también el pom padre)
mvn -pl frontend spring-boot:run                      # app en http://localhost:8080
# TODAS las pruebas (backend 316 + frontend 12), deben pasar todas. Con "clean" (ver nota de VS Code abajo):
mvn -pl backend,frontend -am clean install "-Dtest=*Test,*IT" "-Dsurefire.failIfNoSpecifiedTests=false"
```

- Pruebas `*Test` = unitarias. `*IT` = integración contra la base **creconf_test** (separada; cada prueba hace rollback).
- Cuentas iniciales: 5, una por área. Se entra con el **correo** (V13), sin distinguir mayúsculas; la contraseña sí
  las distingue: `admin@creconf.com`/`Admin123` (Administrador, Gerencia), `ventas@creconf.com`/`Ventas123` (Asesor),
  `diseno@creconf.com`/`Diseno123` (Diseñador), `produccion@creconf.com`/`Produccion123`,
  `almacen@creconf.com`/`Almacen123`. El administrador puede agregar más desde Administración → Usuarios. Los clientes
  NO inician sesión (`cliente.id_usuario` es opcional); el rol Cliente queda sin usuarios. En pruebas, si hacen falta
  dos personas de un área, se crea la segunda con `otroEmpleado(...)` de `IntegracionBase`.
- **VS Code y Java 25:** la extensión de Java de VS Code compila con JDK 25 y pisa `target/` (error "class file version
  69.0" o la app no arranca). Por eso las pruebas se corren con `clean`, y `.vscode/settings.json` (versionado, vale
  para todo el que abra el proyecto) lleva `"java.autobuild.enabled": false`. El proyecto es Java 21; la rama
  `feature/java-25-lts` no se usa.
- En pruebas de integración: `RelojDePrueba` (Clock `@Primary` que se puede adelantar; llamar `restablecer()` al
  terminar) y `BuzonDePrueba` (CorreoService `@Primary` que guarda los correos; `ultimo().token()` saca el token del enlace).

## Reglas del proyecto (importantes)

1. **Migraciones:** una migración ya aplicada **nunca se edita** (Flyway guarda checksum). Todo cambio de BD = `V31__...sql` nueva.
   Probar cada migración nueva contra una base vacía (V1→Vn), contra una copia de la base de desarrollo y con escenarios SQL.
2. **La BD es fuente de verdad** de varios cálculos por trigger: saldo, anticipo y estado de pago del pedido (solo pagos
   *Verificados* cuentan), existencias de insumos (solo por movimientos), horas de etapas, total de compra, agenda de despacho.
   En Java esas columnas van `insertable=false, updatable=false` + `@Generated`, y tras la operación se hace `entityManager.refresh()`.
3. **ENUMs nativos de Postgres** con tildes/espacios: enum Java que implementa `EnumBd` + `EnumBdConverter` + `@ColumnTransformer(write="?::tipo_enum")`.
   La URL JDBC lleva `?stringtype=unspecified` (sin eso fallan los `WHERE estado = ?`).
4. Entidades: `@Getter @Setter @Builder @EqualsAndHashCode(onlyExplicitlyIncluded = true)`, nunca `@Data`. Las que tocan
   triggers usan `@DynamicUpdate`.
5. Servicios: interfaz + `impl`, `@Validated` en la impl y `@Valid`/constraints en la interfaz. Errores de negocio con
   `ReglaDeNegocioException` (mensaje claro en español para el usuario), `DuplicadoException`, `RecursoNoEncontradoException`.
6. Fechas "de hoy" con el `Clock` inyectado (zona `America/La_Paz`, ver `TiempoConfig`), nunca `LocalDate.now()` directo
   en servicios ni vistas. En pruebas, nunca fechas fijas que caduquen.
7. Estados del pedido: solo dos cambios son manuales (cancelar antes de producir, y Diseño Aprobado → Coordinando Lista).
   El resto lo provoca la acción real (asignar diseñador, aprobar diseño, iniciar Corte con ≥50% pagado, completar las 5 etapas,
   confirmar entrega con saldo 0). Ver `EstadoPedido#puedePasarManualmenteA` y `#comoSeLlega`.
8. Seguridad (rama `feature/login-seguro`, V13–V15):
   - Login por **correo** (único sobre `lower(email)`, se guarda normalizado: trim + minúsculas). `username` sigue en la
     tabla (obligatorio y único) pero ya no sirve para entrar; al crear usuarios se genera solo.
   - La cuenta queda deshabilitada si `usuario.habilitado` es falso o, si es empleado, si `empleado.habilitado` lo es
     (NO depende de `rol.habilitado`). Autoridad = `ROLE_` + rol sin tildes (`Roles.desdeNombreBd`).
   - Mapeo fijo rol → área en `AreaPorRol` (Administrador→Gerencia, Asesor→Ventas, Diseñador→Diseño,
     Producción→Producción, Almacén→Almacén, Coordinador de listas→Coordinación de listas). El rol Cliente no puede iniciar sesión.
   - Límite de intentos: `EventosDeLogin` escucha los eventos de Spring Security y `AccesoService` cuenta
     (`usuario.intentos_fallidos`, `bloqueado_hasta`, `ultimo_acceso`). `CuentaCreconf` va bloqueada mientras
     `bloqueado_hasta` esté en el futuro. `ManejadorFalloLogin` manda el motivo a `LoginView` (`?error=bloqueada&minutos=N`).
   - Recuperación por correo: `RecuperacionService` + tabla `token_restablecimiento` (solo el hash SHA-256; token de 32
     bytes con `SecureRandom`; un solo uso). Correos con `CorreoService` (Mailpit en local, SMTP por variables en prod).
   - Contraseñas: `PoliticaContrasena` (mín. 8, una letra y un número) en todos los caminos.
   - Usuarios: `GestionUsuariosService` (alta por invitación de 48 h, cambiar rol + área, desbloquear, reenviar enlace,
     habilitar/deshabilitar, eliminar = deshabilitar si hay historial). Verifica que quien actúa sea Administrador activo.
   - Valores ajustables en `application.properties` con prefijo `creconf.seguridad` (`SeguridadProperties`), nunca fijos.
   - Bitácora: eventos de acceso y de usuarios con acción `SEGURIDAD` vía `BitacoraService#registrarSeguridad`. El actor
     va null cuando nadie se identificó (login fallido, pedir enlace) para que no cuente como historial. **Nunca**
     contraseñas ni tokens en la base, la bitácora o los logs.
   - Pruebas: `LoginIT`, `BloqueoLoginIT`, `RecuperacionIT`, `GestionUsuariosIT`.
9. Nube (rama `feature/despliegue-nube`, detalle en `docs/DESPLIEGUE.md`):
   - Publicada en https://creconf.onrender.com. Render (Web Service Docker, plan free, Oregon, `render.yaml`) +
     Supabase (PostgreSQL 17, Oregon, session pooler puerto 5432) + Brevo (correo por API HTTP). Render despliega un commit
     de `main` solo si pasan sus pruebas (`autoDeployTrigger: checksPass`); `.github/workflows/pruebas.yml` corre todas
     las pruebas en cada push y PR.
   - Todo lo de la nube vive en el perfil `prod` (`application-prod.properties`) y llega por variables de entorno
     (`.env.example`): `DB_URL`, `DB_USER`, `DB_PASSWORD`, `BREVO_API_KEY`, `MAIL_FROM`, y opcional `APP_URL` (si falta
     se usa `RENDER_EXTERNAL_URL`). **Ningún secreto en el repositorio**; `.env` está en `.gitignore`.
   - Correo: `CorreoService` con dos implementaciones elegidas por `creconf.correo.proveedor`: `smtp`
     (`CorreoSmtpServiceImpl`, por defecto, Mailpit) y `brevo` (`CorreoBrevoServiceImpl`). Para probar `prod` en la PC
     contra Mailpit: `MAIL_PROVIDER=smtp` + `SPRING_MAIL_HOST`/`SPRING_MAIL_PORT`.
   - pgcrypto en Supabase vive en el esquema `extensions`: el perfil `prod` lo agrega a la conexión
     (`hikari.data-source-properties.currentSchema=public,extensions`). No se resuelve editando migraciones.
   - **Flyway en prod usa su PROPIA conexión**: `spring.flyway.url=${DB_URL}` + `user`/`password` (el dueño) +
     `spring.flyway.init-sqls[0]=SET search_path TO public, extensions` (con `[0]`: sin índice Spring parte la
     sentencia por la coma). Sin la URL, Spring Boot intenta copiar la conexión de la app (envuelta por
     `UsuarioEnLaBase`) y la app no arranca ("Unable to find suitable method for url": así falló el despliegue
     8b21ec3). Lo vigila `FlywayComoEnProduccionIT`. Antes de publicar algo que toque la conexión, ensayar el jar de
     producción con `SPRING_PROFILES_ACTIVE=prod` contra una base local.
   - Health check público: `/actuator/health` (única ruta de Actuator expuesta, permitida en `WebSecurityConfig`).
   - `Dockerfile`: construcción con `mvn -Pproduction` (ese perfil excluye `vaadin-dev`), ejecución con JRE 21 Alpine,
     usuario sin privilegios y JVM para 512 MB (`JAVA_OPTS`). Medido: 274 MB en reposo, 350 MB de pico.
   - La Data API de Supabase debe quedar apagada. Por si alguien la enciende, V27 deja TODAS las tablas con Row Level
     Security (sin políticas: solo el dueño, que es la app) y quita los permisos de `anon`/`authenticated`/`service_role`.
     **Toda tabla nueva lleva `ALTER TABLE x ENABLE ROW LEVEL SECURITY`** (lo vigila `SeguridadBaseIT`). Ojo: una
     migración no puede hacer `ALTER TABLE` sobre `flyway_schema_history` (Flyway la tiene abierta: se bloquea sola).
   - Endurecimiento 2026-11-15 (rama `feature/seguridad-main`, revisión con la skill security-review de ECC): cabeceras
     en `WebSecurityConfig` (CSP cerrada a la propia app —Vaadin exige `unsafe-inline`/`unsafe-eval` en scripts—,
     Referrer-Policy, Permissions-Policy, HSTS); `creconf.seguridad.csp-conexiones-desarrollo` (solo perfil local) deja
     pasar el LiveReload; sesión de 30 min con `vaadin.closeIdleSessions=true`; `.github/dependabot.yml` (maven,
     actions, docker; sin saltos mayores). Si una pantalla nueva carga algo de otro dominio, la CSP lo bloquea: se
     ve en la consola del navegador ("violates the following Content Security Policy").

## Reglas para las pantallas (frontend)

- Las vistas **solo llaman servicios**: nada de repositorios, `JdbcTemplate` ni reglas de negocio en las vistas.
- Solo componentes **gratuitos** de Vaadin (vaadin-core): nada de Charts, Crud, Grid Pro, Board. Gráficos = barras con Div/CSS.
- Cada vista: `@RolesAllowed({Roles.ADMINISTRADOR, Roles.<SU_ROL>})` y una línea en `Menu.OPCIONES` con su sección
  (Ventas, STRIVO, Diseño, Listas, Producción, Inventario, Catálogo, Despacho, Reportes, Administración, Mi cuenta). `MainLayout` muestra
  cada opción solo si el `@RolesAllowed` de la vista deja entrar al usuario (`AccessAnnotationChecker`); secciones vacías
  no se muestran. Diseño 2026: lista plana, una `SideNav` por sección con su título en mayúsculas pequeñas (sin plegar).
- Enums en pantalla: siempre `getValorBd()`. Moneda y fechas con `Formatos` (`bs`, `fecha`, `fechaHora`).
- Errores: NO try/catch en las vistas. `ManejadorErrores` (registrado en `ConfiguracionVaadin`) muestra como notificación
  las excepciones de negocio, de validación y los `RAISE EXCEPTION` de la BD (`MensajesDeError`); lo demás va al log.
- `idUsuario`/`idEmpleado` para los servicios salen de `UsuarioActual`, nunca de un campo que el usuario escriba.
- Listas = Grid con filtros arriba; crear/editar = Dialog con FormLayout + Binder (validaciones de los DTO); confirmar
  antes de acciones irreversibles (cancelar pedido, anular factura, rechazar pago). Usables a 1366 px sin textos cortados.
- Piezas comunes (`views/comunes`): `Ui` (encabezado, filtros, lista, etiqueta/caja/semáforo, `dialogo` con Guardar,
  `confirmar`, `incompleto()`, `fecha` en español), `FormularioDto` (Binder sobre los records: `enlazar`, `writeRecord`,
  o `valido()` si el record lleva datos que no son campos), `Estados` (color de cada estado), `Selectores` (clientes,
  empleados por área, productos, insumos, proveedores, ciudades), `EditorLineas`, `AvanceEtapas`, `Barras`.
- La interfaz está en es-BO: los decimales se escriben con **coma** (2,5).
- Errores al ABRIR una pantalla (p. ej. /pedidos/999): `ErrorAlAbrirView`; rutas inexistentes o sin permiso: `NoEncontradaView`.
- **Toda vista nueva debe funcionar desde 360 px** (celular), en tablet y en PC (rama `feature/responsive-mobile`,
  detalle y lista de pasos en `docs/DISENO_RESPONSIVO.md`). Puntos de corte: celular < 600, tablet 600–1023,
  PC ≥ 1024 (iguales en `styles.css` y en `Responsivo`). En resumen:
  - Listas: `Responsivo.tarjetas(grid, x -> new Tarjeta(...))` (tarjetas en el celular, misma Grid) y
    `Responsivo.soloPc(columnas)` para lo que sobra en la tablet. Lo que en PC sale con el mouse (tooltip) va en la tarjeta.
  - Acciones de fila: `List<Accion>` usada en `Ui.acciones` (tabla) y `Tarjeta.acciones`/`.botones` (celular). La
    columna de la tabla va con `Ui.anchoAcciones(columna, máximo)`: fija a la derecha y con ancho para todos sus botones.
  - Filtros con `Ui.filtros` (se pliegan) y búsqueda con `Ui.busqueda`; filas de campos con `Ui.filaCampos`;
    `FormLayout` con `Ui.columnas(form, n)`; diálogos con `Ui.dialogo` (pantalla completa en el celular).
  - Teléfonos con `Teclados.telefono`; montos, cantidades y correos reciben su teclado solos.
  - **Sin anchos ni colores en Java** (`setWidth("..px")`, `getStyle()`): clases del tema con variables de Lumo
    (`campo-corto/medio/largo`, `filtro-ancho`, `solo-celular`, `no-pc`...). Excepción: ancho base de columnas de Grid.
  - `MainLayout`: hamburguesa bajo 1024 px (se cierra al navegar), menú del usuario en el avatar y barra inferior
    del celular con los accesos de `Menu.barraInferior` (3-4 por rol).
  - Probar con F12 → modo dispositivo a 360, 390, 768 y 1366 px antes de cada commit.

## Rediseño 2026 (rama `feature/rediseno-y-mejoras-operativas`)

- Guía visual y paleta en `docs/DISENO_VISUAL.md` (Figma "CRECONF – Rediseño 2026"). Interfaz neutra; el morado
  `#6C0087` solo en botón principal, menú activo, foco y enlaces (lila `#C4A3E0` en oscuro). Estados con texto y tonos apagados.
- Tema claro/oscuro: variables en `styles.css` (`html` y `html[theme~="dark"]`), **ningún color fijo fuera de ese bloque**
  (usar `--creconf-*` o las de Lumo). `Tema.java` (comunes) pinta el tema; `usuario.tema_preferido` (V16, 'claro'|'oscuro')
  manda con sesión (`UsuarioService#cambiarTema`, no va a la bitácora); sin sesión se usa localStorage (`creconf-tema`).
- Pantallas sin sesión extienden `PantallaAcceso`: diseño del usuario en Figma (columna centrada de 360 px, isotipo suave
  `images/isotipo-suave.png` en #A271C1, botón morado suave `--creconf-boton-acceso`). El LoginForm de Vaadin 24.5 no usa
  shadow DOM: el orden de "¿Olvidaste…?" va en `components/vaadin-login-form-wrapper.css` y los iconos de los campos se
  ponen en el slot prefix desde `LoginView`. Sin sesión el tema sigue lo último elegido en ese navegador o el del sistema
  operativo. `/images/**` es público (logo, isotipo).
- Fuentes Inter y Barlow Condensed dentro del tema (`themes/creconf/fuentes`, OFL). Títulos con `.titulo-pantalla`.
- Imágenes de marca generadas desde `docs/marca/logo-creconf.jpg` con `java herramientas/icono/GenerarIcono.java`.
- `frontend/src/main/bundles/dev.bundle` se versiona (Vaadin lo regenera si cambia el tema; así no hace falta Node).
- Decisiones de la Fase 0 (respuestas del usuario): control de calidad = rol Producción; las áreas del taller son un
  flujo editable solo por el Admin (los pedidos en curso terminan con el flujo con que empezaron); precio por talla
  editable por el Admin; STRIVO = una línea especial más; Nº de hoja automático y único al confirmar la lista; combos
  COM-001…009 editables; alianzas se cargan desde una pantalla; mapeo de tipos de pago viejos aceptado y el anticipo de
  diseño cuenta para el 50%. Archivos: Supabase Storage en prod, carpeta local en desarrollo.

- Fase 3.1 Clientes (V17): `cliente.fecha_nacimiento` (opcional, ≥ 1900, pasada), `fecha_registro` ("Cliente desde",
  DEFAULT now(), recuperada de la bitácora para los anteriores) y `registrado_por` (de la sesión; vacío en los anteriores
  porque la bitácora no guardaba quién). El trigger `trg_conservar_registro_cliente` las deja de solo lectura.
  `ClienteService`: `registrar(request, idUsuario)`, `actualizarDatos(id, request)`, `cumpleanosDeHoy()` (29-feb → 28
  en año no bisiesto), `cumpleanosDelMes(mes)`. Pantalla: columna "Cliente desde", Ficha (datos + historial de pedidos),
  botón Cumpleaños (`/clientes?cumple=hoy` lo abre) y recordatorio en el Inicio. Prueba: `ClientesIT`.
  **Ojo:** los records que usa `FormularioDto` deben tener solo el constructor canónico (el Binder toma el primero).
- Fase 3.2 Pagos y factura (V18): `tipo_pago_enum` con los 6 tipos (`TipoPago`); los viejos se migraron (Pago Total→Pago
  total, Saldo→Cancelación del saldo restante, Pago Parcial→Amortización, Anticipo→según su % <50/=50/>50).
  `PagoService.registrar(request, Archivos.Subido, idUsuario)`: si el tipo viene vacío se sugiere (`tipoSugerido`); si
  viene, debe calzar con lo ya pagado + en verificación (reglas en `PagoServiceImpl.motivoSiNoCalza`). Guarda
  `porcentaje_del_total`, `detalle` y la imagen del comprobante (`id_archivo_comprobante`; `comprobante_url` queda para
  los viejos). Factura: `descripcion` (vacía = "Confección de uniformes deportivos según pedido …") y "Ver e imprimir"
  (`FacturaDialogos.ver`; `@media print` deja solo la factura). Prueba: `PagosYFacturaIT`.
- Archivos (V18, tabla `archivo`): `ArchivoService.guardarImagen` (PNG/JPG/WebP reconocidos por su contenido, máx.
  `creconf.archivos.max-mb-imagen`=10 al subir; hojas de cálculo `max-mb`=5; si la transacción se deshace, borra el
  archivo). **`OptimizadorImagen`** (antes de guardar): endereza por EXIF, achica a `imagen.max-lado`=2000 px, JPEG 0.85
  (PNG si hay transparencia), sin metadatos; se queda con el original si no gana nada; WebP o ilegibles van tal cual;
  rechaza > `imagen.max-megapixeles`=30; una imagen a la vez (memoria de Render). `AlmacenArchivos`: `AlmacenLocalImpl`
  (carpeta `archivos/`, en .gitignore) o `AlmacenSupabaseImpl` (`creconf.archivos.proveedor=supabase`, bucket privado;
  en prod por `ARCHIVOS_PROVEEDOR`, `SUPABASE_URL`, `SUPABASE_STORAGE_KEY`): 3 intentos ante 5xx/429/sin conexión
  (409 "Duplicate" en un reintento de subir = éxito), caché LRU de 24 MB al leer, revisa el bucket al arrancar (log), y
  la clave `sb_secret_…` va solo en `apikey` (la antigua `service_role` también en `Authorization`). Pruebas:
  `OptimizadorImagenTest`, `AlmacenSupabaseTest` (servidor HTTP de mentira). Pasos para configurarlo en
  `docs/DESPLIEGUE.md` («Archivos en Supabase Storage»). `spring.servlet.multipart.max-file-size=12MB`. Se muestran con
  `VisorImagen` (StreamResource, sin enlaces públicos). Pantalla: `CampoImagen` (subir, arrastrar o Ctrl+V).
  **Pendiente del usuario:** crear el bucket y poner las variables en Render (mientras tanto prod guarda en el disco del
  contenedor, que se borra al redesplegar).

- Fase 3.3a (V19) — dos marcas: `producto.marca` CRECONF (uniformes a pedido) | STRIVO (marca propia, aparte),
  `codigo` (COM-001…, único sin mayúsculas), `venta` 'A pedido' | 'Por unidad' (solo STRIVO), `coleccion`; `linea` es
  opcional. Portafolio COM-001…009 cargado (variante "Surtido / Según diseño"; COM-009 "Única"); tipos Combo y Servicio
  con tiempo 0 (que el Admin los ajuste). Precio por talla = `variante.sobreprecio` como ajuste FIJO en Bs (puede ser
  negativo, niño −20); `ProductoService.preciosPorTalla/fijarPrecioTalla`; nunca precio negativo. Se quitó el trigger que
  escalaba el sobreprecio. STRIVO: `stock_strivo` movido solo por `movimiento_strivo` (trigger, no deja negativo),
  `venta_strivo` (+ detalle) con pago único y anulación que devuelve stock (`StrivoService`). Menú STRIVO: Ventas
  (Asesor; anula solo Admin) y Stock (Almacén maneja, Asesor consulta). Prueba: `StrivoIT`.
- Fase 3.3b (V20) — proformas: `cotizacion.tipo` Personalizado (todo el portafolio, venta cruzada) | STRIVO (solo STRIVO
  por unidad); líneas reales en `cotizacion_detalle` (precio base, `ajuste_talla`, unitario, negociado); `promocion`
  (monto/porcentaje, descuento/recargo, por prenda/documento, vigencia: vencidas no se ofrecen ni se aceptan) y
  `cotizacion_promocion`; `alianza` (club, %) asignada a `cliente.id_alianza` por el Admin (Clientes → Alianza) y aplicada
  sola sobre (subtotal + promociones), con `alianza_aplicada_por`. Total = subtotal + promociones − alianza.
  `ConveniosService` (promos y alianzas, pantallas en Catálogo, solo Admin). PDF con OpenPDF (`ProformaPdf`):
  **en el PDF usar "-" y no "−"** (Helvetica no tiene U+2212). Proformas viejas: solo el texto `detalle_pedido`.
  Descarga/impresión con `Anchor` + `StreamResource` (no `page.open`, que el navegador bloquea). Prueba: `ProformasIT`.
- Fase 3.4 Diseño (V21): pautas del asesor (`diseno.pautas_texto` + `diseno_pauta_imagen`), muestra como IMAGEN con
  versiones (`diseno_muestra`, v1, v2…; `diseno.id_archivo_muestra` = la actual; `archivo_muestra_url` queda para las
  viejas). `DisenoService`: `guardarPautas`, `agregarPautaImagen`/`quitarPautaImagen`, `subirMuestraImagen` (pasa
  Pendiente/Rechazado → En Proceso y avisa al asesor del pedido), `muestras`, `imagen` (solo si es de ese diseño),
  `resumenMensual(anio)`. Nada se cambia con el diseño aprobado. Avisos: tabla `notificacion` + `NotificacionService`
  (`notificar`, `recientes`, `sinLeer`, `marcarLeida` solo el dueño, `marcarTodasLeidas`); en pantalla la `Campana`
  de la barra superior (se recuenta en cada navegación). Pantallas: `DisenoDialogos` (pautas, cargar muestra,
  historial; lo usan Diseño y el detalle del pedido) y pestaña "Control mensual" (no diseñador). `Ui.dialogo` ya no
  guarda con Enter si el contenido tiene un TextArea. Prueba: `DisenoPautasYMuestrasIT`.
- Fase 3.5 Coordinador de listas (V22): rol "Coordinador de listas" (`Roles.COORDINADOR_LISTAS`, área "Coordinación
  de listas" en `AreaPorRol`; su usuario lo crea el Admin). Solo se guarda el RESUMEN de la lista (los nombres siguen
  en Excel, que se puede adjuntar: `ArchivoService.guardarHojaDeCalculo`, .xlsx/.xls/.ods/.csv por contenido).
  Tablas `tipo_prenda_lista` (Conjunto, Solo polera, Solo short; se agregan más), `lista_confirmada` (versión, quién,
  cuándo, tela, modelo, obs. general, motivo, total, respaldo) + `_detalle` (molde × talla × tipo = cantidad) +
  `_observacion` (por talla). Una versión no se modifica (trigger); corregir = versión nueva con motivo. Moldes en
  `MoldeLista`; **tallas editables (V23, `talla_lista`)**: Admin y Coordinador las agregan, renombran, ordenan, ocultan o
  eliminan (solo sin uso) desde Listas → Tallas o con "+ Talla" en el editor. Las listas guardan el TEXTO de la talla:
  al renombrar, las ya confirmadas conservan el nombre; al corregir se permiten las tallas de la versión anterior.
  `ListaConfirmadaService.confirmar`: 1ª vez solo en "Coordinando Lista"; el total debe cuadrar con
  `prendas_a_entregar`; la 1ª asigna `pedido.nro_hoja_trabajo` (HT-2026-0001, único; el `nro_hoja` PED-… sigue siendo
  el código del pedido) y avisa al asesor. Pasar un pedido a "Coordinando Lista" avisa a los coordinadores.
  **El Corte exige lista confirmada** (`ProduccionServiceImpl`; en pruebas `IntegracionBase.listaConfirmada`).
  Hoja de trabajo en PDF: `HojaTrabajoPdf` (encabezado, imagen del diseño — WebP no se imprime —, tablas por molde).
  Reporte `unidades(desde, hasta, línea, cliente)` por fecha de la 1ª confirmación. Pantallas: `listas/ListasView`
  (Por cargar / Confirmadas), `EditorLista`, `ListaDialogos`, `UnidadesPorTallaView` (Reportes), pestaña "Lista" en
  el detalle del pedido; el coordinador no ve montos ni pagos en el detalle (`veMontos()`). Prueba: `ListasIT`.
- Fase 3.6 Producción por áreas (V24): `area_taller` = flujo editable (orden, `meta_horas`, ocultar; solo el Admin, botón
  "Flujo del taller" en Producción; arranca con Corte, Impresión, Confección, Plancha, Terminado, sin metas). Al ENTRAR
  a la primera área el pedido copia el flujo vigente en `pedido_area` (nombre de área incluido), pasa a "En Producción",
  exige lista confirmada + 50% y descuenta material. Control de calidad (rol Producción) registra entrada/salida con
  la hora del sistema (`TallerService.entrar/salir/pasarASiguiente`); demora = horas > meta del área. `bajada_atc`
  (planilla COD. 140502): completo + prendas contadas + quién entrega/recibe (Ventas); incompleto no baja y queda la
  observación; completo → "Listo para Despacho" y aviso al asesor. Los pedidos que empezaron con las 5 etapas fijas
  (`seguimiento_produccion`) terminan con ellas (pestaña "Flujo anterior"); no se mezclan los dos flujos. Pantallas:
  `ProduccionView` (Tablero por áreas, Bajadas a ATC, Métricas, Flujo anterior), `TableroTaller`, `BajadaDialogo`,
  `AreasDialogo`, recorrido en el detalle del pedido; `Formatos.duracion`. Prueba: `TallerIT`.
- Fase 3.7 Salidas del taller (V25, planilla COD. 140503): `salida_taller` (SAL-2026-0001; tipo Muestra/Tallaje/Otro;
  cliente obligatorio salvo "Otro"; asesor, encargado, fecha comprometida ≥ hoy; devolución con fecha, quién recibe
  —empleado— y quién la trajo) + `salida_taller_detalle` (molde, talla del catálogo `talla_lista`, prenda, cantidad).
  Fechas y horas con el Clock. Estado calculado (`EstadoSalida`: Fuera, Vence hoy, Vencido, Devuelto). Devolución
  completa (no parcial). `SalidaTallerService`; pantalla `produccion/SalidasView` (Admin, Producción, Almacén, Asesor);
  recordatorios en el Inicio (vencidas, vencen hoy). Prueba: `SalidasIT`.
- Fase 3.8 Despacho / delivery propio (V26, columnas nuevas en `despacho_agenda`): al SALIR (`marcarEnTransito(Despachos.Salir)`)
  se guarda la hora del sistema (`fecha_salida`), el repartidor (obligatorio en delivery; se sugieren los ya usados) o el
  Nº de guía (obligatorio en envío nacional). Al ENTREGAR (`confirmarEntrega(Despachos.Entregar, idUsuario)`): quién
  recibe (obligatorio salvo envío nacional) y su documento, quién registró, `fecha_entregado` con el Clock (el trigger
  usa `COALESCE`) y constancia `CE-2026-0001` en PDF (`ConstanciaEntregaPdf`: lo entregado sale de la lista confirmada
  por molde × tipo con sus tallas, o de las líneas del pedido). Tiempo en ruta = entrega − salida (o hasta ahora).
  Retraso = no entregado y ya pasó el día programado o la entrega comprometida. Vistas (`Despachos.Vista`): En espera,
  Listos sin recoger (retiro en oficina), Delivery en ruta, Envíos nacionales, Con retraso, Entregados (60 días);
  `seguimiento(vista, texto)` y `conteo()`. Pantalla `despacho/DespachosView` (pestañas Seguimiento, Agenda semanal,
  Por programar; `/despachos?vista=SIN_RECOGER` abre una vista), `ConstanciaDialogo` (también en el detalle del pedido).
  Ventas/ATC entra a Despacho (el cliente recoge en oficina). `Ui.dialogo` tampoco guarda con Enter si hay un ComboBox
  que acepta valores escritos. Prueba: `DespachoIT`.
- Fase 3.9 Recordatorios (sin migración): `RecordatorioService.pendientes(idUsuario, soloLoSuyo)` calcula EN VIVO (no se
  guardan) los pendientes de hoy con el Clock: pagos QR por verificar, muestras de diseño por coordinar (diseño "En
  Proceso" con muestra; con `soloLoSuyo` solo las de los pedidos del asesor), diseños por trabajar (solo los del
  diseñador), listas por cargar, tallajes/muestras que vencen hoy o vencidos, pedidos listos sin recoger, listos sin
  entrega programada, entregas con retraso o de los próximos 7 días, cumpleaños del día, pedidos sin cambio de estado
  por más de 3 días (`DIAS_SIN_CAMBIO`), atrasados, meta de área superada, listos para ATC, reposiciones e insumos.
  Cada `Recordatorio` trae `clave`, texto, cantidad, `ruta` (con parámetros) y `urgente` (van primero). En pantalla,
  `comunes/Pendientes` deja solo los que la persona puede abrir (ruta → vista → `AccessAnnotationChecker`), pone el
  icono y navega. La **campana** (`Campana`) reúne "Pendientes de hoy" + "Avisos" (V21); el número suma los dos y se
  pone rojo si hay algo urgente. El panel "Recordatorios" del Inicio usa la misma fuente. Prueba: `RecordatoriosIT`.
- V28 (rama `feature/ventas-y-control`, 2026-11-21; pedido del cliente + auditoría de seguridad):
  - **Prospectos** (flujo del cliente): "Nuevo cliente" en Clientes puede llevar su primer depósito; queda como
    PROSPECTO = `pedido.confirmado = false`, código `PRO-AAAA-NNNN` (en `nro_hoja` y en `nro_prospecto`, que se
    conserva), sin prendas ni total, sin tope de pago y todo pago es «Anticipo de diseño» (cuenta para el 50%).
    No entra a Pedidos, reportes, ventas ni atrasos (vistas y `reporte_ventas_mensuales` filtran `confirmado`; la
    venta cuenta por `fecha_confirmacion`). El diseño funciona igual. Con el diseño aprobado se **confirma**
    (`PedidoService.confirmarProspecto`: prendas, precios y fecha → número `PED-…`, pasa a «Coordinando Lista»;
    exige que el total cubra lo ya pagado); si no sigue, se **descarta** (Cancelado + motivo). Un pedido confirmado
    no vuelve a prospecto (trigger). `ProspectoService` une cliente + prospecto + depósito en una transacción.
    Pantallas: `ProspectosView` (Ventas), `ProspectoDialogos`, detalle del pedido adaptado. Prueba: `ProspectosIT`.
  - **Rastro de pagos**: `pago.id_usuario_registro`, `id_usuario_verificacion`, `fecha_verificacion`,
    `motivo_rechazo`, y trigger `trg_bitacora_pago` (con autor). `verificar(idPago, idUsuario)`: quien registró
    no verifica (salvo Administrador). `rechazar(idPago, idUsuario, motivo)`: motivo obligatorio y un pago
    verificado no se rechaza si el pedido ya está En Producción o después.
  - **Bitácora solo-agregar**: trigger que rechaza UPDATE/DELETE/TRUNCATE (salvo el SET NULL al borrar un usuario
    sin historial) y entidad `@Immutable`. Ojo: el dueño de la tabla podría desactivar el trigger; para algo
    inalterable de verdad haría falta un rol de base separado.
  - **Precio bajo catálogo**: exige `motivoPrecio` (queda en `pedido.motivo_precio` y en la bitácora como ALERTA con
    autor); precio 0 solo el Administrador. `PedidoService.registrar(request, idUsuario)`.
  - **Contraseñas**: `PoliticaContrasena` mínimo 10, máximo 64 y 72 bytes, sin comunes ni "creconf" (las ya
    guardadas siguen sirviendo). Documento de cliente comparado sin espacios/puntos/guiones.
  - **Verificación en dos pasos (TOTP)**: `Totp` (RFC 6238), secreto cifrado AES-GCM con `CifradoSecretos` y la
    clave `creconf.seguridad.clave-mfa` (`MFA_CLAVE`; local e IT traen una de desarrollo). `MfaService`; se activa
    en Mi cuenta (QR con zxing, `CodigoQr`), el Administrador la quita en Usuarios. Login: `ExitoDeLogin` deja la
    sesión con el único permiso `MFA_PENDIENTE` hasta `VerificarCodigoView`; `SegundoPaso` (BeforeEnter global)
    no deja abrir ninguna otra pantalla. Códigos malos cuentan como intentos fallidos. Pruebas: `MfaIT`, `TotpTest`.
  - `server.servlet.session.tracking-modes=cookie` (el id de sesión nunca va en la URL). Prueba: `ControlPagosIT`.
- V29 (rama `feature/robustez`, 2026-11-22, sobre `feature/ventas-y-control`; preparar el sistema para venderlo):
  - **Permisos también en los servicios**: `@RolesAllowed` en las interfaces de los servicios sensibles (pagos,
    pedidos y prospectos: Admin+Asesor; usuarios, bitácora, reportes, catálogo, convenios, empleados: Admin). Rige
    porque la app tiene `@EnableMethodSecurity(jsr250Enabled)`. **Regla:** todo método nuevo que cambie dinero,
    permisos o configuración lleva `@RolesAllowed` con los mismos roles que su pantalla. Prueba: `PermisosServiciosIT`
    (activa la seguridad de métodos; las demás pruebas corren sin ella).
  - **Autor en la bitácora**: `UsuarioEnLaBase` (BeanPostProcessor) envuelve el DataSource y en cada conexión hace
    `set_config('app.id_usuario', …)` con el usuario de la sesión; `autor_actual()` lo lee en los triggers
    (`registrar_bitacora`, `bitacora_pago`). Sin sesión queda NULL.
  - **Usuario limitado de la base** (preparado): `otorgar_permisos_app()` (V29) y `afterMigrate.sql` (Flyway, cada
    arranque) dan a `creconf_app` —si existe— datos sí, bitácora solo agregar, sin triggers ni historial de Flyway,
    y políticas RLS por tabla. En prod: `DB_APP_USER`/`DB_APP_PASSWORD` (si faltan, entra el dueño como antes);
    Flyway siempre con `DB_USER`. Prueba: `AutorYRolDeLaAppIT`.
  - **Cierre de sesiones**: evento `CuentaCambiada` (rol, deshabilitar/eliminar, contraseña, quitar MFA) →
    `CierreDeSesiones` (después del commit) expira las sesiones de esa cuenta en el `SessionRegistry` salvo la de
    quien hizo el cambio. Llamada interna de Vaadin vencida = `for(;;);[{"meta":{"redirect":{"url":"/login?error=sesion"}}}]`
    (el cliente va al login); página = redirección a `/login?error=sesion`. Los dos muestran el aviso.
  - **Límite por IP** (`LimiteDeIntentosPorIp`, `creconf.seguridad.max-logins-por-ip`=30 cada 15 min) →
    `/login?error=demasiados`. **MFA obligatoria para el Admin** (`creconf.seguridad.mfa-obligatoria-admin`,
    `MFA_OBLIGATORIA_ADMIN`): solo puede usar Mi cuenta hasta activarla (`SegundoPaso`).
  - **Versiones (gratis)**: Spring Boot 3.4 → **3.5.16**; Vaadin 24.5 → **24.8.17**. **No subir Vaadin a 24.9 o más
    (ni 24.7)**: exigen la suscripción paga "extended maintenance" (`VaadinServlet.verifyLicense`; la app no arranca sin
    licencia). `dependabot.yml` las ignora. El salto gratis siguiente es Vaadin 25 (con Spring Boot 4): trabajo aparte.
  - **Respaldo semanal gratis**: `.github/workflows/respaldo.yml` (pg_dump 17 cifrado con openssl, artefacto 30 días;
    secretos `RESPALDO_DB_URL`, `RESPALDO_CLAVE`). Pruebas: `SesionesYLimitesTest`.
- V30 (rama `feature/exportar-y-rendimiento`, 2026-11-22): **descargas en PDF y hoja de cálculo** + rendimiento.
  - `ExportacionService.exportar(Tabla, Formato, idUsuario)`: `.xlsx` con FastExcel (se abre en Excel y en Google
    Sheets; números, montos y fechas como VALORES, encabezado fijo, autofiltro, nunca fórmulas) y PDF con OpenPDF
    (horizontal si hay más de 5 columnas, encabezado repetido, número de página). Topes: 5 000 filas en PDF y 50 000
    en la hoja (`MAX_FILAS_*`; avisan con `ReglaDeNegocioException`). Cada descarga va a la bitácora (SEGURIDAD:
    quién, qué, filtros y filas). La tabla (`dto/Exportacion`) la arma la pantalla con lo que muestra.
  - Pantalla: `comunes/Descargas.botones(exportacion, usuario, () -> tabla)`: botones «PDF» y «Excel»; el archivo se
    genera en el clic (los errores salen como aviso) y lo baja un enlace oculto. Está en Reportes (5 pestañas),
    Unidades por talla, Kardex, Lista de compras, Facturas, Bitácora y Clientes (**solo el Administrador**). Al pedir
    los datos para descargar se pide `MAX_FILAS_XLSX + 1` para que el tope avise en vez de recortar en silencio.
  - Rendimiento: el tablero del taller y «Listas por cargar» (los usan la campana en CADA pantalla y el Inicio)
    preguntaban pedido por pedido (`existsBy…` ×1000): ahora una consulta con `EXISTS/NOT EXISTS`
    (`PedidoRepository.conListaSinFlujoAnterior`, `sinListaConfirmada`, `sinFlujoPorAreas`); listas confirmadas con
    `findAllById`; «Emitir factura» ya no consulta factura por pedido; Producción («Flujo anterior») y Despacho
    («Por programar») usan `TallerService.conFlujoAnterior(ids)` y `DespachoService.conDespacho(ids)` (una consulta
    para toda la lista). La Bitácora cuenta antes de descargar (tiene muchos eventos). `hibernate.default_batch_fetch_size=50`
    (las colecciones perezosas se cargan en lotes). V30: índice en TODAS las llaves foráneas que no tenían (44) +
    `pedido (estado_pedido, fecha_ingreso DESC)`. **Regla:** toda llave foránea nueva lleva su índice, y en las
    vistas nada de consultas dentro de un `filter`/`map` por fila. Medido con el jar de producción y ~20 mil pedidos:
    cada pantalla pasó de 1,2–3,5 s y 1 000–2 600 consultas a 0,4–1,1 s y ~70 (Inicio 3,5 s → 0,8 s). Pruebas:
    `ExportacionIT`, `TallerIT`/`DespachoIT` (las consultas únicas dan lo mismo que pedido por pedido).
  - **Ojo Vaadin:** un componente con `setVisible(false)` NO manda sus cambios al navegador (el enlace oculto de
    `Descargas` se quedaba sin dirección); para ocultar algo que igual debe actualizarse, atributo HTML `hidden`.
- Permisos por rol (auditoría 2026-11-14; el Administrador entra a todo y hace todo):
  - Asesor (Ventas): clientes, cotizaciones, pedidos, pagos, facturas; en Diseño asigna/reasigna diseñador y registra
    lo que dice el cliente (aprobó / pidió cambios); en Reposiciones registra la falla, no cambia su estado.
  - Diseñador: su bandeja; inicia el trabajo y carga la muestra (no aprueba por el cliente ni asigna).
  - Producción (control de calidad): tablero por áreas (entrada/salida), bajada a ATC, reposiciones, ficha técnica.
  - Almacén: inventario, compras, proveedores, stock, despacho.
  - Asesor (ATC) también en Despacho: entrega en oficina y constancia de entrega.
  - Coordinador de listas: Listas confirmadas, Unidades por talla y el detalle del pedido sin montos.
  - Detalle del pedido: lo leen todos los roles del personal (enlace `PedidoDetalleView.enlace` desde sus bandejas);
    Pagos, Facturas, cancelar, reprogramar y cambios de estado solo Asesor y Administrador (`esVentas()`).

- V31 (Sexto ciclo, CU30–CU33):
  - **CU32 Asistencia** (`V31__asistencia.sql`: tabla `asistencia`, una fila por empleado y día, RLS activado, trigger de
    bitácora): `AsistenciaService` (solo Administrador; entrada/salida con la hora del `Clock`, resumen de horas por
    empleado) y `AsistenciaView` (Administración → Asistencia). Las horas se calculan, no se guardan.
  - **CU30 Historial de compras por proveedor**: `CompraService.historialPorProveedor` (Almacén y Administrador, solo
    lectura) y acción «Historial de compras» en `ProveedoresView`.
  - **CU31 Repetir pedido**: `RepetirPedidoService` (`preparar` = vista previa; `repetir` = crea el pedido con
    `PedidoService.registrar`): mismo cliente/línea/prendas, precios de catálogo de hoy, solo variantes habilitadas,
    entrega a +20 días. Botón «Repetir pedido» en `PedidoDetalleView` (`RepetirPedidoDialogo`).
  - **CU33 Mejores clientes**: `ReporteService.mejoresClientes(desde, hasta, limite)` (Administrador) y pestaña
    «Mejores clientes» en `ReportesView` con descarga PDF/Excel.
  - Pruebas nuevas: `AsistenciaIT`, `HistorialComprasIT`, `RepetirPedidoIT`, `MejoresClientesIT`.

## Estado actual

- Backend completo: Ciclos 1–5 (usuarios/catálogo, pedidos/pagos, diseño/producción/reposiciones, inventario/compras,
  despacho/facturación/cotizaciones/reportes) y login seguro. Migraciones V1–V31.
- Publicado en la nube (2026-10-13): https://creconf.onrender.com, con los datos demo de las migraciones (no los reales).
- Frontend completo para el Super Admin (Fases 0–5), y cada rol ve sus pantallas:
  - Ventas: Clientes, Proformas, Pedidos (+ Nuevo pedido y detalle con pestañas), Pagos por verificar, Facturas.
  - STRIVO: Ventas, Stock. Diseño: Bandeja de diseño (+ Control mensual). Listas: Listas confirmadas.
  - Producción: Tablero por áreas (+ Bajadas a ATC, Métricas, Flujo anterior), Reposiciones, Salidas del taller.
  - Inventario: Insumos, Kardex, Compras, Lista de compras, Ficha técnica, Stock de productos.
  - Catálogo: Tipos de producto, Productos, Proveedores, Promociones, Alianzas. Despacho: Despacho y entregas.
  - Reportes (+ Unidades por talla). Administración: Usuarios, Bitácora. Mi cuenta. Inicio: indicadores y recordatorios.
- Rama `feature/rediseno-y-mejoras-operativas` (Rediseño 2026 + Fases 3.1–3.9, V16–V26), cerrada con la Fase 4
  (2026-11-14): barrido de las 32 pantallas en claro/oscuro a 1366 y 390 px sin scroll horizontal ni errores de JS,
  y la campana revisada con cada rol. Falta que el usuario la pruebe y la una a `main`.
- Responsivo (2026-10-14, rama `feature/responsive-mobile`, pendiente de que el usuario la pruebe y la una a `main`):
  todas las pantallas se usan desde el navegador del celular (360 px), la tablet y la PC, y se instala como app
  (PWA: `@PWA` en `CreconfApplication`, ícono base `META-INF/resources/icons/icon.png` generado con
  `herramientas/icono/GenerarIcono.java`, página sin conexión `META-INF/resources/offline.html`).
- Datos reales cargados en la base de desarrollo `creconf` (2026-09-28) desde las hojas de Google Sheets de CRECONF con
  `herramientas/carga_hojas` (ver su README): ~388 pedidos, 254 clientes, 410 pagos, 317 diseños, 214 insumos con
  kárdex, despachos, cotizaciones y stock de poleras de club. Las hojas no traen cantidades ni tallas: cada pedido
  importado tiene una línea genérica (talla "Surtido") con cantidad estimada. Roger, Junior (asesores), Luis y Douglas
  (diseñadores) son empleados con usuario deshabilitado. Las observaciones de los pedidos importados se vaciaron a
  pedido del usuario. `datos/` y `salida/` (datos reales de clientes) están en `.gitignore`: nunca subirlos.
  No se cargaron: prospectos (pestaña SEGUIMIENTOS) ni ventas de poleras de club (no hay tablas para eso).

## Lo que sigue

1. Login seguro terminado en `feature/login-seguro` (2026-10-13) y publicado en `main` a pedido del usuario.
   Los ajustes de edición y de apariencia que el usuario vaya pidiendo van en una rama nueva creada desde `main`.
2. Que el usuario revise las pantallas con cada cuenta y dé su opinión (ajustes de diseño y textos), también
   desde el celular con la lista de `docs/DISENO_RESPONSIVO.md` (sección 4.3).
3. Nube: hecho (regla 9). **Pendiente del usuario:** cambiar las 5 contraseñas demo en la app publicada (siguen las
   del repositorio; lo dejó para después a propósito) y probar ahí la recuperación de contraseña por correo.
   En la nube van datos de demostración o anonimizados, nunca los reales.
4. Prospectos: hecho en V28 (rama `feature/ventas-y-control`, falta que el usuario la pruebe y la una a `main`).
   **Pendiente del usuario:** poner `MFA_CLAVE` en Render y activar la verificación del Administrador; decidir si
   hace falta un tope de descuento para el Asesor y cómo se registran las devoluciones de anticipos.
5. **Pendientes del usuario de la rama de rediseño:** poner las metas (horas) de cada área del taller y decidir si
   "Confección" se llama "Costura" (Producción → Flujo del taller); crear el bucket de Supabase Storage y poner
   `ARCHIVOS_PROVEEDOR`, `SUPABASE_URL`, `SUPABASE_STORAGE_KEY` en Render; ajustar el tiempo de producción de los
   combos y servicios (quedaron en 0); mandar el documento de STRIVO; crear la cuenta del Coordinador de listas.
   Supuestos a confirmar: las devoluciones de salidas son completas (no parciales) y en envío nacional "quién recibe"
   es opcional.

Al probar pantallas con clics conviene hacerlo contra una COPIA de la base (p. ej. `creconf_e2e`, levantando la app con
`-Dspring-boot.run.arguments=--spring.datasource.url=jdbc:postgresql://localhost:5433/creconf_e2e?stringtype=unspecified`)
para no llenar de datos de prueba la base de desarrollo del usuario.
