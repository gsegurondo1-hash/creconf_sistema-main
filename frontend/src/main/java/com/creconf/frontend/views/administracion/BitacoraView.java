package com.creconf.frontend.views.administracion;

import com.creconf.backend.dto.BitacoraResponse;
import com.creconf.backend.dto.Exportacion;
import com.creconf.backend.service.ExportacionService;
import com.creconf.frontend.seguridad.UsuarioActual;
import com.creconf.backend.dto.UsuarioResponse;
import com.creconf.backend.seguridad.Roles;
import com.creconf.backend.service.BitacoraService;
import com.creconf.backend.service.UsuarioService;
import com.creconf.frontend.views.Formatos;
import com.creconf.frontend.views.MainLayout;
import com.creconf.frontend.views.comunes.*;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.combobox.ComboBox;
import com.vaadin.flow.component.datepicker.DatePicker;
import com.vaadin.flow.component.dialog.Dialog;
import com.vaadin.flow.component.grid.Grid;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.component.select.Select;
import com.vaadin.flow.router.PageTitle;
import com.vaadin.flow.router.Route;
import jakarta.annotation.security.RolesAllowed;
import org.springframework.data.domain.PageRequest;

import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.TreeSet;

/**
 * CU06 Consultar bitacora: auditoria con filtros por usuario, tabla, accion y
 * fechas; "Ver datos" muestra los valores anteriores y nuevos.
 */
@Route(value = "bitacora", layout = MainLayout.class)
@PageTitle("Bitácora | CRECONF")
@RolesAllowed({Roles.ADMINISTRADOR})
public class BitacoraView extends VerticalLayout {

    private static final String TODAS = "Todas";

    private final BitacoraService bitacora;
    private final Grid<BitacoraResponse> grid = new Grid<>();
    private final ComboBox<UsuarioResponse> usuario = new ComboBox<>("Usuario");
    private final Select<String> tabla = new Select<>();
    private final Select<String> accion = new Select<>();
    private final DatePicker desde = Ui.fecha("Desde");
    private final DatePicker hasta = Ui.fecha("Hasta");

    public BitacoraView(BitacoraService bitacora, UsuarioService usuarios, Clock reloj,
                        ExportacionService exportacion, UsuarioActual actual) {
        this.bitacora = bitacora;
        setSizeFull();

        usuario.setItems(usuarios.listar());
        usuario.setItemLabelGenerator(u -> u.nombre() + " (" + u.email() + ")");
        usuario.setPlaceholder("Todos");
        usuario.setClearButtonVisible(true);
        tabla.setLabel("Tabla");
        List<String> tablas = new ArrayList<>(List.of(TODAS));
        tablas.addAll(bitacora.tablas());
        tabla.setItems(tablas);
        tabla.setValue(TODAS);
        accion.setLabel("Acción");
        accion.setItems(TODAS, "INSERT", "UPDATE", "DELETE", "ALERTA", BitacoraService.ACCION_SEGURIDAD);
        accion.setItemLabelGenerator(a -> TODAS.equals(a) ? TODAS : a + " · " + verbo(a));
        accion.setValue(TODAS);
        LocalDate hoy = LocalDate.now(reloj);
        desde.setValue(hoy.minusDays(7));
        hasta.setValue(hoy);
        usuario.addValueChangeListener(e -> refrescar());
        tabla.addValueChangeListener(e -> refrescar());
        accion.addValueChangeListener(e -> refrescar());
        desde.addValueChangeListener(e -> refrescar());
        hasta.addValueChangeListener(e -> refrescar());

        grid.addColumn(b -> Formatos.fechaHora(b.fechaEvento())).setHeader("Fecha y hora").setAutoWidth(true).setFlexGrow(0);
        grid.addColumn(b -> b.usuario() == null ? "Sistema (BD)" : b.usuario()).setHeader("Usuario").setFlexGrow(1);
        var tablaAfectada = grid.addColumn(BitacoraResponse::tablaAfectada).setHeader("Tabla").setAutoWidth(true).setFlexGrow(0);
        var registro = grid.addColumn(BitacoraResponse::registroAfectado).setHeader("Registro").setAutoWidth(true).setFlexGrow(0);
        grid.addComponentColumn(BitacoraView::etiquetaAccion).setHeader("Acción").setAutoWidth(true).setFlexGrow(0);
        grid.addColumn(BitacoraView::describir).setHeader("Descripción").setFlexGrow(2);
        grid.addComponentColumn(b -> {
            Button ver = new Button("Ver datos", e -> verDatos(b));
            ver.addThemeVariants(ButtonVariant.LUMO_SMALL, ButtonVariant.LUMO_TERTIARY);
            return ver;
        }).setAutoWidth(true).setFlexGrow(0);
        Ui.lista(grid).setSizeFull();
        Responsivo.soloPc(tablaAfectada, registro);
        Responsivo.tarjetas(grid, b -> new Tarjeta(describir(b))
                .subtitulo(Formatos.fechaHora(b.fechaEvento()) + " · " + (b.usuario() == null ? "Sistema (BD)" : b.usuario()))
                .etiquetas(etiquetaAccion(b))
                .dato("Tabla", b.tablaAfectada())
                .dato("Registro", b.registroAfectado() == null ? null : String.valueOf(b.registroAfectado()))
                .botones(List.of(Accion.de(VaadinIcon.SEARCH, "Ver datos", () -> verDatos(b)))));
        grid.setEmptyStateText("No hay eventos con estos filtros.");

        add(Ui.encabezado("Bitácora del sistema", Descargas.botones(exportacion, actual, this::exportable)),
                Ui.filtros(usuario, tabla, accion, desde, hasta),
                Ui.ayuda("Los cambios en pedidos, clientes, insumos y usuarios los registra la base de datos («Sistema (BD)»). "
                        + "Los inicios de sesión y bloqueos aparecen con la acción SEGURIDAD. "
                        + "Nunca se guardan contraseñas."),
                grid);
        refrescar();
    }

