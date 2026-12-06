package com.creconf.backend.entity;

import com.creconf.backend.entity.converter.EstadoReposicionConverter;
import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.ColumnTransformer;
import org.hibernate.annotations.DynamicUpdate;
import org.hibernate.annotations.Generated;
import org.hibernate.generator.EventType;

import java.math.BigDecimal;
import java.time.OffsetDateTime;

/** Prendas con falla detectada en produccion que hay que rehacer (control de calidad). */
@Entity
@Table(name = "reposicion")
@DynamicUpdate
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@EqualsAndHashCode(onlyExplicitlyIncluded = true)
public class Reposicion {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_reposicion")
    @EqualsAndHashCode.Include
    private Integer idReposicion;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "id_pedido", nullable = false)
    private Pedido pedido;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "id_producto", nullable = false)
    private Producto producto;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "id_empleado_reporta", nullable = false)
    private Empleado empleadoReporta;

    /** Area que origino la falla: Producción, Diseño, Proveedor... */
    @Column(name = "area_responsable", nullable = false, length = 50)
    private String areaResponsable;

    /** Etapa donde se produjo o detecto la falla (Corte, Impresión...). */
    @Column(name = "etapa_falla", nullable = false, length = 50)
    private String etapaFalla;

    @Column(name = "cantidad", nullable = false)
    private Integer cantidad;

    @Column(name = "detalle_fallo", nullable = false, columnDefinition = "TEXT")
    private String detalleFallo;

    @Column(name = "foto_evidencia_url", columnDefinition = "TEXT")
    private String fotoEvidenciaUrl;

    @Column(name = "costo_estimado", nullable = false, precision = 12, scale = 2)
    @Builder.Default
    private BigDecimal costoEstimado = BigDecimal.ZERO;

    @Column(name = "moneda", nullable = false, length = 3)
    @Builder.Default
    private String moneda = "BOB";

    @Convert(converter = EstadoReposicionConverter.class)
    @ColumnTransformer(write = "?::estado_reposicion_enum")
    @Column(name = "estado", nullable = false, columnDefinition = "estado_reposicion_enum")
    @Builder.Default
    private EstadoReposicion estado = EstadoReposicion.PENDIENTE;

    @Generated(event = EventType.INSERT)
    @Column(name = "fecha_reporte", nullable = false, insertable = false, updatable = false)
    private OffsetDateTime fechaReporte;
}
