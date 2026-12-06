package com.creconf.backend.entity;

import jakarta.persistence.*;
import lombok.*;

import java.math.BigDecimal;
import java.time.LocalDate;

/** Convenio con un club auspiciado (V20): descuento sobre el total de las proformas de sus clientes. */
@Entity
@Table(name = "alianza")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@EqualsAndHashCode(onlyExplicitlyIncluded = true)
public class Alianza {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_alianza")
    @EqualsAndHashCode.Include
    private Integer idAlianza;

    @Column(name = "nombre", nullable = false, unique = true, length = 150)
    private String nombre;

    @Column(name = "porcentaje", nullable = false, precision = 5, scale = 2)
    private BigDecimal porcentaje;

    @Column(name = "vigente_desde", nullable = false)
    private LocalDate vigenteDesde;

    /** null = sin fecha de fin. */
    @Column(name = "vigente_hasta")
    private LocalDate vigenteHasta;

    @Column(name = "observacion", columnDefinition = "TEXT")
    private String observacion;

    @Column(name = "habilitada", nullable = false)
    @Builder.Default
    private Boolean habilitada = true;

    public boolean vigenteEl(LocalDate dia) {
        return Boolean.TRUE.equals(habilitada) && !dia.isBefore(vigenteDesde)
                && (vigenteHasta == null || !dia.isAfter(vigenteHasta));
    }
}
