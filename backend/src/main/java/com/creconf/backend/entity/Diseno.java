package com.creconf.backend.entity;

import com.creconf.backend.entity.converter.EstadoDisenoConverter;
import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.ColumnTransformer;
import org.hibernate.annotations.DynamicUpdate;
import org.hibernate.annotations.Generated;
import org.hibernate.generator.EventType;

import java.math.BigDecimal;
import java.time.OffsetDateTime;

/**
 * Diseño (arte) de un pedido. Uno por pedido.
 *
 * Solo lectura (los calcula el trigger trg_actualizar_estado_diseno, V8):
 * fecha_trabajo, fecha_aprobacion, tiempo_respuesta_horas y revisiones.
 * Al aprobarse, el mismo trigger pasa el pedido a 'Diseño Aprobado'.
 */
@Entity
@Table(name = "diseno")
@DynamicUpdate
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@EqualsAndHashCode(onlyExplicitlyIncluded = true)
public class Diseno {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_diseno")
    @EqualsAndHashCode.Include
    private Integer idDiseno;

    @Column(name = "nro_diseno", nullable = false, unique = true, length = 30)
    private String nroDiseno;

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "id_pedido", nullable = false, unique = true)
    private Pedido pedido;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "id_disenador", nullable = false)
    private Empleado disenador;

    /** Link de diseños anteriores a V21 (ahora la muestra es una imagen: archivoMuestra). */
    @Column(name = "archivo_muestra_url", columnDefinition = "TEXT")
    private String archivoMuestraUrl;

    /** V21: ultima muestra cargada como imagen (las versiones estan en diseno_muestra). */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "id_archivo_muestra")
    private Archivo archivoMuestra;

    /** V21: referencias escritas por el asesor. */
    @Column(name = "pautas_texto", columnDefinition = "TEXT")
    private String pautasTexto;

    /** Hay algo que mostrar al cliente (imagen o link de antes). */
    public boolean tieneMuestra() {
        return archivoMuestra != null || archivoMuestraUrl != null;
    }

    @Convert(converter = EstadoDisenoConverter.class)
    @ColumnTransformer(write = "?::estado_diseno_enum")
    @Column(name = "estado_diseno", nullable = false, columnDefinition = "estado_diseno_enum")
    @Builder.Default
    private EstadoDiseno estadoDiseno = EstadoDiseno.PENDIENTE;

    @Generated(event = EventType.INSERT)
    @Column(name = "fecha_asignacion", nullable = false, insertable = false, updatable = false)
    private OffsetDateTime fechaAsignacion;

    @Generated(event = {EventType.INSERT, EventType.UPDATE})
    @Column(name = "fecha_trabajo", insertable = false, updatable = false)
    private OffsetDateTime fechaTrabajo;

    @Generated(event = {EventType.INSERT, EventType.UPDATE})
    @Column(name = "fecha_aprobacion", insertable = false, updatable = false)
    private OffsetDateTime fechaAprobacion;

    @Generated(event = {EventType.INSERT, EventType.UPDATE})
    @Column(name = "tiempo_respuesta_horas", precision = 8, scale = 2, insertable = false, updatable = false)
    private BigDecimal tiempoRespuestaHoras;

    /** Veces que el cliente rechazo el diseño y pidio cambios. */
    @Generated(event = {EventType.INSERT, EventType.UPDATE})
    @Column(name = "revisiones", nullable = false, insertable = false, updatable = false)
    private Integer revisiones;

    /** Ultimo pedido de cambios del cliente. */
    @Column(name = "observaciones_cliente", columnDefinition = "TEXT")
    private String observacionesCliente;
}
