package com.creconf.frontend.views.produccion;

import com.creconf.backend.dto.Taller;
import com.creconf.backend.service.TallerService;
import com.creconf.frontend.views.comunes.Barras;
import com.creconf.frontend.views.comunes.Responsivo;
import com.creconf.frontend.views.comunes.Tarjeta;
import com.creconf.frontend.views.comunes.Ui;
import com.vaadin.flow.component.AttachEvent;
import com.vaadin.flow.component.datepicker.DatePicker;
import com.vaadin.flow.component.grid.Grid;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.util.List;

/**
 * Metricas del taller por area en un periodo: cuantos pedidos salieron de cada area, horas promedio,
 * la meta y cuantos la pasaron (demoras). Barras: promedio de cada area.
 */
class MetricasTaller extends VerticalLayout {

    private final TallerService taller;
    private final DatePicker desde = Ui.fecha("Desde");
    private final DatePicker hasta = Ui.fecha("Hasta");
    private final Grid<Taller.Metrica> grid = new Grid<>();
    private final Div barras = new Div();

    MetricasTaller(TallerService taller, Clock clock) {
        this.taller = taller;
        setPadding(false);
        LocalDate hoy = LocalDate.now(clock);
        desde.setValue(hoy.withDayOfMonth(1));
        hasta.setValue(hoy);
        desde.addClassName("filtro-ancho");
        hasta.addClassName("filtro-ancho");
        desde.addValueChangeListener(e -> cargar());
        hasta.addValueChangeListener(e -> cargar());

        grid.addColumn(Taller.Metrica::area).setHeader("Área").setFlexGrow(2);
        grid.addColumn(Taller.Metrica::pasos).setHeader("Pedidos").setAutoWidth(true).setFlexGrow(0);
        grid.addColumn(m -> TableroTaller.duracion(m.promedioHoras())).setHeader("Promedio").setAutoWidth(true).setFlexGrow(0);
        grid.addColumn(m -> m.metaHoras() == null ? "sin meta" : TableroTaller.duracion(m.metaHoras())).setHeader("Meta").setAutoWidth(true).setFlexGrow(0);
        grid.addComponentColumn(m -> m.metaHoras() == null ? Ui.etiqueta("—", Ui.Tono.APAGADO)
                : Ui.etiqueta(m.demorados() + " con demora", m.demorados() > 0 ? Ui.Tono.ERROR : Ui.Tono.EXITO))
                .setHeader("Demoras").setAutoWidth(true).setFlexGrow(0);
        Ui.lista(grid).setAllRowsVisible(true);
        Responsivo.tarjetas(grid, m -> new Tarjeta(m.area())
                .dato("Pedidos", String.valueOf(m.pasos()))
                .dato("Promedio", TableroTaller.duracion(m.promedioHoras()))
                .dato("Meta", m.metaHoras() == null ? "sin meta" : TableroTaller.duracion(m.metaHoras()))
                .dato("Con demora", m.metaHoras() == null ? null : String.valueOf(m.demorados())));
        grid.setEmptyStateText("Sin áreas.");
        barras.addClassName("panel");

        add(Ui.filtros(desde, hasta),
                Ui.ayuda("Cuenta las salidas de cada área en el periodo. La demora se mide contra la meta de horas del área "
                        + "(la configura el Administrador en «Flujo del taller»). El recorrido completo de cada pedido está "
                        + "en su detalle, pestaña Producción."),
                grid, barras);
    }

    @Override
    protected void onAttach(AttachEvent e) {
        cargar();
    }

    private void cargar() {
        if (desde.getValue() == null || hasta.getValue() == null) {
            return;
        }
        List<Taller.Metrica> m = taller.metricas(desde.getValue(), hasta.getValue());
        grid.setItems(m);
        barras.removeAll();
        List<Barras.Fila> filas = m.stream().filter(x -> x.promedioHoras() != null)
                .map(x -> new Barras.Fila(x.area(), x.promedioHoras(),
                        x.metaHoras() != null && x.promedioHoras().compareTo(x.metaHoras()) > 0 ? Ui.Tono.ERROR : Ui.Tono.INFO))
                .toList();
        if (!filas.isEmpty()) {
            barras.add(Ui.ayuda("Horas promedio por área (en rojo, las que pasan su meta)"),
                    Barras.horizontales(filas, (BigDecimal v) -> TableroTaller.duracion(v)));
        }
    }
}