    private void refrescar() {
        if (desde.getValue() != null && hasta.getValue() != null && hasta.getValue().isBefore(desde.getValue())) {
            hasta.setInvalid(true);
            hasta.setErrorMessage("«Hasta» es anterior a «Desde»");
            return;
        }
        hasta.setInvalid(false);
        String t = TODAS.equals(tabla.getValue()) ? null : tabla.getValue();
        String a = TODAS.equals(accion.getValue()) ? null : accion.getValue();
        Integer u = usuario.getValue() == null ? null : usuario.getValue().idUsuario();
        grid.setItems(q -> bitacora.buscar(t, a, u, desde.getValue(), hasta.getValue(),
                PageRequest.of(q.getPage(), q.getPageSize())).stream());
    }

    /** Los eventos con los filtros de la pantalla (una fila de mas para que el tope avise y no recorte en silencio). */
    private Exportacion.Tabla exportable() {
        String t = TODAS.equals(tabla.getValue()) ? null : tabla.getValue();
        String a = TODAS.equals(accion.getValue()) ? null : accion.getValue();
        Integer u = usuario.getValue() == null ? null : usuario.getValue().idUsuario();
        // La bitacora crece rapido: primero se cuenta (consulta liviana) y solo si cabe se traen los eventos
        long total = bitacora.buscar(t, a, u, desde.getValue(), hasta.getValue(), PageRequest.of(0, 1)).getTotalElements();
        if (total > ExportacionService.MAX_FILAS_XLSX) {
            throw new com.creconf.backend.exception.ReglaDeNegocioException("Son " + total + " eventos y se descargan hasta "
                    + ExportacionService.MAX_FILAS_XLSX + ". Acorta las fechas o filtra por usuario, tabla o acción.");
        }
        List<BitacoraResponse> eventos = bitacora.buscar(t, a, u, desde.getValue(), hasta.getValue(),
                PageRequest.of(0, ExportacionService.MAX_FILAS_XLSX + 1)).getContent();
        String filtros = (desde.getValue() == null ? "" : "Desde " + Formatos.fecha(desde.getValue()) + " ")
                + (hasta.getValue() == null ? "" : "hasta " + Formatos.fecha(hasta.getValue()))
                + (u == null ? "" : " · Usuario: " + usuario.getValue().nombre())
                + (t == null ? "" : " · Tabla: " + t) + (a == null ? "" : " · Acción: " + a);
        return new Exportacion.Tabla("Bitácora", filtros.trim(),
                List.of(Exportacion.Columna.fechaHora("Fecha y hora"), Exportacion.Columna.texto("Usuario"),
                        Exportacion.Columna.texto("Acción"), Exportacion.Columna.texto("Tabla"),
                        Exportacion.Columna.entero("Registro"), Exportacion.Columna.texto("Descripción")),
                eventos.stream().map(b -> java.util.Arrays.<Object>asList(b.fechaEvento(),
                        b.usuario() == null ? "Sistema (BD)" : b.usuario(), b.accion(), b.tablaAfectada(),
                        b.registroAfectado(), describir(b))).toList());
    }

