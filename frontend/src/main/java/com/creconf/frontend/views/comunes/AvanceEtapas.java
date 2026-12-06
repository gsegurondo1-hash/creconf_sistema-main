package com.creconf.frontend.views.comunes;

import com.creconf.backend.dto.AvanceProduccionResponse;
import com.creconf.backend.dto.EtapaResponse;
import com.creconf.backend.entity.EstadoEtapa;
import com.creconf.backend.entity.EtapaProduccion;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.Span;

/**
 * Barra de 5 etapas (Corte → Impresion → Confeccion → Plancha → Terminado):
 * verde las completas, ambar la que esta en curso, gris las pendientes.
 * Dibujada con Div/CSS (sin componentes comerciales).
 */
public class AvanceEtapas extends Div {

    public AvanceEtapas(AvanceProduccionResponse avance) {
        addClassName("avance-etapas");
        for (EtapaProduccion etapa : EtapaProduccion.values()) {
            EstadoEtapa estado = avance.etapas().stream()
                    .filter(e -> e.etapa() == etapa)
                    .map(EtapaResponse::estadoEtapa)
                    .reduce((a, b) -> b)   // la ultima registrada
                    .orElse(null);
            Span nombre = new Span(etapa.getValorBd());
            Div paso = new Div(new Div(), nombre);
            paso.addClassName("paso");
            if (estado == EstadoEtapa.COMPLETADO) {
                paso.addClassName("completo");
            } else if (estado == EstadoEtapa.EN_PROCESO) {
                paso.addClassName("en-curso");
            }
            paso.getElement().setAttribute("title", etapa.getValorBd() + ": "
                    + (estado == null ? "pendiente" : estado.getValorBd()));
            add(paso);
        }
    }
}
