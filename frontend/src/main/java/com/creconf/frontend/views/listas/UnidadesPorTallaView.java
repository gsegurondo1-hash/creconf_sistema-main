package com.creconf.frontend.views.listas;

import com.creconf.backend.dto.ClienteResponse;
import com.creconf.backend.dto.Listas;
import com.creconf.backend.entity.MoldeLista;
import com.creconf.backend.seguridad.Roles;
import com.creconf.backend.service.ClienteService;
import com.creconf.backend.dto.Exportacion;
import com.creconf.backend.exception.ReglaDeNegocioException;
import com.creconf.backend.service.ExportacionService;
import com.creconf.backend.service.ListaConfirmadaService;
import com.creconf.frontend.seguridad.UsuarioActual;
import com.creconf.frontend.views.Formatos;
import com.creconf.frontend.views.MainLayout;
import com.creconf.frontend.views.comunes.Descargas;
import com.creconf.frontend.views.comunes.Ui;
import com.vaadin.flow.component.combobox.ComboBox;
import com.vaadin.flow.component.datepicker.DatePicker;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.H4;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.dom.Element;
import com.vaadin.flow.router.PageTitle;
import com.vaadin.flow.router.Route;
import jakarta.annotation.security.RolesAllowed;

import java.time.Clock;
import java.time.LocalDate;
import java.util.*;

/**
 * Fase 3.5 · Reporte de unidades por talla y por tipo de prenda en un periodo (p. ej. cuántas
 * poleras L y cuántos conjuntos M salieron en noviembre), filtrable por línea y por cliente.
 * Cuenta la lista vigente de los pedidos cuya lista se confirmó por primera vez en el periodo.
 */
@Route(value = "reportes/tallas", layout = MainLayout.class)
@PageTitle("Unidades por talla | CRECONF")
@RolesAllowed({Roles.ADMINISTRADOR, Roles.COORDINADOR_LISTAS, Roles.PRODUCCION})
public class UnidadesPorTallaView extends VerticalLayout {

    private final ListaConfirmadaService listas;
    private final DatePicker desde = Ui.fecha("Desde");
    private final DatePicker hasta = Ui.fecha("Hasta");
    private final ComboBox<String> linea = new ComboBox<>("Línea");
    private final ComboBox<ClienteResponse> cliente;
    private final Div resultado = new Div();

    public UnidadesPorTallaView(ListaConfirmadaService listas, ClienteService clientes, Clock clock,
                                ExportacionService exportacion, UsuarioActual usuario) {
        this.listas = listas;
        setSizeFull();
        LocalDate hoy = LocalDate.now(clock);
        desde.setValue(hoy.withDayOfMonth(1));
        hasta.setValue(hoy);
        desde.addClassName("filtro-ancho");
        hasta.addClassName("filtro-ancho");
        linea.setItems(listas.lineas());
        linea.setClearButtonVisible(true);
        linea.setPlaceholder("Todas");
        linea.addClassName("filtro-ancho");
        cliente = com.creconf.frontend.views.comunes.Selectores.cliente(clientes, "Cliente");
        cliente.setPlaceholder("Todos");
        cliente.addClassName("campo-largo");
        desde.addValueChangeListener(e -> cargar());
        hasta.addValueChangeListener(e -> cargar());
        linea.addValueChangeListener(e -> cargar());
        cliente.addValueChangeListener(e -> cargar());

        resultado.addClassName("lista-tablas");
        add(Ui.encabezado("Unidades por talla", Descargas.botones(exportacion, usuario, this::tabla)),
                Ui.ayuda("Prendas de las listas confirmadas en el periodo, por molde, talla y tipo de prenda. "
                        + "Cuenta la versión vigente de cada lista; los pedidos cancelados no se cuentan."),
                Ui.filtros(desde, hasta, linea, cliente), resultado);
        cargar();
    }

