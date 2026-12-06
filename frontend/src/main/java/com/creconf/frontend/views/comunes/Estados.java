package com.creconf.frontend.views.comunes;

import com.creconf.backend.entity.*;
import com.creconf.frontend.views.comunes.Ui.Tono;
import com.vaadin.flow.component.html.Span;

import java.math.BigDecimal;

/**
 * Etiqueta de color para cada estado del negocio. Siempre muestra el texto de
 * BD (getValorBd: "En Producción"), nunca el nombre Java (EN_PRODUCCION).
 */
public final class Estados {

    private Estados() {
    }

    public static Span pedido(EstadoPedido e) {
        return Ui.etiqueta(e.getValorBd(), tono(e));
    }

    /** Color de cada estado del pedido (etiquetas y grafico de pedidos por estado). */
    public static Tono tono(EstadoPedido e) {
        return switch (e) {
            case REGISTRADO -> Tono.NEUTRO;
            case COORDINANDO_DISENO, DISENO_APROBADO, COORDINANDO_LISTA -> Tono.INFO;
            case EN_PRODUCCION -> Tono.ALERTA;
            case LISTO_PARA_DESPACHO, ENTREGADO -> Tono.EXITO;
            case CANCELADO -> Tono.APAGADO;
        };
    }

    public static Span pago(EstadoPago e) {
        return Ui.etiqueta(e.getValorBd(), e == EstadoPago.PAGADO_TOTAL ? Tono.EXITO : Tono.ALERTA);
    }

    public static Span confirmacion(EstadoConfirmacionPago e) {
        return Ui.etiqueta(e.getValorBd(), switch (e) {
            case PENDIENTE -> Tono.ALERTA;
            case VERIFICADO -> Tono.EXITO;
            case RECHAZADO -> Tono.ERROR;
        });
    }

    public static Span diseno(EstadoDiseno e) {
        return Ui.etiqueta(e.getValorBd(), switch (e) {
            case PENDIENTE -> Tono.NEUTRO;
            case EN_PROCESO -> Tono.INFO;
            case APROBADO -> Tono.EXITO;
            case RECHAZADO -> Tono.ERROR;
        });
    }

    public static Span etapa(EstadoEtapa e) {
        return Ui.etiqueta(e.getValorBd(), e == EstadoEtapa.COMPLETADO ? Tono.EXITO : Tono.ALERTA);
    }

    public static Span reposicion(EstadoReposicion e) {
        return Ui.etiqueta(e.getValorBd(), switch (e) {
            case PENDIENTE -> Tono.ALERTA;
            case EN_PROCESO, REHECHO -> Tono.INFO;
            case APROBADO -> Tono.EXITO;
            case RECHAZADO -> Tono.ERROR;
        });
    }

    public static Span despacho(EstadoDespacho e) {
        return Ui.etiqueta(e.getValorBd(), switch (e) {
            case PROGRAMADO -> Tono.NEUTRO;
            case EN_TRANSITO -> Tono.INFO;
            case ENTREGADO -> Tono.EXITO;
            case OBSERVADO -> Tono.ERROR;
        });
    }

    public static Span factura(EstadoFactura e) {
        return Ui.etiqueta(e.getValorBd(), e == EstadoFactura.EMITIDA ? Tono.EXITO : Tono.APAGADO);
    }

    public static Span habilitado(boolean habilitado) {
        return Ui.etiqueta(habilitado ? "Habilitado" : "Deshabilitado", habilitado ? Tono.EXITO : Tono.APAGADO);
    }

    public static Span plazo(boolean atrasado) {
        return Ui.etiqueta(atrasado ? "Atrasado" : "A tiempo", atrasado ? Tono.ERROR : Tono.EXITO);
    }

    /** Semaforo de stock del prototipo: verde normal, ambar bajo el minimo, rojo agotado. */
    public static Span stock(BigDecimal existencias, BigDecimal minimo) {
        if (existencias == null || existencias.signum() <= 0) {
            return Ui.semaforo("Agotado", Tono.ERROR);
        }
        if (minimo != null && existencias.compareTo(minimo) <= 0) {
            return Ui.semaforo("Bajo", Tono.ALERTA);
        }
        return Ui.semaforo("Normal", Tono.EXITO);
    }
}
