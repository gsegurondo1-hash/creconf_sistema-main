package com.creconf.backend.entity;

import com.creconf.backend.entity.converter.EstadoDespachoConverter;
import com.creconf.backend.entity.converter.TipoEntregaConverter;
import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.ColumnTransformer;
import org.hibernate.annotations.DynamicUpdate;
import org.hibernate.annotations.Generated;
import org.hibernate.generator.EventType;

import java.time.OffsetDateTime;

/**
 * Agenda de entrega de un pedido (una por pedido; reprogramar cambia la fecha).
 * Solo lectura (triggers, V10): semana_agenda y dia_semana (en español).
 * Al quedar ENTREGADO, la BD pasa el pedido a 'Entregado'
 * y exige que no tenga saldo pendiente.
 */
@Entity
@Table(name = "despacho_agenda")
@DynamicUpdate
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@EqualsAndHashCode(onlyExplicitlyIncluded = true)
public class DespachoAgenda {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_agenda")
    @EqualsAndHashCode.Include
    private Integer idAgenda;

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "id_pedido", nullable = false, unique = true)
    private Pedido pedido;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "id_usuario_registra", nullable = false)
    private Usuario usuarioRegistra;

    @Convert(converter = TipoEntregaConverter.class)
    @ColumnTransformer(write = "?::tipo_entrega_enum")
    @Column(name = "tipo_entrega", nullable = false, columnDefinition = "tipo_entrega_enum")
    private TipoEntrega tipoEntrega;

    @Column(name = "empresa_transporte", length = 100)
    private String empresaTransporte;

    @Column(name = "ciudad_destino", nullable = false, length = 100)
    private String ciudadDestino;

    @Column(name = "direccion_destino", nullable = false, columnDefinition = "TEXT")
    private String direccionDestino;

    @Column(name = "fecha_programada", nullable = false)
    private OffsetDateTime fechaProgramada;

    /** La pone la aplicacion con el Clock al confirmar la entrega (V26); si falta, el trigger usa la hora de la BD. */
    @Column(name = "fecha_entregado", insertable = false)
    private OffsetDateTime fechaEntregado;

    @Generated(event = {EventType.INSERT, EventType.UPDATE})
    @Column(name = "semana_agenda", length = 20, insertable = false, updatable = false)
    private String semanaAgenda;

    @Generated(event = {EventType.INSERT, EventType.UPDATE})
    @Column(name = "dia_semana", length = 15, insertable = false, updatable = false)
    private String diaSemana;

    @Convert(converter = EstadoDespachoConverter.class)
    @ColumnTransformer(write = "?::estado_despacho_enum")
    @Column(name = "estado_despacho", nullable = false, columnDefinition = "estado_despacho_enum")
    @Builder.Default
    private EstadoDespacho estadoDespacho = EstadoDespacho.PROGRAMADO;

    @Column(name = "observaciones_finales", columnDefinition = "TEXT")
    private String observacionesFinales;

    // ---- Fase 3.8 (V26): delivery propio, envios nacionales y constancia

    @Column(name = "repartidor", length = 100)
    private String repartidor;

    /** Hora en que el pedido se entrega al repartidor o a la empresa de transporte. */
    @Column(name = "fecha_salida")
    private OffsetDateTime fechaSalida;

    @Column(name = "nro_guia", length = 60)
    private String nroGuia;

    @Column(name = "recibido_por", length = 150)
    private String recibidoPor;

    @Column(name = "documento_recibe", length = 30)
    private String documentoRecibe;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "id_usuario_entrega")
    private Usuario usuarioEntrega;

    @Column(name = "nro_constancia", length = 20)
    private String nroConstancia;
}