    private static Span etiquetaAccion(BitacoraResponse b) {
        return Ui.etiqueta(b.accion(), switch (b.accion()) {
            case "INSERT" -> Ui.Tono.EXITO;
            case "UPDATE" -> Ui.Tono.INFO;
            case "DELETE" -> Ui.Tono.ERROR;
            default -> Ui.Tono.ALERTA;
        });
    }

    private static String verbo(String accion) {
        return switch (accion) {
            case "INSERT" -> "Registró";
            case "UPDATE" -> "Modificó";
            case "DELETE" -> "Eliminó";
            case "ALERTA" -> "Alerta";
            case BitacoraService.ACCION_SEGURIDAD -> "Acceso y cuentas";
            default -> accion;
        };
    }

    /** "Modificó pedido #12" / "Alerta en insumo #3: Stock bajo". Tambien se usa en el Inicio. */
    public static String describir(BitacoraResponse b) {
        if (BitacoraService.ACCION_SEGURIDAD.equals(b.accion()) && b.datosNuevos() != null) {
            // "Inicio de sesión fallido (intento 2 de 5) · ventas@creconf.com"
            Object correo = b.datosNuevos().get("correo");
            return b.datosNuevos().get("mensaje") + (correo == null ? "" : " · " + correo);
        }
        String base = verbo(b.accion()) + ("ALERTA".equals(b.accion()) ? " en " : " ") + b.tablaAfectada() + " #" + b.registroAfectado();
        Object nombre = b.datosNuevos() != null ? b.datosNuevos().get("nombre")
                : b.datosAnteriores() != null ? b.datosAnteriores().get("nombre") : null;
        Object hoja = b.datosNuevos() != null ? b.datosNuevos().get("nro_hoja") : null;
        Object mensaje = b.datosNuevos() != null ? b.datosNuevos().get("mensaje") : null;
        return base + (hoja != null ? " (" + hoja + ")" : nombre != null ? " «" + nombre + "»" : "")
                + (mensaje != null ? ": " + mensaje : "");
    }

    /** Campo por campo: antes, despues y si cambio. */
    private record Cambio(String campo, String antes, String despues, boolean cambio) {
    }

    private void verDatos(BitacoraResponse b) {
        Map<String, Object> antes = b.datosAnteriores() == null ? Collections.emptyMap() : b.datosAnteriores();
        Map<String, Object> despues = b.datosNuevos() == null ? Collections.emptyMap() : b.datosNuevos();
        List<Cambio> filas = new ArrayList<>();
        for (String campo : new TreeSet<>(union(antes, despues))) {
            String a = texto(antes.get(campo));
            String d = texto(despues.get(campo));
            boolean cambio = !antes.isEmpty() && !despues.isEmpty() && !Objects.equals(a, d);
            filas.add(new Cambio(campo, a, d, cambio));
        }
        filas.sort((x, y) -> Boolean.compare(y.cambio(), x.cambio())); // lo que cambio, primero

        Grid<Cambio> g = new Grid<>();
        g.addColumn(Cambio::campo).setHeader("Campo").setAutoWidth(true).setFlexGrow(0);
        g.addColumn(Cambio::antes).setHeader("Antes").setFlexGrow(1);
        g.addColumn(Cambio::despues).setHeader("Después").setFlexGrow(1);
        g.setPartNameGenerator(c -> c.cambio() ? "fila-cambio" : null);
        g.setItems(filas);
        g.setAllRowsVisible(true);
        Ui.lista(g);
        Responsivo.tarjetas(g, c -> {
            Tarjeta t = new Tarjeta(c.campo()).dato("Antes", c.antes()).dato("Después", c.despues());
            if (c.cambio()) {
                t.addClassName("tl-resaltada");
            }
            return t;
        });

        Dialog d = new Dialog();
        d.setHeaderTitle(describir(b) + " · " + Formatos.fechaHora(b.fechaEvento()));
        d.add(new VerticalLayout(Ui.ayuda("Resaltados: los campos que cambiaron."), g));
        d.addClassNames("dialogo-formulario", "dialogo-ancho");
        d.getFooter().add(new Button("Cerrar", e -> d.close()));
        d.open();
    }

    private static java.util.Set<String> union(Map<String, Object> a, Map<String, Object> b) {
        java.util.Set<String> s = new java.util.HashSet<>(a.keySet());
        s.addAll(b.keySet());
        return s;
    }

    private static String texto(Object v) {
        return v == null ? "" : String.valueOf(v);
    }
}
