package com.creconf.backend.entity;

import com.creconf.backend.entity.converter.TipoAlmacenConverter;
import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.ColumnTransformer;
import org.hibernate.annotations.Generated;
import org.hibernate.generator.EventType;

import java.math.BigDecimal;
import java.time.OffsetDateTime;

/** Prendas terminadas en almacen: sobrantes de un pedido, muestras de exhibicion o remate. */
@Entity
@Table(name = "stock_producto")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@EqualsAndHashCode(onlyExplicitlyIncluded = true)
public class StockProducto {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_stock_producto")
    @EqualsAndHashCode.Include
    private Integer idStockProducto;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "id_producto", nullable = false)
    private Producto producto;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "id_pedido_origen")
    private Pedido pedidoOrigen;

    @Convert(converter = TipoAlmacenConverter.class)
    @ColumnTransformer(write = "?::tipo_almacen_enum")
    @Column(name = "tipo_almacen", nullable = false, columnDefinition = "tipo_almacen_enum")
    private TipoAlmacen tipoAlmacen;

    @Column(name = "cantidad", nullable = false)
    private Integer cantidad;

    /** Lleva nombre/dorsal de un cliente (dificil de revender). */
    @Column(name = "esta_personalizado", nullable = false)
    @Builder.Default
    private Boolean estaPersonalizado = false;

    @Column(name = "precio_remate", nullable = false, precision = 12, scale = 2)
    @Builder.Default
    private BigDecimal precioRemate = BigDecimal.ZERO;

    @Column(name = "moneda", nullable = false, length = 3)
    @Builder.Default
    private String moneda = "BOB";

    @Column(name = "ubicacion_almacen", length = 100)
    private String ubicacionAlmacen;

    @Column(name = "motivo_ingreso", columnDefinition = "TEXT")
    private String motivoIngreso;

    @Generated(event = EventType.INSERT)
    @Column(name = "fecha_ingreso", nullable = false, insertable = false, updatable = false)
    private OffsetDateTime fechaIngreso;
}
