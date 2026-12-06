package com.creconf.backend.entity;

import jakarta.persistence.*;
import lombok.*;

import java.time.OffsetDateTime;

/** Version de la muestra de un diseño, como imagen (V21): v1, v2... una por revision. */
@Entity
@Table(name = "diseno_muestra")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@EqualsAndHashCode(onlyExplicitlyIncluded = true)
public class DisenoMuestra {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_muestra")
    @EqualsAndHashCode.Include
    private Integer idMuestra;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "id_diseno", nullable = false)
    private Diseno diseno;

    @Column(name = "version", nullable = false)
    private Integer version;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "id_archivo", nullable = false)
    private Archivo archivo;

    @Column(name = "comentario", columnDefinition = "TEXT")
    private String comentario;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "subida_por")
    private Usuario subidaPor;

    @Column(name = "fecha", nullable = false, insertable = false, updatable = false)
    @org.hibernate.annotations.Generated
    private OffsetDateTime fecha;
}
