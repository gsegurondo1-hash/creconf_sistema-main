package com.creconf.backend.entity;

import com.creconf.backend.entity.converter.EstadoConfirmacionPagoConverter;
import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.ColumnTransformer;
import org.hibernate.annotations.DynamicUpdate;
import org.hibernate.annotations.Generated;
import org.hibernate.generator.EventType;

import java.math.BigDecimal;
import java.time.OffsetDateTime;

/**
 * Pago de un pedido. Al quedar VERIFICADO, el trigger trg_aplicar_pago
 * (V6) suma el monto a pedido.monto_anticipo y recalcula estado_pago.
 * Si un pago verificado pasa a RECHAZADO, el mismo trigger lo revierte.
 */
@Entity
@Table(name = "pago")
@DynamicUpdate
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@EqualsAndHashCode(onlyExplicitlyIncluded = true)
public class Pago {

    public static final String METODO_EFECTIVO = "Efectivo";
    public static final String METODO_QR = "QR";

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_pago")
    @EqualsAndHashCode.Include
    private Integer idPago;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "id_pedido", nullable = false)
    private Pedido pedido;

    @Column(name = "monto_pagado", nullable = false, precision = 12, scale = 2)
    private BigDecimal montoPagado;

    @Column(name = "moneda", nullable = false, length = 3)
    @Builder.Default
    private String moneda = "BOB";

    /** V18: uno de los 6 tipos de la empresa (lo elige el asesor; PagoService valida que calce con el monto). */
    @Convert(converter = com.creconf.backend.entity.converter.TipoPagoConverter.class)
    @ColumnTransformer(write = "?::tipo_pago_enum")
    @Column(name = "tipo_pago", nullable = false, columnDefinition = "tipo_pago_enum")
    private TipoPago tipoPago;

    /** V18: % del total del pedido que representa este pago (al momento de pagarlo). */
    @Column(name = "porcentaje_del_total", precision = 6, scale = 2)
    private BigDecimal porcentajeDelTotal;

    /** V18: "Detalle del pago" (texto libre). */
    @Column(name = "detalle", columnDefinition = "TEXT")
    private String detalle;

    /** Efectivo o QR (CHECK en BD). */
    @Column(name = "metodo_pago", nullable = false, length = 50)
    private String metodoPago;

    /** Link de pagos anteriores a V18 (ahora el comprobante es una imagen: archivoComprobante). */
    @Column(name = "comprobante_url", columnDefinition = "TEXT")
    private String comprobanteUrl;

    /** V18: imagen del comprobante (subida, arrastrada o pegada). */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "id_archivo_comprobante")
    private Archivo archivoComprobante;

    @Column(name = "nro_comprobante_qr", length = 100)
    private String nroComprobanteQr;

    @Convert(converter = EstadoConfirmacionPagoConverter.class)
    @ColumnTransformer(write = "?::estado_confirmacion_pago")
    @Column(name = "estado_confirmacion", nullable = false, columnDefinition = "estado_confirmacion_pago")
    @Builder.Default
    private EstadoConfirmacionPago estadoConfirmacion = EstadoConfirmacionPago.PENDIENTE;

    @Generated(event = EventType.INSERT)
    @Column(name = "fecha_pago", nullable = false, insertable = false, updatable = false)
    private OffsetDateTime fechaPago;

    /** V28: quien registro el pago (de la sesion, nunca de un campo escrito). */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "id_usuario_registro")
    private Usuario usuarioRegistro;

    /** V28: quien lo verifico o rechazo (en efectivo, el mismo que lo recibio). */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "id_usuario_verificacion")
    private Usuario usuarioVerificacion;

    @Column(name = "fecha_verificacion")
    private OffsetDateTime fechaVerificacion;

    @Column(name = "motivo_rechazo", columnDefinition = "TEXT")
    private String motivoRechazo;
}
