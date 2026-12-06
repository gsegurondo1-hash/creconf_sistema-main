package com.creconf.backend.entity;

import com.creconf.backend.entity.converter.EstadoEtapaConverter;
import com.creconf.backend.entity.converter.EtapaProduccionConverter;
import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.ColumnTransformer;
import org.hibernate.annotations.DynamicUpdate;
import org.hibernate.annotations.Generated;
import org.hibernate.generator.EventType;

import java.math.BigDecimal;
import java.time.OffsetDateTime;

/**
 * Una etapa de produccion de un pedido (Corte, Impresion, ...).
 *
 * Solo lectura (trigger trg_calcular_horas_etapa al completar):
 * fecha_fin, horas_reales y fecha_ultima_etapa. Al completarse la
 * quinta etapa, trg_avance_produccion (V8) pasa el pedido a
 * 'Listo para Despacho'.
 */
@Entity
@Table(name = "seguimiento_produccion")
@DynamicUpdate
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@EqualsAndHashCode(onlyExplicitlyIncluded = true)
public class SeguimientoProduccion {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_seguimiento")
    @EqualsAndHashCode.Include
    private Integer idSeguimiento;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "id_pedido", nullable = false)
    private Pedido pedido;

    @Convert(converter = EtapaProduccionConverter.class)
    @ColumnTransformer(write = "?::etapa_produccion_enum")
    @Column(name = "etapa_produccion", nullable = false, columnDefinition = "etapa_produccion_enum")
    private EtapaProduccion etapa;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "id_empleado_responsable", nullable = false)
    private Empleado responsable;

    @Generated(event = EventType.INSERT)
    @Column(name = "fecha_inicio", nullable = false, insertable = false, updatable = false)
    private OffsetDateTime fechaInicio;

    @Generated(event = {EventType.INSERT, EventType.UPDATE})
    @Column(name = "fecha_fin", insertable = false, updatable = false)
    private OffsetDateTime fechaFin;

    @Generated(event = {EventType.INSERT, EventType.UPDATE})
    @Column(name = "horas_reales", precision = 8, scale = 2, insertable = false, updatable = false)
    private BigDecimal horasReales;

    @Convert(converter = EstadoEtapaConverter.class)
    @ColumnTransformer(write = "?::estado_etapa_enum")
    @Column(name = "estado_etapa", nullable = false, columnDefinition = "estado_etapa_enum")
    @Builder.Default
    private EstadoEtapa estadoEtapa = EstadoEtapa.EN_PROCESO;

    @Column(name = "observaciones", columnDefinition = "TEXT")
    private String observaciones;

    @Generated(event = {EventType.INSERT, EventType.UPDATE})
    @Column(name = "fecha_ultima_etapa", nullable = false, insertable = false, updatable = false)
    private OffsetDateTime fechaUltimaEtapa;
}
