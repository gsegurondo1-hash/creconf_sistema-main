package com.creconf.backend.entity;

import jakarta.persistence.*;
import lombok.*;

import java.math.BigDecimal;

/** Area del taller (V24): el flujo de produccion, en orden, con su meta de horas. Lo edita el Administrador. */
@Entity
@Table(name = "area_taller")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@EqualsAndHashCode(onlyExplicitlyIncluded = true)
public class AreaTaller {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_area")
    @EqualsAndHashCode.Include
    private Integer idArea;

    @Column(name = "nombre", nullable = false, length = 60)
    private String nombre;

    @Column(name = "orden", nullable = false)
    @Builder.Default
    private Integer orden = 100;

    /** Horas que deberia tardar un pedido en esta area; null = sin meta. */
    @Column(name = "meta_horas", precision = 8, scale = 2)
    private BigDecimal metaHoras;

    @Column(name = "habilitado", nullable = false)
    @Builder.Default
    private Boolean habilitado = true;
}
