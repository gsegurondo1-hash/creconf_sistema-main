package com.creconf.backend.entity;

import com.creconf.backend.entity.converter.EstadoFacturaConverter;
import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.ColumnTransformer;
import org.hibernate.annotations.DynamicUpdate;
import org.hibernate.annotations.Generated;
import org.hibernate.generator.EventType;

import java.math.BigDecimal;
import java.time.OffsetDateTime;

/**
 * Factura de un pedido. Solo una EMITIDA por pedido (indice parcial, V10);
 * las anuladas quedan como historial con su motivo.
 *
 * El CUF que se genera es SIMULADO: la facturacion electronica real exige
 * integrarse con el Servicio de Impuestos Nacionales (SIN), fuera del
 * alcance de este proyecto.
 */
@Entity
@Table(name = "factura")
@DynamicUpdate
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@EqualsAndHashCode(onlyExplicitlyIncluded = true)
public class Factura {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_factura")
    @EqualsAndHashCode.Include
    private Integer idFactura;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "id_pedido", nullable = false)
    private Pedido pedido;

    @Column(name = "nro_factura", nullable = false, unique = true, length = 50)
    private String nroFactura;

    @Column(name = "cuf", nullable = false, unique = true, length = 100)
    private String cuf;

    @Column(name = "nit_razon_social", nullable = false, length = 150)
    private String nitRazonSocial;

    @Column(name = "monto_total", nullable = false, precision = 12, scale = 2)
    private BigDecimal montoTotal;

    @Column(name = "moneda", nullable = false, length = 3)
    @Builder.Default
    private String moneda = "BOB";

    @Generated(event = EventType.INSERT)
    @Column(name = "fecha_emision", nullable = false, insertable = false, updatable = false)
    private OffsetDateTime fechaEmision;

    @Convert(converter = EstadoFacturaConverter.class)
    @ColumnTransformer(write = "?::estado_factura_enum")
    @Column(name = "estado", nullable = false, columnDefinition = "estado_factura_enum")
    @Builder.Default
    private EstadoFactura estado = EstadoFactura.EMITIDA;

    @Column(name = "motivo_anulacion", columnDefinition = "TEXT")
    private String motivoAnulacion;

    @Column(name = "fecha_anulacion")
    private OffsetDateTime fechaAnulacion;

    /** V18: "Descripción de lo facturado" (se imprime en la factura). */
    @Column(name = "descripcion", columnDefinition = "TEXT")
    private String descripcion;
}
