package com.creconf.frontend.views;

import com.creconf.backend.seguridad.Roles;
import com.creconf.frontend.seguridad.UsuarioActual;
import com.creconf.frontend.views.administracion.AsistenciaView;
import com.creconf.frontend.views.administracion.BitacoraView;
import com.creconf.frontend.views.administracion.UsuariosView;
import com.creconf.frontend.views.catalogo.ProductosView;
import com.creconf.frontend.views.catalogo.PromocionesView;
import com.creconf.frontend.views.catalogo.AlianzasView;
import com.creconf.frontend.views.cuenta.MiCuentaView;
import com.creconf.frontend.views.reportes.ReportesView;
import com.creconf.frontend.views.catalogo.ProveedoresView;
import com.creconf.frontend.views.catalogo.TiposProductoView;
import com.creconf.frontend.views.despacho.DespachosView;
import com.creconf.frontend.views.diseno.DisenoView;
import com.creconf.frontend.views.inventario.*;
import com.creconf.frontend.views.listas.ListasView;
import com.creconf.frontend.views.listas.UnidadesPorTallaView;
import com.creconf.frontend.views.produccion.ProduccionView;
import com.creconf.frontend.views.produccion.ReposicionesView;
import com.creconf.frontend.views.produccion.SalidasView;
import com.creconf.frontend.views.strivo.StrivoStockView;
import com.creconf.frontend.views.strivo.StrivoVentasView;
import com.creconf.frontend.views.ventas.ClientesView;
import com.creconf.frontend.views.ventas.CotizacionesView;
import com.creconf.frontend.views.ventas.FacturasView;
import com.creconf.frontend.views.ventas.PagosPorVerificarView;
import com.creconf.frontend.views.ventas.PedidosView;
import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.icon.VaadinIcon;

import java.util.List;

/**
 * Catalogo del menu lateral. Cada pantalla nueva se agrega aqui con su
 * seccion. Quien la ve lo decide el @RolesAllowed de la propia vista
 * (MainLayout lo consulta), asi menu y permisos nunca se contradicen.
 */
final class Menu {

    enum Seccion {
        VENTAS("Ventas", VaadinIcon.CART),
        STRIVO("STRIVO", VaadinIcon.STAR),
        DISENO("Diseño", VaadinIcon.PAINTBRUSH),
        LISTAS("Listas", VaadinIcon.TABLE),
        PRODUCCION("Producción", VaadinIcon.COGS),
        INVENTARIO("Inventario", VaadinIcon.PACKAGE),
        CATALOGO("Catálogo", VaadinIcon.TAGS),
        DESPACHO("Despacho", VaadinIcon.TRUCK),
        REPORTES("Reportes", VaadinIcon.CHART),
        ADMINISTRACION("Administración", VaadinIcon.TOOLS),
        CUENTA("Mi cuenta", VaadinIcon.USER);

        final String titulo;
        final VaadinIcon icono;

        Seccion(String titulo, VaadinIcon icono) {
            this.titulo = titulo;
            this.icono = icono;
        }
    }

    record Opcion(Seccion seccion, String titulo, Class<? extends Component> vista, VaadinIcon icono) {
    }

