package com.creconf.backend.entity;

import jakarta.persistence.*;
import lombok.*;

/** Celda de la lista confirmada (V22): tipo de prenda x molde x talla = cantidad. */
@Entity
@Table(name = "lista_confirmada_detalle")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@EqualsAndHashCode(onlyExplicitlyIncluded = true)
public class ListaConfirmadaDetalle {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_detalle")
    @EqualsAndHashCode.Include
    private Integer idDetalle;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "id_lista", nullable = false)
    private ListaConfirmada lista;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "id_tipo_prenda", nullable = false)
    private TipoPrendaLista tipoPrenda;

    /** "Hombre", "Mujer" o "Niño" (ver MoldeLista). */
    @Column(name = "molde", nullable = false, length = 10)
    private String molde;

    @Column(name = "talla", nullable = false, length = 10)
    private String talla;

    @Column(name = "cantidad", nullable = false)
    private Integer cantidad;
}
