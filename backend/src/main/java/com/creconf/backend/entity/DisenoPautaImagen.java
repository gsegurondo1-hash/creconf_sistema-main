package com.creconf.backend.entity;

import jakarta.persistence.*;
import lombok.*;

import java.time.OffsetDateTime;

/** Imagen de referencia de las pautas de un diseño (V21). */
@Entity
@Table(name = "diseno_pauta_imagen")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@EqualsAndHashCode(onlyExplicitlyIncluded = true)
public class DisenoPautaImagen {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_pauta_imagen")
    @EqualsAndHashCode.Include
    private Integer idPautaImagen;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "id_diseno", nullable = false)
    private Diseno diseno;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "id_archivo", nullable = false)
    private Archivo archivo;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "subida_por")
    private Usuario subidaPor;

    @Column(name = "fecha", nullable = false, insertable = false, updatable = false)
    @org.hibernate.annotations.Generated
    private OffsetDateTime fecha;
}
