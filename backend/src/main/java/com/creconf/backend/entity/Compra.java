package com.creconf.backend.entity;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.Generated;
import org.hibernate.generator.EventType;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * Compra de insumos a un proveedor. total_compra lo calcula la BD desde
 * sus detalles (trigger trg_recalcular_total_compra, V9): solo lectura.
 */
@Entity
@Table(name = "compra")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@EqualsAndHashCode(onlyExplicitlyIncluded = true)
public class Compra {

    public static final String MONEDA_LOCAL = "BOB";

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_compra")
    @EqualsAndHashCode.Include
    private Integer idCompra;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "id_proveedor", nullable = false)
    private Proveedor proveedor;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "registrado_por", nullable = false)
    private Usuario registradoPor;

    @Generated(event = EventType.INSERT)
    @Column(name = "fecha_compra", nullable = false, insertable = false, updatable = false)
    private OffsetDateTime fechaCompra;

    @Generated(event = {EventType.INSERT, EventType.UPDATE})
    @Column(name = "total_compra", nullable = false, precision = 12, scale = 2, insertable = false, updatable = false)
    private BigDecimal totalCompra;

    @Column(name = "moneda", nullable = false, length = 3)
    @Builder.Default
    private String moneda = MONEDA_LOCAL;

    /** Bolivianos por unidad de la moneda de la compra (1 si es BOB). */
    @Column(name = "tipo_cambio", nullable = false, precision = 8, scale = 4)
    @Builder.Default
    private BigDecimal tipoCambio = BigDecimal.ONE;

    @Column(name = "referencia_factura", length = 50)
    private String referenciaFactura;

    @OneToMany(mappedBy = "compra", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("idDetalleCompra ASC")
    @Builder.Default
    private List<DetalleCompra> detalles = new ArrayList<>();

    public void agregarDetalle(DetalleCompra d) {
        detalles.add(d);
        d.setCompra(this);
    }
}
