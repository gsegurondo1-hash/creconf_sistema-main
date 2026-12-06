package com.creconf.backend.entity;

import jakarta.persistence.*;
import lombok.*;

import java.time.OffsetDateTime;

/**
 * Bajada del pedido del taller a Atencion al Cliente (V24, planilla COD. 140502). Si no esta
 * completo no se baja: queda el registro con la observacion y el pedido sigue en el taller.
 */
@Entity
@Table(name = "bajada_atc")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@EqualsAndHashCode(onlyExplicitlyIncluded = true)
public class BajadaAtc {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_bajada")
    @EqualsAndHashCode.Include
    private Integer idBajada;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "id_pedido", nullable = false)
    private Pedido pedido;

    @Column(name = "fecha", nullable = false)
    private OffsetDateTime fecha;

    @Column(name = "completo", nullable = false)
    private Boolean completo;

    @Column(name = "prendas_contadas")
    private Integer prendasContadas;

    @Column(name = "observacion", columnDefinition = "TEXT")
    private String observacion;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "id_usuario_entrega", nullable = false)
    private Usuario entrega;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "id_empleado_recibe")
    private Empleado recibe;
}
