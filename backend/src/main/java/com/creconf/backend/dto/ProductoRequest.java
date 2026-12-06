package com.creconf.backend.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

/**
 * Alta/edicion de un producto. V19: marca (CRECONF | STRIVO), codigo del portafolio (opcional),
 * venta ("A pedido" | "Por unidad": solo STRIVO se vende por unidad) y coleccion STRIVO.
 * La linea es opcional (combos generales y prendas STRIVO por unidad no la llevan).
 */
public record ProductoRequest(
        @NotNull Integer idTipoProducto,
        @NotBlank @Size(max = 150) String nombre,
        @Pattern(regexp = "Estándar|Premium|Élite",
                message = "La linea debe ser Estándar, Premium o Élite") String linea,
        String descripcion,
        @NotNull @DecimalMin(value = "0.0", inclusive = true) BigDecimal precioBase,
        @Size(min = 3, max = 3) String moneda,
        @NotBlank @Pattern(regexp = "CRECONF|STRIVO", message = "La marca es CRECONF o STRIVO") String marca,
        @Size(max = 20) @Pattern(regexp = "[A-Za-z0-9-]*", message = "El código lleva solo letras, números y guiones")
        String codigo,
        @NotBlank @Pattern(regexp = "A pedido|Por unidad", message = "Se vende «A pedido» o «Por unidad»") String venta,
        @Size(max = 80) String coleccion
) {
}
