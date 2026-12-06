package com.creconf.backend.entity;

import jakarta.persistence.*;
import lombok.*;

/** Talla de un molde para la lista confirmada (V23): se agrega, renombra, ordena y oculta. */
@Entity
@Table(name = "talla_lista")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@EqualsAndHashCode(onlyExplicitlyIncluded = true)
public class TallaLista {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_talla")
    @EqualsAndHashCode.Include
    private Integer idTalla;

    /** "Hombre", "Mujer" o "Niño" (ver MoldeLista). */
    @Column(name = "molde", nullable = false, length = 10)
    private String molde;

    @Column(name = "nombre", nullable = false, length = 10)
    private String nombre;

    @Column(name = "orden", nullable = false)
    @Builder.Default
    private Integer orden = 100;

    @Column(name = "habilitado", nullable = false)
    @Builder.Default
    private Boolean habilitado = true;
}
