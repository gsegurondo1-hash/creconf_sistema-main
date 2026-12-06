package com.creconf.backend.entity;

import jakarta.persistence.*;
import lombok.*;

import java.math.BigDecimal;

/** Linea de una venta STRIVO: prenda (talla y color), cantidad y precio del momento. */
@Entity
@Table(name = "venta_strivo_detalle")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@EqualsAndHashCode(onlyExplicitlyIncluded = true)
public class VentaStrivoDetalle {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_detalle")
    @EqualsAndHashCode.Include
    private Integer idDetalle;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "id_venta", nullable = false)
    private VentaStrivo venta;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "id_variante", nullable = false)
    private VarianteProducto variante;

    @Column(name = "cantidad", nullable = false)
    private Integer cantidad;

    @Column(name = "precio_unitario", nullable = false, precision = 12, scale = 2)
    private BigDecimal precioUnitario;

    /** Columna calculada por la BD (cantidad * precio). */
    @Column(name = "subtotal", insertable = false, updatable = false, precision = 12, scale = 2)
    @org.hibernate.annotations.Generated
    private BigDecimal subtotal;
}
