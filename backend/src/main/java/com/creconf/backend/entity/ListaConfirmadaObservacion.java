package com.creconf.backend.entity;

import jakarta.persistence.*;
import lombok.*;

/** Observacion de una talla de la lista confirmada (V22), p. ej. "2 con manga larga". */
@Entity
@Table(name = "lista_confirmada_observacion")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@EqualsAndHashCode(onlyExplicitlyIncluded = true)
public class ListaConfirmadaObservacion {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_observacion")
    @EqualsAndHashCode.Include
    private Integer idObservacion;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "id_lista", nullable = false)
    private ListaConfirmada lista;

    @Column(name = "molde", nullable = false, length = 10)
    private String molde;

    @Column(name = "talla", nullable = false, length = 10)
    private String talla;

    @Column(name = "texto", nullable = false, columnDefinition = "TEXT")
    private String texto;
}
