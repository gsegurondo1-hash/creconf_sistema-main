package com.creconf.backend.entity;

import jakarta.persistence.*;
import lombok.*;

/** Columna de la lista confirmada (V22): Conjunto, Solo polera, Solo short... */
@Entity
@Table(name = "tipo_prenda_lista")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@EqualsAndHashCode(onlyExplicitlyIncluded = true)
public class TipoPrendaLista {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_tipo_prenda")
    @EqualsAndHashCode.Include
    private Integer idTipoPrenda;

    @Column(name = "nombre", nullable = false, length = 60)
    private String nombre;

    @Column(name = "orden", nullable = false)
    @Builder.Default
    private Integer orden = 100;

    @Column(name = "habilitado", nullable = false)
    @Builder.Default
    private Boolean habilitado = true;
}
