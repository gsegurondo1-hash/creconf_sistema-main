package com.creconf.frontend.views.comunes;

import com.creconf.backend.dto.Notificaciones;
import com.creconf.backend.dto.Recordatorio;
import com.creconf.backend.service.NotificacionService;
import com.creconf.backend.service.RecordatorioService;
import com.creconf.frontend.seguridad.UsuarioActual;
import com.creconf.frontend.views.Formatos;
import com.vaadin.flow.component.UI;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.dialog.Dialog;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.H4;
import com.vaadin.flow.component.html.NativeButton;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.server.auth.AccessAnnotationChecker;

import java.util.List;

/**
 * Campana de la barra superior. Fase 3.9: reune en un solo lugar
 * <ul>
 *   <li>los <b>pendientes de hoy</b> ({@link RecordatorioService}, calculados en vivo: muestras por coordinar,
 *       listas por cargar, tallajes que vencen, pedidos listos sin recoger, pagos QR por verificar,
 *       cumpleaños, pedidos estancados...), solo los que la persona puede abrir; y</li>
 *   <li>los <b>avisos</b> personales (V21, {@link NotificacionService}), con leido / sin leer.</li>
 * </ul>
 * El numero = pendientes + avisos sin leer; se recuenta en cada navegacion. Tocar una fila abre su pantalla.
 */
public class Campana extends Div {

    private static final int MAXIMO_AVISOS = 20;

    private final NotificacionService avisos;
    private final RecordatorioService recordatorios;
    private final AccessAnnotationChecker permisos;
    private final UsuarioActual usuario;
    private final Integer idUsuario;
    private final Button boton = new Button(VaadinIcon.BELL.create());
    private final Span insignia = new Span();

    public Campana(NotificacionService avisos, RecordatorioService recordatorios, AccessAnnotationChecker permisos,
                   UsuarioActual usuario) {
        this.avisos = avisos;
        this.recordatorios = recordatorios;
        this.permisos = permisos;
        this.usuario = usuario;
        this.idUsuario = usuario.idUsuario();
        addClassName("campana");
        boton.addThemeVariants(ButtonVariant.LUMO_TERTIARY, ButtonVariant.LUMO_ICON);
        boton.addClickListener(e -> abrir());
        insignia.addClassName("campana-insignia");
        add(boton, insignia);
        refrescar();
    }

    /** Vuelve a contar pendientes y avisos sin leer. */
    public void refrescar() {
        List<Recordatorio> pendientes = Pendientes.visibles(recordatorios, permisos, usuario);
        long sinLeer = avisos.sinLeer(idUsuario);
        long total = pendientes.size() + sinLeer;
        insignia.setText(total > 99 ? "99+" : String.valueOf(total));
        insignia.setVisible(total > 0);
        insignia.getElement().getClassList().set("urgente", pendientes.stream().anyMatch(Recordatorio::urgente));
        String texto = total == 0 ? "Pendientes y avisos (todo al día)"
                : "Pendientes y avisos (" + pendientes.size() + (pendientes.size() == 1 ? " pendiente" : " pendientes")
                + ", " + sinLeer + " sin leer)";
        boton.setAriaLabel(texto);
        boton.setTooltipText(texto);
    }

    private void abrir() {
        List<Recordatorio> pendientes = Pendientes.visibles(recordatorios, permisos, usuario);
        List<Notificaciones> lista = avisos.recientes(idUsuario, MAXIMO_AVISOS);
        Dialog[] dialogo = new Dialog[1];
        Div contenido = new Div();
        contenido.addClassName("lista-avisos");

        // ---- pendientes de hoy
        contenido.add(seccion("Pendientes de hoy", pendientes.size()));
        if (pendientes.isEmpty()) {
            contenido.add(Ui.ayuda("Todo al día: no hay pendientes para ti."));
        }
        for (Recordatorio r : pendientes) {
            contenido.add(Pendientes.fila(r, () -> {
                dialogo[0].close();
                Pendientes.abrir(r);
            }));
        }

        // ---- avisos personales
        long sinLeer = lista.stream().filter(n -> !n.leida()).count();
        contenido.add(seccion("Avisos", sinLeer));
        if (lista.isEmpty()) {
            contenido.add(Ui.ayuda("No tienes avisos. Aquí te llegan, por ejemplo, las muestras de diseño listas para mostrar al cliente."));
        }
        for (Notificaciones n : lista) {
            Span titulo = new Span(n.titulo());
            titulo.addClassName("aviso-titulo");
            Span mensaje = new Span(n.mensaje());
            mensaje.addClassName("aviso-mensaje");
            Span fecha = new Span(Formatos.fechaHora(n.fecha()) + (n.leida() ? "" : " · nuevo"));
            fecha.addClassName("texto-ayuda");
            NativeButton fila = new NativeButton();
            fila.add(titulo, mensaje, fecha);
            fila.addClassName("aviso");
            if (!n.leida()) {
                fila.addClassName("sin-leer");
            }
            fila.addClickListener(e -> {
                avisos.marcarLeida(n.idNotificacion(), idUsuario);
                dialogo[0].close();
                refrescar();
                if (n.ruta() != null) {
                    UI.getCurrent().navigate(n.ruta());
                }
            });
            contenido.add(fila);
        }
        dialogo[0] = Ui.ver("Pendientes y avisos", contenido);
        dialogo[0].addClassName("dialogo-angosto");
        if (sinLeer > 0) {
            Button todas = new Button("Marcar leídos", e -> {
                avisos.marcarTodasLeidas(idUsuario);
                dialogo[0].close();
                refrescar();
            });
            todas.addThemeVariants(ButtonVariant.LUMO_TERTIARY);
            dialogo[0].getFooter().addComponentAsFirst(todas);
        }
    }

    private static Div seccion(String titulo, long cantidad) {
        H4 h = new H4(titulo);
        Span n = Ui.etiqueta(String.valueOf(cantidad), Ui.Tono.NEUTRO);
        Div d = new Div(h, n);
        d.addClassName("campana-seccion");
        return d;
    }
}
