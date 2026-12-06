package com.creconf.backend.entity;

import jakarta.persistence.*;
import lombok.*;

/** Prendas que salieron (V25): molde, talla, prenda y cantidad. */
@Entity
@Table(name = "salida_taller_detalle")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@EqualsAndHashCode(onlyExplicitlyIncluded = true)
public class SalidaTallerDetalle {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_detalle")
    @EqualsAndHashCode.Include
    private Integer idDetalle;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "id_salida", nullable = false)
    private SalidaTaller salida;

    @Column(name = "molde", nullable = false, length = 10)
    private String molde;

    @Column(name = "talla", nullable = false, length = 10)
    private String talla;

    @Column(name = "prenda", nullable = false, length = 80)
    private String prenda;

    @Column(name = "cantidad", nullable = false)
    private Integer cantidad;
}
