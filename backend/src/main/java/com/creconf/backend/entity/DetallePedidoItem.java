package com.creconf.backend.entity;

import jakarta.persistence.*;
import lombok.*;

/** Personalizacion de una prenda concreta dentro de un detalle (dorsal, nombre). */
@Entity
@Table(name = "detalle_pedido_item")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@EqualsAndHashCode(onlyExplicitlyIncluded = true)
public class DetallePedidoItem {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_item")
    @EqualsAndHashCode.Include
    private Integer idItem;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "id_detalle_pedido", nullable = false)
    private DetallePedido detallePedido;

    @Column(name = "numero_dorsal")
    private Integer numeroDorsal;

    @Column(name = "nombre_personalizado", length = 100)
    private String nombrePersonalizado;

    @Column(name = "observacion", columnDefinition = "TEXT")
    private String observacion;
}