    private void cargar() {
        resultado.removeAll();
        if (desde.getValue() == null || hasta.getValue() == null) {
            resultado.add(Ui.ayuda("Elige el periodo."));
            return;
        }
        Listas.Reporte r = listas.unidades(desde.getValue(), hasta.getValue(), linea.getValue(),
                cliente.getValue() == null ? null : cliente.getValue().idCliente());

        Span total = new Span(r.total() + " prendas · " + r.pedidos() + (r.pedidos() == 1 ? " pedido" : " pedidos"));
        total.addClassName("total-estimado");
        resultado.add(total);
        if (r.filas().isEmpty()) {
            resultado.add(Ui.ayuda("No hay listas confirmadas en ese periodo con esos filtros."));
            return;
        }

        // totales por tipo de prenda
        Map<String, Long> porTipo = new LinkedHashMap<>();
        r.filas().forEach(f -> porTipo.merge(f.tipoPrenda(), f.unidades(), Long::sum));
        List<String> tipos = new ArrayList<>(porTipo.keySet());
        StringBuilder sb = new StringBuilder();
        porTipo.forEach((t, n) -> sb.append(sb.isEmpty() ? "" : " · ").append(t).append(": ").append(n));
        Span detalle = new Span(sb.toString());
        detalle.addClassName("texto-ayuda");
        resultado.add(detalle);

        for (MoldeLista m : MoldeLista.values()) {
            List<Listas.Unidades> delMolde = r.filas().stream().filter(f -> f.molde() == m).toList();
            if (delMolde.isEmpty()) {
                continue;
            }
            long totalMolde = delMolde.stream().mapToLong(Listas.Unidades::unidades).sum();
            H4 titulo = new H4(m.getValorBd() + " · " + totalMolde);
            titulo.addClassName("lista-molde-titulo");
            Element tabla = new Element("table");
            tabla.getClassList().add("tabla-tallas");
            Element cab = new Element("tr");
            cab.appendChild(celda("th", "Talla", null));
            tipos.forEach(t -> cab.appendChild(celda("th", t, null)));
            cab.appendChild(celda("th", "Total", null));
            tabla.appendChild(new Element("thead").appendChild(cab));
            Element cuerpo = new Element("tbody");
            for (String talla : r.tallasDe(m)) {
                long fila = delMolde.stream().filter(f -> f.talla().equals(talla)).mapToLong(Listas.Unidades::unidades).sum();
                if (fila == 0) {
                    continue;
                }
                Element tr = new Element("tr");
                tr.appendChild(celda("td", talla, "talla"));
                for (String t : tipos) {
                    long n = delMolde.stream().filter(f -> f.talla().equals(talla) && f.tipoPrenda().equals(t))
                            .mapToLong(Listas.Unidades::unidades).sum();
                    tr.appendChild(celda("td", n == 0 ? "" : String.valueOf(n), "numero"));
                }
                tr.appendChild(celda("td", String.valueOf(fila), "numero total"));
                cuerpo.appendChild(tr);
            }
            Element pie = new Element("tr");
            pie.getClassList().add("fila-total");
            pie.appendChild(celda("td", "Total", "talla"));
            for (String t : tipos) {
                long n = delMolde.stream().filter(f -> f.tipoPrenda().equals(t)).mapToLong(Listas.Unidades::unidades).sum();
                pie.appendChild(celda("td", n == 0 ? "" : String.valueOf(n), "numero"));
            }
            pie.appendChild(celda("td", String.valueOf(totalMolde), "numero total"));
            cuerpo.appendChild(pie);
            tabla.appendChild(cuerpo);
            Div marco = new Div();
            marco.addClassName("tabla-tallas-marco");
            marco.getElement().appendChild(tabla);
            resultado.add(titulo, marco);
        }
    }

    /** Lo mismo que se ve, en una tabla plana: molde, talla, una columna por tipo de prenda y el total. */
    private Exportacion.Tabla tabla() {
        if (desde.getValue() == null || hasta.getValue() == null) {
            throw new ReglaDeNegocioException("Elige el periodo antes de descargar");
        }
        Listas.Reporte r = listas.unidades(desde.getValue(), hasta.getValue(), linea.getValue(),
                cliente.getValue() == null ? null : cliente.getValue().idCliente());
        List<String> tipos = r.filas().stream().map(Listas.Unidades::tipoPrenda).distinct().toList();
        List<Exportacion.Columna> columnas = new ArrayList<>(List.of(Exportacion.Columna.texto("Molde"),
                Exportacion.Columna.texto("Talla")));
        tipos.forEach(t -> columnas.add(Exportacion.Columna.entero(t)));
        columnas.add(Exportacion.Columna.entero("Total"));
        List<List<Object>> filas = new ArrayList<>();
        for (MoldeLista m : MoldeLista.values()) {
            List<Listas.Unidades> delMolde = r.filas().stream().filter(f -> f.molde() == m).toList();
            for (String talla : r.tallasDe(m)) {
                List<Object> fila = new ArrayList<>(List.of(m.getValorBd(), talla));
                long total = 0;
                for (String t : tipos) {
                    long n = delMolde.stream().filter(f -> f.talla().equals(talla) && f.tipoPrenda().equals(t))
                            .mapToLong(Listas.Unidades::unidades).sum();
                    fila.add(n == 0 ? null : n);
                    total += n;
                }
                if (total > 0) {
                    fila.add(total);
                    filas.add(fila);
                }
            }
        }
        String filtros = "Del " + Formatos.fecha(desde.getValue()) + " al " + Formatos.fecha(hasta.getValue())
                + (linea.getValue() == null ? "" : " · Línea " + linea.getValue())
                + (cliente.getValue() == null ? "" : " · " + cliente.getValue().nombre())
                + " · " + r.total() + " prendas en " + r.pedidos() + " pedidos";
        return new Exportacion.Tabla("Unidades por talla", filtros, columnas, filas);
    }

    private static Element celda(String etiqueta, String texto, String clases) {
        Element e = new Element(etiqueta);
        e.setText(texto);
        if (clases != null) {
            for (String c : clases.split(" ")) {
                e.getClassList().add(c);
            }
        }
        return e;
    }
}
