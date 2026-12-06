package com.creconf.frontend.views.listas;

import com.creconf.backend.dto.Listas;
import com.creconf.backend.entity.EstadoPedido;
import com.creconf.backend.seguridad.Roles;
import com.creconf.backend.service.ListaConfirmadaService;
import com.creconf.frontend.seguridad.UsuarioActual;
import com.creconf.frontend.views.Formatos;
import com.creconf.frontend.views.MainLayout;
import com.creconf.frontend.views.comunes.*;
import com.creconf.frontend.views.ventas.PedidoDetalleView;
import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.grid.Grid;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.component.tabs.TabSheet;
import com.vaadin.flow.router.PageTitle;
import com.vaadin.flow.router.Route;
import com.vaadin.flow.router.RouteParameters;
import jakarta.annotation.security.RolesAllowed;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

/**
 * Fase 3.5 · Coordinador de listas: pedidos en "Coordinando Lista" que esperan su lista
 * confirmada y las listas ya confirmadas (ver, corregir con una version nueva, hoja de trabajo
 * en PDF e historial). No muestra pagos ni montos.
 */
@Route(value = "listas", layout = MainLayout.class)
@PageTitle("Listas | CRECONF")
@RolesAllowed({Roles.ADMINISTRADOR, Roles.COORDINADOR_LISTAS})
public class ListasView extends VerticalLayout {

    private static final Set<EstadoPedido> SE_PUEDE_CORREGIR =
            EnumSet.of(EstadoPedido.COORDINANDO_LISTA, EstadoPedido.EN_PRODUCCION, EstadoPedido.LISTO_PARA_DESPACHO);

    private final ListaConfirmadaService listas;
    private final UsuarioActual usuarioActual;
    private final Grid<Listas.PedidoLista> porCargar = new Grid<>();
    private final Grid<Listas.PedidoLista> confirmadas = new Grid<>();
    private final TabSheet pestanas = new TabSheet();

