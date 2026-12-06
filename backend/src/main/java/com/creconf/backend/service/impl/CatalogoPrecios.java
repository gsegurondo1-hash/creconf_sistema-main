package com.creconf.backend.service.impl;

import com.creconf.backend.dto.DetallePedidoRequest;
import com.creconf.backend.entity.VarianteProducto;
import com.creconf.backend.exception.RecursoNoEncontradoException;
import com.creconf.backend.exception.ReglaDeNegocioException;
import com.creconf.backend.repository.VarianteProductoRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Reglas de precio y disponibilidad de productos, compartidas por pedidos
 * y cotizaciones: asi una proforma y el pedido que sale de ella calculan
 * exactamente igual.
 */
@Component
@RequiredArgsConstructor
class CatalogoPrecios {

    private final VarianteProductoRepository varianteProductoRepository;

    /** Carga las variantes en una sola consulta; rechaza repetidas, inexistentes o no disponibles. */
    Map<Integer, VarianteProducto> cargarVariantes(List<DetallePedidoRequest> lineas) {
        Set<Integer> vistos = new LinkedHashSet<>();
        for (DetallePedidoRequest d : lineas) {
            if (!vistos.add(d.idVariante())) {
                throw new ReglaDeNegocioException("La variante " + d.idVariante()
                        + " aparece en mas de una linea; junta las cantidades en una sola");
            }
        }
        Map<Integer, VarianteProducto> variantes = varianteProductoRepository.findAllById(vistos).stream()
                .collect(Collectors.toMap(VarianteProducto::getIdVariante, Function.identity()));
        for (Integer id : vistos) {
            VarianteProducto v = variantes.get(id);
            if (v == null) {
                throw new RecursoNoEncontradoException("Variante de producto no encontrada: " + id);
            }
            if (!Boolean.TRUE.equals(v.getHabilitado()) || !Boolean.TRUE.equals(v.getProducto().getHabilitado())) {
                throw new ReglaDeNegocioException("La variante " + describir(v) + " no esta disponible para la venta");
            }
        }
        return variantes;
    }

    /** V28: precio de catalogo de la variante (base del producto + ajuste de la talla). */
    BigDecimal precioDeCatalogo(VarianteProducto variante) {
        return variante.getProducto().getPrecioBase().add(variante.getSobreprecio()).setScale(2, RoundingMode.HALF_UP);
    }

    /** Precio negociado si viene; si no, precio de catalogo (base + sobreprecio de la variante). */
    BigDecimal precioDeLinea(DetallePedidoRequest linea, VarianteProducto variante) {
        BigDecimal precio = linea.precioUnitario() != null
                ? linea.precioUnitario()
                : variante.getProducto().getPrecioBase().add(variante.getSobreprecio());
        return precio.setScale(2, RoundingMode.HALF_UP);
    }

    static String describir(VarianteProducto v) {
        return v.getProducto().getNombre() + " " + v.getTalla() + " / " + v.getColorBase();
    }
}
