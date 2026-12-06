package com.creconf.backend.dto;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.LocalDate;

/** Promociones y alianzas (V20). */
public final class Comerciales {

    private Comerciales() {
    }

    public record PromocionRequest(
            @NotBlank @Size(max = 120) String nombre,
            @NotBlank @Pattern(regexp = "Monto|Porcentaje", message = "El valor es un monto o un porcentaje") String tipoValor,
            @NotNull @DecimalMin(value = "0.01", message = "El valor debe ser mayor a cero") BigDecimal valor,
            @NotBlank @Pattern(regexp = "Descuento|Recargo", message = "Es un descuento o un recargo") String sentido,
            @NotBlank @Pattern(regexp = "Por prenda|Por documento", message = "Se aplica por prenda o por documento") String aplica,
            @NotNull LocalDate vigenteDesde,
            @NotNull LocalDate vigenteHasta
    ) {
    }

    public record Promocion(Integer idPromocion, String nombre, String tipoValor, BigDecimal valor, String sentido,
                            String aplica, LocalDate vigenteDesde, LocalDate vigenteHasta, boolean habilitada,
                            boolean vigente) {
        /** "-10%" / "+Bs 15 por prenda"... para mostrar. */
        public String resumen() {
            String signo = "Descuento".equals(sentido) ? "−" : "+";
            String v = "Porcentaje".equals(tipoValor) ? valor.stripTrailingZeros().toPlainString() + "%"
                    : "Bs " + valor.stripTrailingZeros().toPlainString();
            return signo + v + ("Por prenda".equals(aplica) && "Monto".equals(tipoValor) ? " por prenda" : "");
        }
    }

    public record AlianzaRequest(
            @NotBlank @Size(max = 150) String nombre,
            @NotNull @DecimalMin(value = "0.01", message = "El porcentaje debe ser mayor a cero")
            @DecimalMax(value = "100", message = "El porcentaje no puede pasar de 100") BigDecimal porcentaje,
            @NotNull LocalDate vigenteDesde,
            LocalDate vigenteHasta,
            @Size(max = 500) String observacion
    ) {
    }

    public record Alianza(Integer idAlianza, String nombre, BigDecimal porcentaje, LocalDate vigenteDesde,
                          LocalDate vigenteHasta, String observacion, boolean habilitada, boolean vigente, long clientes) {
    }
}
