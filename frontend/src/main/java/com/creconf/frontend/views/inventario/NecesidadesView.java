package com.creconf.frontend.views.inventario;

import com.creconf.backend.dto.Exportacion;
import com.creconf.backend.dto.InsumoResponse;
import com.creconf.backend.service.ExportacionService;
import com.creconf.backend.dto.RequerimientoInsumoResponse;
import com.creconf.backend.seguridad.Roles;
import com.creconf.backend.service.CompraService;
import com.creconf.backend.service.InsumoService;
import com.creconf.backend.service.InventarioService;
import com.creconf.backend.service.ProveedorService;
import com.creconf.frontend.seguridad.UsuarioActual;
import com.creconf.frontend.views.MainLayout;
import com.creconf.frontend.views.comunes.*;
import com.vaadin.flow.component.grid.Grid;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.router.PageTitle;
import com.vaadin.flow.router.Route;
import jakarta.annotation.security.RolesAllowed;

import java.math.BigDecimal;
import java.util.List;

/**
 * Lista de compras sugerida: lo que piden los pedidos aun sin cortar (segun la
 * ficha tecnica) mas el stock minimo, contra lo que hay. El calculo es del backend.
 */
@Route(value = "necesidades", layout = MainLayout.class)
@PageTitle("Lista de compras | CRECONF")
@RolesAllowed({Roles.ADMINISTRADOR, Roles.ALMACEN})
public class NecesidadesView extends VerticalLayout {

    private final InventarioService inventario;
    private final Grid<RequerimientoInsumoResponse> grid = new Grid<>();

    public NecesidadesView(InventarioService inventario, CompraService compras, ProveedorService proveedores,
                           InsumoService insumos, UsuarioActual usuarioActual, ExportacionService exportacion) {
        this.inventario = inventario;
        setSizeFull();

        grid.addColumn(RequerimientoInsumoResponse::codigoSku).setHeader("SKU").setAutoWidth(true).setFlexGrow(0);
        grid.addColumn(RequerimientoInsumoResponse::nombre).setHeader("Insumo").setFlexGrow(2);
        grid.addColumn(r -> num(r.requerido())).setHeader("Piden los pedidos").setAutoWidth(true).setFlexGrow(0);
        grid.addColumn(r -> num(r.stockMinimo())).setHeader("Stock mínimo").setAutoWidth(true).setFlexGrow(0);
        grid.addColumn(r -> num(r.disponible())).setHeader("Hay").setAutoWidth(true).setFlexGrow(0);
        grid.addComponentColumn(r -> r.faltante().signum() > 0
                ? Ui.etiqueta("Faltan " + num(r.faltante()), Ui.Tono.ERROR) : Ui.etiqueta("Alcanza", Ui.Tono.EXITO))
                .setHeader("Para los pedidos").setAutoWidth(true).setFlexGrow(0);
        grid.addColumn(r -> r.sugerenciaCompra().signum() > 0 ? num(r.sugerenciaCompra()) + " " + r.unidadMedida() : "—")
                .setHeader("Comprar").setAutoWidth(true).setFlexGrow(0);
        Ui.lista(grid).setSizeFull();
        Responsivo.tarjetas(grid, r -> new Tarjeta(r.nombre())
                .subtitulo(r.codigoSku())
                .etiquetas(r.faltante().signum() > 0
                        ? Ui.etiqueta("Faltan " + num(r.faltante()), Ui.Tono.ERROR) : Ui.etiqueta("Alcanza", Ui.Tono.EXITO))
                .dato("Piden los pedidos", num(r.requerido()))
                .dato("Stock mínimo", num(r.stockMinimo()))
                .dato("Hay", num(r.disponible()))
                .dato("Comprar", r.sugerenciaCompra().signum() > 0 ? num(r.sugerenciaCompra()) + " " + r.unidadMedida() : "—"));
        grid.setEmptyStateText("No hace falta comprar nada por ahora.");

        add(Ui.encabezado("Lista de compras sugerida",
                        Ui.secundario("Actualizar", VaadinIcon.REFRESH, e -> refrescar()),
                        Descargas.botones(exportacion, usuarioActual, () -> new Exportacion.Tabla("Lista de compras sugerida",
                                "Piden los pedidos = material de los pedidos sin cortar; Comprar incluye volver al stock mínimo",
                                List.of(Exportacion.Columna.texto("SKU"), Exportacion.Columna.texto("Insumo"),
                                        Exportacion.Columna.texto("Unidad"), Exportacion.Columna.numero("Piden los pedidos"),
                                        Exportacion.Columna.numero("Stock mínimo"), Exportacion.Columna.numero("Hay"),
                                        Exportacion.Columna.numero("Faltan"), Exportacion.Columna.numero("Comprar")),
                                inventario.necesidadesDeCompra().stream().map(r -> java.util.Arrays.<Object>asList(
                                        r.codigoSku(), r.nombre(), r.unidadMedida(), r.requerido(), r.stockMinimo(),
                                        r.disponible(), r.faltante(), r.sugerenciaCompra())).toList())),
                        Ui.primario("Crear compra con lo sugerido", VaadinIcon.CART, e -> {
                            List<InsumoResponse> todos = insumos.listar(org.springframework.data.domain.PageRequest.of(0, 1000)).getContent();
                            List<NuevaCompraDialogo.Linea> sugeridas = grid.getListDataView().getItems()
                                    .filter(r -> r.sugerenciaCompra().signum() > 0)
                                    .map(r -> new NuevaCompraDialogo.Linea(todos.stream()
                                            .filter(i -> i.idInsumo().equals(r.idInsumo())).findFirst().orElseThrow(),
                                            r.sugerenciaCompra(), null))
                                    .toList();
                            if (sugeridas.isEmpty()) {
                                Ui.aviso("No hay nada sugerido para comprar.");
                                return;
                            }
                            NuevaCompraDialogo.abrir(compras, proveedores, insumos, usuarioActual, sugeridas, this::refrescar);
                        })),
                Ui.ayuda("«Piden los pedidos» = material de los pedidos que todavía no se cortaron, según la ficha técnica. "
                        + "«Comprar» incluye lo necesario para volver al stock mínimo."),
                grid);
        refrescar();
    }

    private void refrescar() {
        grid.setItems(inventario.necesidadesDeCompra());
    }

    private static String num(BigDecimal v) {
        return v == null ? "" : v.stripTrailingZeros().toPlainString();
    }
}
