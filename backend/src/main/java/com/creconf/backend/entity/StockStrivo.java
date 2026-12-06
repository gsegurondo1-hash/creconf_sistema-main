package com.creconf.backend.entity;

import jakarta.persistence.*;
import lombok.*;

/**
 * Stock de una prenda STRIVO por talla y color (V19). cantidad la mueve solo el trigger de
 * movimiento_strivo (la BD es la fuente de verdad); stockMinimo lo fija Almacen.
 */
@Entity
@Table(name = "stock_strivo")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@EqualsAndHashCode(onlyExplicitlyIncluded = true)
public class StockStrivo {

    @Id
    @Column(name = "id_variante")
    @EqualsAndHashCode.Include
    private Integer idVariante;

    @Column(name = "cantidad", nullable = false, insertable = false, updatable = false)
    @org.hibernate.annotations.Generated
    private Integer cantidad;

    @Column(name = "stock_minimo", nullable = false)
    @Builder.Default
    private Integer stockMinimo = 0;
}
