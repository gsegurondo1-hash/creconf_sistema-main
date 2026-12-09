package com.creconf.frontend.views.administracion;

import com.creconf.backend.dto.Asistencias;
import com.creconf.backend.dto.EmpleadoResponse;
import com.creconf.backend.seguridad.Roles;
import com.creconf.backend.service.AsistenciaService;
import com.creconf.backend.service.EmpleadoService;
import com.creconf.frontend.seguridad.UsuarioActual;
import com.creconf.frontend.views.Formatos;
import com.creconf.frontend.views.MainLayout;
import com.creconf.frontend.views.comunes.*;
import com.vaadin.flow.component.combobox.ComboBox;
import com.vaadin.flow.component.datepicker.DatePicker;
import com.vaadin.flow.component.grid.Grid;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.component.textfield.TextField;
import com.vaadin.flow.router.PageTitle;
import com.vaadin.flow.router.Route;
import jakarta.annotation.security.RolesAllowed;

import java.time.Clock;
import java.time.LocalDate;
import java.util.List;

/**
 * Sexto ciclo · CU32 Controlar asistencia de empleados. El Administrador marca la entrada y la salida
 * (la hora la pone el sistema), consulta un periodo y ve el resumen de horas por empleado.
 */
@Route(value = "asistencia", layout = MainLayout.class)
@PageTitle("Asistencia | CRECONF")
@RolesAllowed(Roles.ADMINISTRADOR)
public class AsistenciaView extends VerticalLayout {

    private final AsistenciaService asistencias;
    private final EmpleadoService empleados;
    private final UsuarioActual usuarioActual;
    private final Clock clock;
    private final Grid<Asistencias.Fila> grid = new Grid<>();
    private final Grid<Asistencias.Resumen> resumen = new Grid<>();
    private final DatePicker desde = Ui.fecha("Desde");
    private final DatePicker hasta = Ui.fecha("Hasta");
    private final ComboBox<EmpleadoResponse> empleado = new ComboBox<>("Empleado");

    public AsistenciaView(AsistenciaService asistencias, EmpleadoService empleados, UsuarioActual usuarioActual,
                          Clock clock) {
        this.asistencias = asistencias;
        this.empleados = empleados;
        this.usuarioActual = usuarioActual;
        this.clock = clock;
        setSizeFull();

        LocalDate hoy = LocalDate.now(clock);
        desde.setValue(hoy.withDayOfMonth(1));
        hasta.setValue(hoy);
        desde.addValueChangeListener(e -> refrescar());
        hasta.addValueChangeListener(e -> refrescar());
        empleado.setItems(empleados.listarTodos().stream().filter(EmpleadoResponse::habilitado).toList());
        empleado.setItemLabelGenerator(e -> e.nombre() + " · " + e.areaResponsable());
        empleado.setClearButtonVisible(true);
        empleado.setPlaceholder("Todos");
        empleado.addValueChangeListener(e -> refrescar());

        grid.addColumn(a -> Formatos.fecha(a.fecha())).setHeader("Fecha").setAutoWidth(true).setFlexGrow(0);
        grid.addColumn(Asistencias.Fila::empleado).setHeader("Empleado").setFlexGrow(2);
        var area = grid.addColumn(Asistencias.Fila::area).setHeader("Área").setFlexGrow(1).setWidth("120px");
        grid.addColumn(a -> Formatos.hora(a.horaEntrada())).setHeader("Entrada").setAutoWidth(true).setFlexGrow(0);
        grid.addColumn(a -> a.horaSalida() == null ? "—" : Formatos.hora(a.horaSalida())).setHeader("Salida")
                .setAutoWidth(true).setFlexGrow(0);
        grid.addColumn(a -> Formatos.duracionMinutos(a.minutos())).setHeader("Horas").setAutoWidth(true).setFlexGrow(0);
        grid.addComponentColumn(this::estado).setHeader("Estado").setAutoWidth(true).setFlexGrow(0);
        var obs = grid.addColumn(a -> a.observacion() == null ? "" : a.observacion()).setHeader("Observación")
                .setFlexGrow(1).setWidth("140px");
        Ui.anchoAcciones(grid.addComponentColumn(a -> Ui.acciones(acciones(a))).setHeader("Acciones"), 1);
        Ui.lista(grid).setSizeFull();
        Responsivo.soloPc(area, obs);
        Responsivo.tarjetas(grid, a -> new Tarjeta(a.empleado())
                .subtitulo(Formatos.fecha(a.fecha()))
                .etiquetas(estado(a))
                .dato("Entrada", Formatos.hora(a.horaEntrada()))
                .dato("Salida", a.horaSalida() == null ? null : Formatos.hora(a.horaSalida()))
                .dato("Horas", a.minutos() == null ? null : Formatos.duracionMinutos(a.minutos()))
                .dato("Observación", a.observacion())
                .botones(acciones(a)));
        grid.setEmptyStateText("No hay asistencias en este periodo.");

        resumen.addColumn(Asistencias.Resumen::empleado).setHeader("Empleado").setFlexGrow(2);
        resumen.addColumn(Asistencias.Resumen::area).setHeader("Área").setFlexGrow(1);
        resumen.addColumn(Asistencias.Resumen::dias).setHeader("Días").setAutoWidth(true).setFlexGrow(0);
        resumen.addColumn(r -> Formatos.duracionMinutos(r.minutosTotales())).setHeader("Total de horas")
                .setAutoWidth(true).setFlexGrow(0);
        resumen.addColumn(Asistencias.Resumen::sinSalida).setHeader("Sin salida").setAutoWidth(true).setFlexGrow(0);
        Ui.lista(resumen);
        resumen.setAllRowsVisible(true);
        resumen.setEmptyStateText("Sin horas cerradas en este periodo.");

        add(Ui.encabezado("Asistencia de empleados",
                        Ui.primario("Marcar entrada", VaadinIcon.SIGN_IN, e -> marcarEntrada()),
                        Ui.secundario("Actualizar", VaadinIcon.REFRESH, e -> refrescar())),
                Ui.ayuda("Marca la entrada y la salida del personal; la hora la pone el sistema. "
                        + "Un empleado tiene una sola asistencia por día."),
                Ui.filtros(desde, hasta, empleado), grid, new com.vaadin.flow.component.html.H4("Horas por empleado"),
                resumen);
        refrescar();
    }

