package com.creconf.backend.entity;

import jakarta.persistence.*;
import lombok.*;

import java.math.BigDecimal;

/** Linea de una proforma (V20): precio base, ajuste por talla y precio final (catalogo o negociado). */
@Entity
@Table(name = "cotizacion_detalle")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@EqualsAndHashCode(onlyExplicitlyIncluded = true)
public class CotizacionDetalle {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_detalle")
    @EqualsAndHashCode.Include
    private Integer idDetalle;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "id_cotizacion", nullable = false)
    private Cotizacion cotizacion;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "id_variante", nullable = false)
    private VarianteProducto variante;

    @Column(name = "cantidad", nullable = false)
    private Integer cantidad;

    @Column(name = "precio_base", nullable = false, precision = 12, scale = 2)
    private BigDecimal precioBase;

    @Column(name = "ajuste_talla", nullable = false, precision = 12, scale = 2)
    private BigDecimal ajusteTalla;

    @Column(name = "precio_unitario", nullable = false, precision = 12, scale = 2)
    private BigDecimal precioUnitario;

    /** true si el asesor puso un precio distinto al de catalogo. */
    @Column(name = "negociado", nullable = false)
    private Boolean negociado;

    @Column(name = "subtotal", insertable = false, updatable = false, precision = 12, scale = 2)
    @org.hibernate.annotations.Generated
    private BigDecimal subtotal;
}
