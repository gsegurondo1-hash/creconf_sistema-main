package com.creconf.backend.entity.converter;

import com.creconf.backend.entity.EstadoPedido;
import jakarta.persistence.Converter;

@Converter(autoApply = false)
public class EstadoPedidoConverter extends EnumBdConverter<EstadoPedido> {
    public EstadoPedidoConverter() {
        super(EstadoPedido.class);
    }
}
