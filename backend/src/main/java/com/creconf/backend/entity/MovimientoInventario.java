package com.creconf.backend.entity;

import com.creconf.backend.entity.converter.TipoMovimientoConverter;
import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.ColumnTransformer;
import org.hibernate.annotations.Generated;
import org.hibernate.annotations.Immutable;
import org.hibernate.generator.EventType;

import java.math.BigDecimal;
import java.time.OffsetDateTime;

/**
 * Entrada o salida de un insumo. Es un registro contable: nunca se edita
 * ni se borra (@Immutable); un error se corrige con el movimiento inverso.
 * Al insertarlo, la BD actualiza insumo.existencias_actuales (trigger
 * trg_actualizar_stock) y rechaza salidas sin stock.
 */
@Entity
@Table(name = "movimiento_inventario")
@Immutable
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@EqualsAndHashCode(onlyExplicitlyIncluded = true)
public class MovimientoInventario {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_movimiento")
    @EqualsAndHashCode.Include
    private Integer idMovimiento;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "id_insumo", nullable = false)
    private Insumo insumo;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "id_usuario_solicitante", nullable = false)
    private Usuario usuarioSolicitante;

    @Convert(converter = TipoMovimientoConverter.class)
    @ColumnTransformer(write = "?::tipo_movimiento_enum")
    @Column(name = "tipo_movimiento", nullable = false, columnDefinition = "tipo_movimiento_enum")
    private TipoMovimiento tipo;

    @Column(name = "cantidad", nullable = false, precision = 12, scale = 2)
    private BigDecimal cantidad;

    @Column(name = "observaciones", columnDefinition = "TEXT")
    private String observaciones;

    @Generated(event = EventType.INSERT)
    @Column(name = "fecha_hora", nullable = false, insertable = false, updatable = false)
    private OffsetDateTime fechaHora;

    /** Compra que origino la entrada (si aplica). */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "id_compra")
    private Compra compra;

    /** Pedido que consumio el insumo en produccion (si aplica). */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "id_pedido")
    private Pedido pedido;
}
