package com.creconf.backend.entity;

import com.creconf.backend.entity.converter.EstadoPagoConverter;
import com.creconf.backend.entity.converter.EstadoPedidoConverter;
import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.ColumnTransformer;
import org.hibernate.annotations.DynamicUpdate;
import org.hibernate.annotations.Generated;
import org.hibernate.generator.EventType;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * Pedido de uniformes (hoja de pedido).
 *
 * Columnas que la aplicacion NUNCA escribe (las maneja la BD) y por eso
 * estan mapeadas como solo lectura + @Generated (Hibernate las vuelve a
 * leer despues de cada INSERT/UPDATE):
 *  - saldo_pendiente     -> columna GENERATED ALWAYS (total - anticipo)
 *  - monto_anticipo      -> la acumula el trigger trg_aplicar_pago al verificar pagos
 *  - estado_pago         -> lo recalcula el mismo trigger
 *  - fecha_ultimo_estado -> la actualiza el trigger trg_fecha_estado_pedido
 *  - fecha_ingreso       -> DEFAULT CURRENT_TIMESTAMP
 *
 * Esto evita un bug clasico: si monto_anticipo fuera escribible, al
 * guardar el Pedido por cualquier otro motivo (p. ej. cambiar su estado)
 * Hibernate sobrescribiria con un valor viejo lo que el trigger ya
 * habia sumado.
 *
 * @DynamicUpdate: el UPDATE solo incluye las columnas que cambiaron.
 * Sin esto, cambiar el estado de un pedido atrasado disparaba la
 * validacion de fecha_entrega_estimada (ver V7) y fallaba.
 */
@Entity
@Table(name = "pedido")
@DynamicUpdate
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@EqualsAndHashCode(onlyExplicitlyIncluded = true)
public class Pedido {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_pedido")
    @EqualsAndHashCode.Include
    private Integer idPedido;

    @Column(name = "nro_hoja", nullable = false, unique = true, length = 30)
    private String nroHoja;

    /** V22: Nº de hoja de trabajo (HT-2026-0001), se asigna al confirmar la primera lista. */
    @Column(name = "nro_hoja_trabajo", unique = true, length = 30)
    private String nroHojaTrabajo;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "id_cliente", nullable = false)
    private Cliente cliente;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "id_asesor", nullable = false)
    private Empleado asesor;

    /** Estándar, Premium o Élite (CHECK en BD). */
    @Column(name = "linea", nullable = false, length = 50)
    private String linea;

    @Generated(event = EventType.INSERT)
    @Column(name = "fecha_ingreso", nullable = false, insertable = false, updatable = false)
    private OffsetDateTime fechaIngreso;

    @Column(name = "fecha_entrega_estimada", nullable = false)
    private LocalDate fechaEntregaEstimada;

    @Column(name = "total_pedido", nullable = false, precision = 12, scale = 2)
    @Builder.Default
    private BigDecimal totalPedido = BigDecimal.ZERO;

    @Generated(event = {EventType.INSERT, EventType.UPDATE})
    @Column(name = "monto_anticipo", nullable = false, precision = 12, scale = 2,
            insertable = false, updatable = false)
    private BigDecimal montoAnticipo;

    @Generated(event = {EventType.INSERT, EventType.UPDATE})
    @Column(name = "saldo_pendiente", precision = 12, scale = 2,
            insertable = false, updatable = false)
    private BigDecimal saldoPendiente;

    @Column(name = "moneda", nullable = false, length = 3)
    @Builder.Default
    private String moneda = "BOB";

    @Generated(event = {EventType.INSERT, EventType.UPDATE})
    @Convert(converter = EstadoPagoConverter.class)
    @Column(name = "estado_pago", nullable = false, columnDefinition = "estado_pago_enum",
            insertable = false, updatable = false)
    private EstadoPago estadoPago;

    @Convert(converter = EstadoPedidoConverter.class)
    @ColumnTransformer(write = "?::estado_pedido_enum")
    @Column(name = "estado_pedido", nullable = false, columnDefinition = "estado_pedido_enum")
    @Builder.Default
    private EstadoPedido estadoPedido = EstadoPedido.REGISTRADO;

    @Column(name = "prendas_a_entregar", nullable = false)
    private Integer prendasAEntregar;

    @Column(name = "observaciones", columnDefinition = "TEXT")
    private String observaciones;

    /**
     * V28: false = PROSPECTO (primer contacto con anticipo de diseño, aun no es un pedido confirmado:
     * numero PRO-…, puede no tener prendas ni total y no cuenta en ventas ni atrasos). Pasa a true al
     * confirmarse (toma su numero PED-…). Un pedido confirmado no vuelve a prospecto (trigger).
     */
    @Column(name = "confirmado", nullable = false)
    @Builder.Default
    private Boolean confirmado = Boolean.TRUE;

    /** V28: cuando se confirmo (la pone la BD al confirmar). Las ventas se cuentan por esta fecha. */
    @Generated(event = {EventType.INSERT, EventType.UPDATE})
    @Column(name = "fecha_confirmacion", insertable = false, updatable = false)
    private OffsetDateTime fechaConfirmacion;

    /** V28: codigo del prospecto (PRO-AAAA-NNNN); se conserva despues de confirmar. */
    @Column(name = "nro_prospecto", unique = true, length = 30)
    private String nroProspecto;

    /** V28: por que se cobra menos que el catalogo (obligatorio si alguna linea esta por debajo). */
    @Column(name = "motivo_precio", columnDefinition = "TEXT")
    private String motivoPrecio;

    @Generated(event = {EventType.INSERT, EventType.UPDATE})
    @Column(name = "fecha_ultimo_estado", nullable = false, insertable = false, updatable = false)
    private OffsetDateTime fechaUltimoEstado;

    @OneToMany(mappedBy = "pedido", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("idDetallePedido ASC")
    @Builder.Default
    private List<DetallePedido> detalles = new ArrayList<>();

    /** Mantiene ambos lados de la relacion sincronizados. */
    public void agregarDetalle(DetallePedido detalle) {
        detalles.add(detalle);
        detalle.setPedido(this);
    }

    /** V28: true mientras es prospecto (aun no confirmado). */
    @Transient
    public boolean esProspecto() {
        return !Boolean.TRUE.equals(confirmado);
    }

    /** Regla de negocio: para producir se exige al menos 50% pagado y verificado. */
    @Transient
    public boolean tieneAnticipoParaProduccion() {
        return estadoPago != null && estadoPago != EstadoPago.PENDIENTE;
    }

    /** Porcentaje ya pagado (verificado) sobre el total, 0-100. */
    @Transient
    public BigDecimal getPorcentajePagado() {
        if (totalPedido == null || totalPedido.signum() == 0 || montoAnticipo == null) {
            return BigDecimal.ZERO;
        }
        return montoAnticipo.multiply(BigDecimal.valueOf(100))
                .divide(totalPedido, 2, java.math.RoundingMode.HALF_UP);
    }
}
