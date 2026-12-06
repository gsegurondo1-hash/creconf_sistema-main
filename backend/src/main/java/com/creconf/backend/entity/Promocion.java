package com.creconf.backend.entity;

import jakarta.persistence.*;
import lombok.*;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.OffsetDateTime;

/** Promocion con vigencia (V20): descuento o recargo, en monto o porcentaje, por prenda o por documento. */
@Entity
@Table(name = "promocion")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@EqualsAndHashCode(onlyExplicitlyIncluded = true)
public class Promocion {

    public static final String MONTO = "Monto";
    public static final String PORCENTAJE = "Porcentaje";
    public static final String DESCUENTO = "Descuento";
    public static final String RECARGO = "Recargo";
    public static final String POR_PRENDA = "Por prenda";
    public static final String POR_DOCUMENTO = "Por documento";

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_promocion")
    @EqualsAndHashCode.Include
    private Integer idPromocion;

    @Column(name = "nombre", nullable = false, length = 120)
    private String nombre;

    @Column(name = "tipo_valor", nullable = false, length = 12)
    private String tipoValor;

    @Column(name = "valor", nullable = false, precision = 10, scale = 2)
    private BigDecimal valor;

    @Column(name = "sentido", nullable = false, length = 10)
    private String sentido;

    @Column(name = "aplica", nullable = false, length = 15)
    private String aplica;

    @Column(name = "vigente_desde", nullable = false)
    private LocalDate vigenteDesde;

    @Column(name = "vigente_hasta", nullable = false)
    private LocalDate vigenteHasta;

    @Column(name = "habilitada", nullable = false)
    @Builder.Default
    private Boolean habilitada = true;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "creada_por")
    private Usuario creadaPor;

    @Column(name = "fecha_creacion", nullable = false, insertable = false, updatable = false)
    @org.hibernate.annotations.Generated
    private OffsetDateTime fechaCreacion;

    public boolean vigenteEl(LocalDate dia) {
        return Boolean.TRUE.equals(habilitada) && !dia.isBefore(vigenteDesde) && !dia.isAfter(vigenteHasta);
    }

    /**
     * Monto con signo (+ recargo, - descuento) sobre un subtotal y una cantidad de prendas.
     * Porcentaje: sobre el subtotal (por prenda o por documento da lo mismo). Monto: fijo por documento
     * o multiplicado por las prendas.
     */
    public BigDecimal montoSobre(BigDecimal subtotal, int prendas) {
        BigDecimal m = PORCENTAJE.equals(tipoValor)
                ? subtotal.multiply(valor).divide(BigDecimal.valueOf(100), 2, RoundingMode.HALF_UP)
                : POR_PRENDA.equals(aplica) ? valor.multiply(BigDecimal.valueOf(prendas)) : valor;
        return DESCUENTO.equals(sentido) ? m.negate() : m;
    }
}
