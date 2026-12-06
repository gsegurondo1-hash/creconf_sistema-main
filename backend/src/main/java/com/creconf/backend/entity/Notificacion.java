package com.creconf.backend.entity;

import jakarta.persistence.*;
import lombok.*;

import java.time.OffsetDateTime;

/** Aviso para una persona (V21), por ejemplo "el diseñador cargo la muestra". Se lee en la campana. */
@Entity
@Table(name = "notificacion")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@EqualsAndHashCode(onlyExplicitlyIncluded = true)
public class Notificacion {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_notificacion")
    @EqualsAndHashCode.Include
    private Integer idNotificacion;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "id_usuario", nullable = false)
    private Usuario usuario;

    @Column(name = "tipo", nullable = false, length = 30)
    private String tipo;

    @Column(name = "titulo", nullable = false, length = 150)
    private String titulo;

    @Column(name = "mensaje", columnDefinition = "TEXT")
    private String mensaje;

    /** Pantalla a la que lleva, por ejemplo "pedidos/12". */
    @Column(name = "ruta", length = 200)
    private String ruta;

    @Column(name = "leida", nullable = false)
    @Builder.Default
    private Boolean leida = false;

    @Column(name = "fecha", nullable = false, insertable = false, updatable = false)
    @org.hibernate.annotations.Generated
    private OffsetDateTime fecha;

    @Column(name = "fecha_leida")
    private OffsetDateTime fechaLeida;
}