    public ListasView(ListaConfirmadaService listas, UsuarioActual usuarioActual) {
        this.listas = listas;
        this.usuarioActual = usuarioActual;
        setSizeFull();

        porCargar.addComponentColumn(p -> enlacePedido(p.idPedido(), p.nroHoja())).setHeader("Pedido").setAutoWidth(true).setFlexGrow(0);
        porCargar.addColumn(Listas.PedidoLista::cliente).setHeader("Cliente").setFlexGrow(2);
        var linea = porCargar.addColumn(Listas.PedidoLista::linea).setHeader("Línea").setAutoWidth(true).setFlexGrow(0);
        porCargar.addColumn(Listas.PedidoLista::prendas).setHeader("Prendas").setAutoWidth(true).setFlexGrow(0);
        porCargar.addColumn(p -> Formatos.fecha(p.fechaEntrega())).setHeader("Entrega").setAutoWidth(true).setFlexGrow(0);
        var asesor = porCargar.addColumn(Listas.PedidoLista::asesor).setHeader("Asesor").setFlexGrow(1);
        Ui.anchoAcciones(porCargar.addComponentColumn(p -> Ui.acciones(accionesPorCargar(p))).setHeader("Acciones"), 2);
        Ui.lista(porCargar).setSizeFull();
        Responsivo.soloPc(linea, asesor);
        Responsivo.tarjetas(porCargar, p -> new Tarjeta(enlacePedido(p.idPedido(), p.nroHoja()))
                .subtitulo(p.cliente())
                .dato("Prendas", String.valueOf(p.prendas()))
                .dato("Entrega", Formatos.fecha(p.fechaEntrega()))
                .dato("Línea", p.linea())
                .dato("Asesor", p.asesor())
                .botones(accionesPorCargar(p)));
        porCargar.setEmptyStateText("No hay pedidos esperando su lista. Llegan aquí cuando Ventas los pasa a «Coordinando Lista».");

        confirmadas.addColumn(p -> p.nroHojaTrabajo()).setHeader("Hoja de trabajo").setAutoWidth(true).setFlexGrow(0);
        confirmadas.addComponentColumn(p -> enlacePedido(p.idPedido(), p.nroHoja())).setHeader("Pedido").setAutoWidth(true).setFlexGrow(0);
        confirmadas.addColumn(Listas.PedidoLista::cliente).setHeader("Cliente").setFlexGrow(2);
        confirmadas.addColumn(Listas.PedidoLista::prendas).setHeader("Prendas").setAutoWidth(true).setFlexGrow(0);
        var version = confirmadas.addColumn(p -> "v" + p.versionVigente()).setHeader("Versión").setAutoWidth(true).setFlexGrow(0);
        var fecha = confirmadas.addColumn(p -> Formatos.fechaHora(p.fechaLista())).setHeader("Confirmada").setAutoWidth(true).setFlexGrow(0);
        confirmadas.addComponentColumn(p -> Estados.pedido(p.estado())).setHeader("Estado").setAutoWidth(true).setFlexGrow(0);
        Ui.anchoAcciones(confirmadas.addComponentColumn(p -> Ui.acciones(accionesConfirmada(p))).setHeader("Acciones"), 2);
        Ui.lista(confirmadas).setSizeFull();
        Responsivo.soloPc(version, fecha);
        Responsivo.tarjetas(confirmadas, p -> new Tarjeta(p.nroHojaTrabajo())
                .subtitulo(p.cliente())
                .etiquetas(Estados.pedido(p.estado()))
                .dato("Pedido", enlacePedido(p.idPedido(), p.nroHoja()))
                .dato("Prendas", String.valueOf(p.prendas()))
                .dato("Versión", "v" + p.versionVigente() + " · " + Formatos.fechaHora(p.fechaLista()))
                .botones(accionesConfirmada(p)));
        confirmadas.setEmptyStateText("Aún no hay listas confirmadas.");

        pestanas.setSizeFull();
        pestanas.add("Por cargar", porCargar);
        pestanas.add("Confirmadas", confirmadas);

        add(Ui.encabezado("Listas confirmadas",
                        Ui.secundario("Tallas", VaadinIcon.RESIZE_H, e -> TallasDialogo.abrir(listas)),
                        Ui.secundario("Actualizar", VaadinIcon.REFRESH, e -> refrescar())),
                Ui.ayuda("Los nombres y números se siguen trabajando en el Excel. Aquí se carga solo el resumen: cuántas prendas "
                        + "de cada tipo van en cada talla, por molde. El total debe cuadrar con el pedido. Al confirmar se asigna "
                        + "el Nº de hoja de trabajo y el pedido puede entrar a Corte."),
                pestanas);
        refrescar();
    }

    private void refrescar() {
        List<Listas.PedidoLista> pendientes = listas.porCargar();
        porCargar.setItems(pendientes);
        confirmadas.setItems(listas.confirmadas(200));
        pestanas.getTabAt(0).setLabel("Por cargar (" + pendientes.size() + ")");
    }

    private List<Accion> accionesPorCargar(Listas.PedidoLista p) {
        return List.of(Accion.de(VaadinIcon.TABLE, "Cargar lista",
                () -> EditorLista.abrir(listas, p, null, usuarioActual.idUsuario(), this::refrescar)).exito());
    }

    private List<Accion> accionesConfirmada(Listas.PedidoLista p) {
        List<Accion> a = new ArrayList<>();
        a.add(Accion.de(VaadinIcon.FILE_TABLE, "Ver lista y hoja de trabajo", () -> ver(p)));
        if (SE_PUEDE_CORREGIR.contains(p.estado())) {
            a.add(Accion.de(VaadinIcon.EDIT, "Corregir (nueva versión)",
                    () -> EditorLista.abrir(listas, p, listas.vigente(p.idPedido()).orElseThrow(), usuarioActual.idUsuario(),
                            this::refrescar)));
        }
        return a;
    }

    /** Lista vigente, enlaces del PDF y el historial de versiones (cada una se puede abrir). */
    private void ver(Listas.PedidoLista p) {
        ListaDialogos.ver(listas, p.idPedido(), null);
    }

    private Component enlacePedido(Integer idPedido, String nroHoja) {
        Button b = new Button(nroHoja, e -> getUI().ifPresent(ui -> ui.navigate(PedidoDetalleView.class,
                new RouteParameters("id", String.valueOf(idPedido)))));
        b.addThemeVariants(ButtonVariant.LUMO_TERTIARY_INLINE);
        return b;
    }

}