    static final List<Opcion> OPCIONES = List.of(
            new Opcion(Seccion.VENTAS, "Clientes", ClientesView.class, VaadinIcon.USERS),
            new Opcion(Seccion.VENTAS, "Proformas", CotizacionesView.class, VaadinIcon.FILE_TEXT_O),
            new Opcion(Seccion.VENTAS, "Prospectos", com.creconf.frontend.views.ventas.ProspectosView.class, VaadinIcon.USER_CLOCK),
            new Opcion(Seccion.VENTAS, "Pedidos", PedidosView.class, VaadinIcon.CLIPBOARD_TEXT),
            new Opcion(Seccion.VENTAS, "Pagos por verificar", PagosPorVerificarView.class, VaadinIcon.MONEY_EXCHANGE),
            new Opcion(Seccion.VENTAS, "Facturas", FacturasView.class, VaadinIcon.INVOICE),
            new Opcion(Seccion.STRIVO, "Ventas STRIVO", StrivoVentasView.class, VaadinIcon.CART_O),
            new Opcion(Seccion.STRIVO, "Stock STRIVO", StrivoStockView.class, VaadinIcon.STOCK),
            new Opcion(Seccion.DISENO, "Bandeja de diseño", DisenoView.class, VaadinIcon.PAINTBRUSH),
            new Opcion(Seccion.LISTAS, "Listas confirmadas", ListasView.class, VaadinIcon.TABLE),
            new Opcion(Seccion.PRODUCCION, "Tablero de producción", ProduccionView.class, VaadinIcon.DASHBOARD),
            new Opcion(Seccion.PRODUCCION, "Reposiciones", ReposicionesView.class, VaadinIcon.WRENCH),
            new Opcion(Seccion.PRODUCCION, "Salidas del taller", SalidasView.class, VaadinIcon.SIGN_OUT),
            new Opcion(Seccion.INVENTARIO, "Insumos", InsumosView.class, VaadinIcon.STOCK),
            new Opcion(Seccion.INVENTARIO, "Kardex", KardexView.class, VaadinIcon.LIST_OL),
            new Opcion(Seccion.INVENTARIO, "Compras", ComprasView.class, VaadinIcon.CART),
            new Opcion(Seccion.INVENTARIO, "Lista de compras", NecesidadesView.class, VaadinIcon.LIGHTBULB),
            new Opcion(Seccion.INVENTARIO, "Ficha técnica", FichaTecnicaView.class, VaadinIcon.CLIPBOARD_TEXT),
            new Opcion(Seccion.INVENTARIO, "Stock de productos", StockProductoView.class, VaadinIcon.STORAGE),
            new Opcion(Seccion.CATALOGO, "Tipos de producto", TiposProductoView.class, VaadinIcon.SITEMAP),
            new Opcion(Seccion.CATALOGO, "Productos", ProductosView.class, VaadinIcon.TAG),
            new Opcion(Seccion.CATALOGO, "Proveedores", ProveedoresView.class, VaadinIcon.FACTORY),
            new Opcion(Seccion.CATALOGO, "Promociones", PromocionesView.class, VaadinIcon.TAGS),
            new Opcion(Seccion.CATALOGO, "Alianzas", AlianzasView.class, VaadinIcon.HANDSHAKE),
            new Opcion(Seccion.DESPACHO, "Despacho y entregas", DespachosView.class, VaadinIcon.TRUCK),
            new Opcion(Seccion.REPORTES, "Reportes", ReportesView.class, VaadinIcon.BAR_CHART),
            new Opcion(Seccion.REPORTES, "Unidades por talla", UnidadesPorTallaView.class, VaadinIcon.GRID_SMALL),
            new Opcion(Seccion.ADMINISTRACION, "Usuarios", UsuariosView.class, VaadinIcon.USERS),
            new Opcion(Seccion.ADMINISTRACION, "Asistencia", AsistenciaView.class, VaadinIcon.CLOCK),
            new Opcion(Seccion.ADMINISTRACION, "Bitácora", BitacoraView.class, VaadinIcon.RECORDS),
            new Opcion(Seccion.CUENTA, "Perfil y contraseña", MiCuentaView.class, VaadinIcon.KEY));

    /** Acceso de la barra inferior del celular: titulo corto para que entren 4 en 360 px. */
    record Atajo(String titulo, Class<? extends Component> vista, VaadinIcon icono) {
    }

    private static final Atajo INICIO = new Atajo("Inicio", InicioView.class, VaadinIcon.HOME);

    /**
     * Las 3 o 4 pantallas mas usadas de cada rol (barra inferior en el celular).
     * El menu completo sigue en la hamburguesa. MainLayout vuelve a filtrar por
     * permisos, asi que un atajo nunca lleva a una pantalla prohibida.
     */
    static List<Atajo> barraInferior(UsuarioActual usuario) {
        if (usuario.esAdministrador()) {
            return List.of(INICIO,
                    new Atajo("Pedidos", PedidosView.class, VaadinIcon.CLIPBOARD_TEXT),
                    new Atajo("Producción", ProduccionView.class, VaadinIcon.DASHBOARD),
                    new Atajo("Reportes", ReportesView.class, VaadinIcon.BAR_CHART));
        }
        if (usuario.tieneRol(Roles.ASESOR)) {
            return List.of(INICIO,
                    new Atajo("Pedidos", PedidosView.class, VaadinIcon.CLIPBOARD_TEXT),
                    new Atajo("Pagos", PagosPorVerificarView.class, VaadinIcon.MONEY_EXCHANGE),
                    new Atajo("Clientes", ClientesView.class, VaadinIcon.USERS));
        }
        if (usuario.tieneRol(Roles.DISENADOR)) {
            return List.of(INICIO,
                    new Atajo("Bandeja", DisenoView.class, VaadinIcon.PAINTBRUSH),
                    new Atajo("Mi cuenta", MiCuentaView.class, VaadinIcon.USER));
        }
        if (usuario.tieneRol(Roles.PRODUCCION)) {
            return List.of(INICIO,
                    new Atajo("Tablero", ProduccionView.class, VaadinIcon.DASHBOARD),
                    new Atajo("Reposiciones", ReposicionesView.class, VaadinIcon.WRENCH),
                    new Atajo("Ficha", FichaTecnicaView.class, VaadinIcon.CLIPBOARD_TEXT));
        }
        if (usuario.tieneRol(Roles.ALMACEN)) {
            return List.of(INICIO,
                    new Atajo("Entregas", DespachosView.class, VaadinIcon.CALENDAR_CLOCK),
                    new Atajo("Insumos", InsumosView.class, VaadinIcon.STOCK),
                    new Atajo("Compras", ComprasView.class, VaadinIcon.CART));
        }
        if (usuario.tieneRol(Roles.COORDINADOR_LISTAS)) {
            return List.of(INICIO,
                    new Atajo("Listas", ListasView.class, VaadinIcon.TABLE),
                    new Atajo("Tallas", UnidadesPorTallaView.class, VaadinIcon.GRID_SMALL),
                    new Atajo("Mi cuenta", MiCuentaView.class, VaadinIcon.USER));
        }
        return List.of(INICIO, new Atajo("Mi cuenta", MiCuentaView.class, VaadinIcon.USER));
    }

    private Menu() {
    }
}