    private void refrescar() {
        if (desde.getValue() == null || hasta.getValue() == null) {
            return;
        }
        if (hasta.getValue().isBefore(desde.getValue())) {
            Ui.aviso("La fecha final no puede ser anterior a la inicial");
            return;
        }
        Integer id = empleado.getValue() == null ? null : empleado.getValue().idEmpleado();
        grid.setItems(asistencias.listar(desde.getValue(), hasta.getValue(), id));
        List<Asistencias.Resumen> r = asistencias.resumen(desde.getValue(), hasta.getValue());
        resumen.setItems(id == null ? r : r.stream().filter(x -> x.idEmpleado().equals(id)).toList());
    }

    private Span estado(Asistencias.Fila a) {
        return a.abierta() ? Ui.etiqueta("En el taller", Ui.Tono.INFO) : Ui.etiqueta("Completa", Ui.Tono.EXITO);
    }

    private List<Accion> acciones(Asistencias.Fila a) {
        return a.abierta()
                ? List.of(Accion.de(VaadinIcon.SIGN_OUT, "Marcar salida", () -> marcarSalida(a)).exito())
                : List.of();
    }

    private void marcarSalida(Asistencias.Fila a) {
        Ui.confirmar("Marcar salida", "¿Marcar la salida de " + a.empleado() + " ahora?", "Marcar salida", () -> {
            Asistencias.Fila f = asistencias.marcarSalida(a.idAsistencia(), usuarioActual.idUsuario());
            Ui.exito("Salida de " + f.empleado() + " · " + Formatos.duracionMinutos(f.minutos()));
            refrescar();
        });
    }

    private void marcarEntrada() {
        ComboBox<EmpleadoResponse> quien = new ComboBox<>("Empleado");
        quien.setItems(empleados.listarTodos().stream().filter(EmpleadoResponse::habilitado).toList());
        quien.setItemLabelGenerator(e -> e.nombre() + " · " + e.areaResponsable());
        quien.setRequiredIndicatorVisible(true);
        TextField observacion = new TextField("Observación");
        observacion.setMaxLength(300);
        VerticalLayout contenido = new VerticalLayout(quien, observacion);
        contenido.setPadding(false);
        Ui.dialogo("Marcar entrada", contenido, "Marcar entrada", () -> {
            quien.setInvalid(quien.getValue() == null);
            if (quien.getValue() == null) {
                throw Ui.incompleto();
            }
            Asistencias.Fila f = asistencias.marcarEntrada(quien.getValue().idEmpleado(), observacion.getValue(),
                    usuarioActual.idUsuario());
            Ui.exito("Entrada de " + f.empleado() + " a las " + Formatos.hora(f.horaEntrada()));
            refrescar();
        });
    }
}
