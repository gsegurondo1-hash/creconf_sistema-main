# Diseño responsivo de CRECONF

CRECONF se usa desde el navegador de un celular (desde **360 px** de ancho), de una tablet o de
la PC, con las mismas pantallas y los mismos permisos. Este documento explica cómo está hecho,
qué piezas comunes usar en una pantalla nueva y cómo probarlo.

> Se abre desde el navegador del celular con la misma dirección que en la PC (en la nube,
> https://creconf.onrender.com) y además se puede **instalar como app** (PWA): ver la sección 5.

## 1. Puntos de corte

| Dispositivo | Ancho | Menú | Listas | Formularios y diálogos |
|---|---|---|---|---|
| Celular | **< 600 px** | Hamburguesa ☰ + barra inferior con 3-4 accesos del rol | Tarjetas | 1 columna; diálogos a pantalla completa con botones fijos abajo |
| Tablet | **600–1023 px** | Hamburguesa ☰ (el menú se abre encima) | Tabla sin las columnas secundarias | 2 columnas |
| PC | **≥ 1024 px** | Menú lateral fijo, como siempre | Tabla completa | Las columnas de siempre |

Los anchos están en dos lugares que **deben coincidir**:

- `frontend/src/main/frontend/themes/creconf/styles.css` (media queries `599.98px` y `1023.98px`).
- `Responsivo.TABLET_DESDE = 600` y `Responsivo.PC_DESDE = 1024` (para lo que decide el servidor).

En pantallas táctiles (`@media (pointer: coarse)`, celular o tablet) los botones, campos y filas
miden al menos **44 px** (variable `--creconf-toque`) y los campos usan letra de 16 px, así el
iPhone no hace zoom solo al escribir. El zoom con los dedos **no** está bloqueado.

## 2. Piezas comunes (`views/comunes`)

| Pieza | Para qué |
|---|---|
| `Responsivo.tarjetas(grid, item -> new Tarjeta(...))` | La lista se ve como tarjetas en el celular. Es la **misma Grid**: carga por páginas, clic en la fila, detalles y filtros siguen funcionando. |
| `Responsivo.soloPc(columna...)` | Columnas secundarias que en la tablet se ocultan (en el celular van en la tarjeta). |
| `Responsivo.alCambiar(componente, tamaño -> ...)` / `Responsivo.actual()` | Para lo poco que el servidor necesita saber del tamaño. El navegador avisa solo al cruzar un punto de corte. |
| `Tarjeta` | Tarjeta de una fila: `.subtitulo()`, `.etiquetas()`, `.dato("Total", ...)`, `.nota()`, `.extra()`, `.acciones(lista)` (menú ⋯), `.botones(lista)`, `.pie(componente)`. Los datos vacíos no se muestran. |
| `Accion.de(icono, texto, () -> ...)` (+ `.exito()`, `.peligro()`, `.habilitada(b)`) | Una acción de fila, definida una vez. Se dibuja con `Ui.acciones(lista)` (iconos en la tabla), `Ui.menuAcciones(lista)` (menú ⋯) o `Ui.botones(lista)` (botones con texto). |
| `Ui.anchoAcciones(columna, maximo)` | Columna "Acciones" de la tabla: fija a la derecha (si la tabla no entra a lo ancho, el resto se desplaza por debajo y las acciones siguen a la vista) y con ancho para su máximo de botones. |
| `Ui.filtros(campos...)` | En el celular los filtros se pliegan detrás del botón **Filtros**. |
| `Ui.busqueda(placeholder, alCambiar)` | Búsqueda de una lista: queda siempre a la vista, no se pliega. |
| `Ui.filaCampos(campos...)` | Varios campos en una fila (agregar línea); en el celular quedan uno debajo de otro. |
| `Ui.columnas(formLayout, enPc)` | 1 columna en el celular, 2 desde 30em y `enPc` desde 50em. |
| `Ui.dialogo(...)` | Ya es responsivo: en el celular ocupa toda la pantalla con los botones fijos abajo. Más ancho en la PC: `addClassName("dialogo-ancho")` o `"dialogo-muy-ancho"`; más angosto: `"dialogo-angosto"`. |
| `Teclados.telefono(etiqueta)` | Campo de teléfono con el teclado de teléfono. Montos (`BigDecimalField`), cantidades (`IntegerField`) y correos (`EmailField`) reciben su teclado solos (lo instala `MainLayout`). |

Clases CSS útiles del tema: `solo-celular`, `no-celular`, `solo-pc`, `no-pc` (mostrar u ocultar
según el ancho), `campo-corto`, `campo-medio`, `campo-largo`, `filtro-ancho` (anchos de campos,
que en el celular pasan a todo el ancho), `barra-acciones` (botones fijos abajo en el celular).

La barra inferior de cada rol se define en `Menu.barraInferior`. El menú lateral sigue saliendo
de `Menu.OPCIONES` y del `@RolesAllowed` de cada vista, igual que en la PC.

## 3. Cómo hacer responsiva una pantalla nueva

1. **Sin anchos en Java.** Nada de `setWidth("320px")` en campos o diálogos ni
   `getStyle().set(...)` con tamaños o colores: usa las clases del tema o crea una en `styles.css`
   con variables de Lumo (`var(--lumo-space-m)`, `var(--lumo-font-size-s)`...). Única excepción:
   el ancho base de una **columna** de Grid (`column.setWidth`), que solo se ve en la PC.
2. **Listas:** después de `Ui.lista(grid)`, agrega `Responsivo.tarjetas(...)` con lo importante
   de la fila (título, estado, 2 a 5 datos) y marca con `Responsivo.soloPc(...)` las columnas que
   sobran en la tablet. Todo lo que en la PC se ve solo pasando el mouse (`setTooltipGenerator`,
   `title`) tiene que estar en la tarjeta: en el celular no hay mouse.
3. **Acciones de fila:** un método `List<Accion> acciones(item)` usado en la tabla
   (`Ui.anchoAcciones(grid.addComponentColumn(x -> Ui.acciones(acciones(x))).setHeader("Acciones"), máximo)`)
   y en la tarjeta (`.acciones(...)` o `.botones(...)`). Si la acción es la
   tarea principal de esa pantalla (Completar etapa, Verificar pago), usa `.botones(...)` o `.pie(...)`
   para que sea un botón grande.
4. **Filtros** con `Ui.filtros(...)` y búsqueda con `Ui.busqueda(...)`.
5. **Formularios:** `FormLayout` + `Ui.columnas(form, n)`; diálogos con `Ui.dialogo(...)`.
   Si la pantalla es un formulario largo (como Nuevo pedido), divídela con títulos (`H3`) y pon los
   botones en una `barra-acciones` que en el celular queda fija abajo.
6. **Prueba a 360, 390, 768 y 1366 px** (sección 4) antes de hacer el commit.

Ejemplo (lista con tarjetas y acciones):

```java
grid.addColumn(Proveedor::getNombre).setHeader("Proveedor").setFlexGrow(2);
var correo = grid.addColumn(Proveedor::getEmail).setHeader("Correo").setFlexGrow(1);
Ui.anchoAcciones(grid.addComponentColumn(p -> Ui.acciones(acciones(p))).setHeader("Acciones"), 1);
Ui.lista(grid).setSizeFull();
Responsivo.soloPc(correo);
Responsivo.tarjetas(grid, p -> new Tarjeta(p.getNombre())
        .dato("Teléfono", p.getTelefono())
        .dato("Correo", p.getEmail())
        .acciones(acciones(p)));

private List<Accion> acciones(Proveedor p) {
    return List.of(Accion.de(VaadinIcon.EDIT, "Editar", () -> abrir(p)));
}
```

## 4. Cómo probar

### 4.1 En Chrome (o Edge) de la PC

1. Levanta la app (`mvn -pl frontend spring-boot:run`) y abre http://localhost:8080.
2. Pulsa **F12** y luego **Ctrl + Shift + M** (o el ícono de celular y tablet, "Toggle device
   toolbar"). Arriba aparece una barra con el tamaño de la pantalla.
3. En el menú de dispositivos elige **Dimensions: Responsive** y escribe el ancho y alto:
   - **360 × 740**: celular Android chico. Debes ver la hamburguesa ☰, el avatar a la derecha,
     la barra inferior y las listas como tarjetas.
   - **390 × 844**: iPhone 12/13/14 (también está en la lista como "iPhone 12 Pro").
   - **768 × 1024**: tablet (iPad Mini). Tabla sin algunas columnas, menú con hamburguesa y sin
     barra inferior.
   - **1366 × 768**: PC. Todo como antes: menú lateral fijo y tablas completas.
4. Recarga la página (**F5**) después de cambiar a modo celular, para que Chrome simule también la
   pantalla táctil (botones de 44 px).
5. Qué revisar en cada pantalla: que **no haya barra de desplazamiento horizontal**, que los
   textos se lean sin zoom y que todos los botones se puedan tocar.

### 4.2 En tu celular, por la red Wi-Fi de tu casa

El celular y la PC tienen que estar en **la misma red Wi-Fi**.

1. **IP de tu PC:** en PowerShell escribe `ipconfig`. Busca el adaptador "Wi-Fi" y anota la
   **Dirección IPv4**, por ejemplo `192.168.1.35`.
2. **Abre el puerto 8080 en el Firewall de Windows** (una sola vez). Abre PowerShell **como
   administrador** y escribe:

   ```powershell
   New-NetFirewallRule -DisplayName "CRECONF 8080 (red local)" -Direction Inbound -Protocol TCP -LocalPort 8080 -Action Allow -Profile Private
   ```

   Debe responder con los datos de la regla (`Enabled: True`). Tu red Wi-Fi tiene que estar como
   **red privada** (Configuración → Red e Internet → Wi-Fi → tu red → Tipo de perfil de red:
   Privada). Para quitar la regla después:
   `Remove-NetFirewallRule -DisplayName "CRECONF 8080 (red local)"`.
3. **`server.address`:** no hace falta cambiar nada. Spring Boot, si no se le dice otra cosa,
   escucha en todas las interfaces de red (`0.0.0.0`), no solo en `localhost`. Si alguna vez
   alguien agrega `server.address=localhost`, el celular ya no podrá entrar; en ese caso, en
   `frontend/src/main/resources/application-local.properties` (solo el perfil local), debe ir
   `server.address=0.0.0.0`.
4. Levanta la app como siempre y en el navegador del celular abre `http://192.168.1.35:8080` (con
   tu IP). Debe aparecer la pantalla de inicio de sesión.
5. Límites en local: es `http` (sin candado), y los enlaces de los correos de Mailpit apuntan a
   `localhost` (sirven en la PC, no en el celular). En la nube (https://creconf.onrender.com)
   no existen estos límites.

### 4.3 Lista de comprobación por rol (en el celular)

Marca cada punto entrando con la cuenta del rol (ver README):

**Administrador** (`admin@creconf.com`)
- [ ] Entra, ve el inicio con indicadores en una columna, "Ventas y cobros" y "Pedidos por estado".
- [ ] La barra inferior muestra Inicio · Pedidos · Producción · Reportes.
- [ ] ☰ abre el menú con todas las secciones; al elegir una opción el menú se cierra solo.
- [ ] Reportes: las 5 pestañas se ven como tarjetas.
- [ ] Usuarios: el menú ⋯ de un usuario muestra Cambiar rol, Reenviar enlace, Deshabilitar, Eliminar.
- [ ] El avatar (arriba a la derecha) muestra nombre, rol, Mi cuenta, Cambiar contraseña y Cerrar sesión.

**Ventas** (`ventas@creconf.com`): tarea principal, registrar un pedido y su pago
- [ ] Pedidos → **Filtros** → filtra por estado; toca un pedido y se abre su detalle.
- [ ] Nuevo pedido: elige cliente (o créalo con ⊕), agrega una línea, toca "Personalizar" y carga
      dos dorsales; **Registrar** (abajo) guarda el pedido.
- [ ] En el detalle → pestaña Pagos → Registrar pago: el monto abre el teclado numérico.
- [ ] Pagos por verificar: cada pago tiene botones grandes Verificar / Rechazar.

**Diseño** (`diseno@creconf.com`): tarea principal, atender su bandeja
- [ ] Bandeja: cada diseño es una tarjeta con su estado y la observación del cliente.
- [ ] Menú ⋯ → Iniciar trabajo, Cargar muestra (pega un enlace), El cliente aprobó / pidió cambios.

**Producción** (`produccion@creconf.com`): tarea principal, avanzar etapas
- [ ] Tablero: "Completar …" es un botón grande en cada etapa en curso.
- [ ] Pedidos en el taller: barra de 5 etapas y botón "Iniciar …"; el aviso de "50 % pagado" se lee en la tarjeta.
- [ ] Reposiciones → Registrar falla: el diálogo ocupa la pantalla y los botones quedan abajo.

**Almacén** (`almacen@creconf.com`): tarea principal, entregas e inventario
- [ ] Entregas → Pendientes: el teléfono del cliente se puede tocar para llamar; ⋯ → Confirmar entrega.
- [ ] Insumos: buscar por nombre; ⋯ → Ajuste manual (la cantidad abre el teclado decimal).
- [ ] Compras → Nueva compra: agregar 2 insumos y cambiar su cantidad y costo en las tarjetas.

## 5. Instalarla como app (PWA)

CRECONF es una *Progressive Web App*: se instala desde el navegador, queda con su ícono (las
iniciales **CR** en azul) en la pantalla de inicio y se abre a pantalla completa, sin la barra
del navegador. No hay que bajar nada de Play Store ni App Store. Es la misma aplicación web: los
datos siempre vienen del servidor, así que **necesita internet**; sin conexión muestra una página
"No hay conexión" con un botón **Reintentar**.

**La instalación necesita HTTPS.** Funciona con https://creconf.onrender.com y, en la PC, con
http://localhost:8080 (los navegadores tratan `localhost` como seguro). Desde el celular por la red
de la casa (`http://192.168.x.x:8080`, sección 4.2) la app se usa pero **no se puede instalar**,
porque esa dirección no tiene HTTPS.

### Android (Chrome)

1. Abre **https://creconf.onrender.com** en Chrome y espera a que cargue la pantalla de inicio de sesión.
2. Toca el menú **⋮** (arriba a la derecha) → **Instalar aplicación** (en algunos teléfonos dice
   **Agregar a la pantalla principal**). A veces Chrome muestra solo un aviso abajo, "Instalar CRECONF".
3. Confirma con **Instalar**. Aparece el ícono **CR** en la pantalla de inicio y en el cajón de apps.
4. Ábrela desde ese ícono: se ve sin barra de direcciones, con la barra superior en azul.

Para desinstalarla: mantén presionado el ícono → **Desinstalar** (o *Información de la app* → Desinstalar).

### iPhone (Safari)

1. Abre **https://creconf.onrender.com** en **Safari**.
2. Toca el botón **Compartir** (el cuadrado con la flecha hacia arriba, abajo en el centro).
3. Baja en la lista y toca **Agregar a pantalla de inicio**.
4. Deja el nombre **CRECONF** y toca **Agregar**. El ícono **CR** queda en la pantalla de inicio.

Para quitarla: mantén presionado el ícono → **Eliminar app**.

### Cosas a saber

- **Iniciar sesión:** en Android la app comparte la sesión con Chrome. En iPhone la app instalada
  tiene su propia sesión: la primera vez hay que entrar con el correo y la contraseña aunque ya
  estuvieras conectado en Safari.
- **Versiones nuevas:** no hay que reinstalar. Al desplegar una versión, la app la toma sola la
  próxima vez que se abre (si no, ciérrala del todo y vuelve a abrirla).
- **Plan gratis de Render:** si nadie usó la app en 15 minutos, la primera apertura tarda cerca de
  un minuto y medio (ver docs/DESPLIEGUE.md).
- **Para desarrolladores:** la configuración está en `@PWA` de `CreconfApplication` (nombre,
  colores, `offlinePath`). Vaadin genera el manifiesto, el service worker (`sw.js`) y los íconos de
  todos los tamaños (16 a 512 px, y las pantallas de carga del iPhone) a partir de
  `frontend/src/main/resources/META-INF/resources/icons/icon.png` (1024 × 1024), que se genera con
  `java herramientas/icono/GenerarIcono.java <destino>`. Cuando haya logo oficial, basta con
  reemplazar `icon.png` por un PNG cuadrado de al menos 512 px. La página sin conexión es
  `META-INF/resources/offline.html` (solo puede usar lo que el service worker guardó: ella misma,
  el manifiesto y los íconos). Spring Security deja públicos solo esos archivos (lo hace
  `VaadinWebSecurity`); todo lo demás sigue pidiendo iniciar sesión.

## 6. Lo que queda a propósito así

- **Exportar e imprimir:** hoy ninguna pantalla exporta ni imprime, así que no hay nada que
  adaptar. Si se agrega, conviene que funcione igual en el celular (descargar un archivo).
- **Gráfico de barras por mes:** en el celular el valor exacto de cada barra no aparece al tocar
  (en la PC sale al pasar el mouse); los números están en Reportes → Ventas por mes.
- **Tablet:** ve la tabla (sin las columnas secundarias). Lo que en la PC sale al pasar el mouse,
  en la tablet puede requerir girarla o usar la PC; el teléfono de las entregas sí está en la tabla.
