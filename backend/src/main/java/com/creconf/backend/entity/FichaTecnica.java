package com.creconf.backend.entity;

import jakarta.persistence.*;
import lombok.*;

import java.math.BigDecimal;
import java.math.RoundingMode;

/** Cuanto de cada insumo lleva UNA prenda de un producto (receta de produccion). */
@Entity
@Table(name = "ficha_tecnica")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@EqualsAndHashCode(onlyExplicitlyIncluded = true)
public class FichaTecnica {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_ficha_tecnica")
    @EqualsAndHashCode.Include
    private Integer idFichaTecnica;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "id_producto", nullable = false)
    private Producto producto;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "id_insumo", nullable = false)
    private Insumo insumo;

    /** Cantidad por prenda, en la unidad del insumo. */
    @Column(name = "cantidad_estimada", nullable = false, precision = 10, scale = 4)
    private BigDecimal cantidadEstimada;

    @Column(name = "merma_permitida_porcentaje", nullable = false, precision = 5, scale = 2)
    @Builder.Default
    private BigDecimal mermaPermitidaPorcentaje = BigDecimal.ZERO;

    @Column(name = "observaciones", columnDefinition = "TEXT")
    private String observaciones;

    /** Cantidad por prenda incluyendo la merma permitida. */
    @Transient
    public BigDecimal getCantidadConMerma() {
        return cantidadEstimada.multiply(BigDecimal.ONE.add(
                mermaPermitidaPorcentaje.divide(BigDecimal.valueOf(100), 6, RoundingMode.HALF_UP)));
    }
}
