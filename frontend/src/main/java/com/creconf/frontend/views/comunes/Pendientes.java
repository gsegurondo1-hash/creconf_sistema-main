package com.creconf.frontend.views.comunes;

import com.creconf.backend.dto.Recordatorio;
import com.creconf.backend.service.RecordatorioService;
import com.creconf.frontend.seguridad.UsuarioActual;
import com.vaadin.flow.component.UI;
import com.vaadin.flow.component.icon.Icon;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.router.QueryParameters;
import com.vaadin.flow.router.RouteConfiguration;
import com.vaadin.flow.server.auth.AccessAnnotationChecker;

import java.util.List;

/**
 * Fase 3.9: los recordatorios del {@link RecordatorioService} que la persona puede abrir (segun el
 * {@code @RolesAllowed} de la pantalla a la que lleva cada uno), su icono y como abrirlos. Lo usan la
 * campana de la barra superior y el panel del Inicio, asi los dos muestran lo mismo.
 */
public final class Pendientes {

    private Pendientes() {
    }

    public static List<Recordatorio> visibles(RecordatorioService servicio, AccessAnnotationChecker permisos,
                                              UsuarioActual usuario) {
        RouteConfiguration rutas = RouteConfiguration.forSessionScope();
        return servicio.pendientes(usuario.idUsuario(), !usuario.esAdministrador()).stream()
                .filter(r -> rutas.getRoute(r.pantalla()).map(permisos::hasAccess).orElse(false))
                .toList();
    }

    public static void abrir(Recordatorio r) {
        int i = r.ruta().indexOf('?');
        if (i < 0) {
            UI.getCurrent().navigate(r.ruta());
        } else {
            UI.getCurrent().navigate(r.ruta().substring(0, i), QueryParameters.fromString(r.ruta().substring(i + 1)));
        }
    }

    /** Fila clicable: icono, titulo, detalle y flecha. Los urgentes llevan la marca "urgente". */
    public static com.vaadin.flow.component.html.Div fila(Recordatorio r, Runnable alAbrir) {
        com.vaadin.flow.component.html.Div icono = new com.vaadin.flow.component.html.Div(icono(r));
        icono.addClassName("recordatorio-icono");
        com.vaadin.flow.component.html.Span t = new com.vaadin.flow.component.html.Span(r.titulo());
        t.addClassName("recordatorio-titulo");
        com.vaadin.flow.component.html.Span det = new com.vaadin.flow.component.html.Span(r.detalle());
        det.addClassName("recordatorio-detalle");
        com.vaadin.flow.component.html.Div textos = new com.vaadin.flow.component.html.Div(t, det);
        textos.addClassName("recordatorio-textos");
        com.vaadin.flow.component.html.Div fila = new com.vaadin.flow.component.html.Div(icono, textos,
                VaadinIcon.ANGLE_RIGHT.create());
        fila.addClassName("recordatorio");
        if (r.urgente()) {
            fila.addClassName("urgente");
        }
        fila.getElement().setAttribute("role", "link");
        fila.getElement().setAttribute("tabindex", "0");
        fila.addClickListener(e -> alAbrir.run());
        fila.getElement().addEventListener("keydown", e -> alAbrir.run()).setFilter("event.key === 'Enter'");
        return fila;
    }

    public static Icon icono(Recordatorio r) {
        return (switch (r.clave()) {
            case Recordatorio.PAGOS_QR -> VaadinIcon.QRCODE;
            case Recordatorio.MUESTRAS -> VaadinIcon.PICTURE;
            case Recordatorio.LISTAS -> VaadinIcon.TABLE;
            case Recordatorio.PROSPECTOS -> VaadinIcon.USER_CLOCK;
            case Recordatorio.DISENOS -> VaadinIcon.PAINTBRUSH;
            case Recordatorio.TALLAJES -> VaadinIcon.SIGN_OUT;
            case Recordatorio.SIN_RECOGER -> VaadinIcon.PACKAGE;
            case Recordatorio.POR_PROGRAMAR -> VaadinIcon.CALENDAR_CLOCK;
            case Recordatorio.ENTREGA_RETRASO -> VaadinIcon.TRUCK;
            case Recordatorio.ENTREGAS_SEMANA -> VaadinIcon.CALENDAR;
            case Recordatorio.CUMPLEANOS -> VaadinIcon.GIFT;
            case Recordatorio.ESTANCADOS -> VaadinIcon.HOURGLASS;
            case Recordatorio.ATRASADOS -> VaadinIcon.CLOCK;
            case Recordatorio.META_AREA -> VaadinIcon.TIMER;
            case Recordatorio.LISTOS_ATC -> VaadinIcon.ARROW_DOWN;
            case Recordatorio.REPOSICIONES -> VaadinIcon.WRENCH;
            case Recordatorio.INSUMOS -> VaadinIcon.STOCK;
            default -> VaadinIcon.BELL_O;
        }).create();
    }
}
