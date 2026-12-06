package com.creconf.backend.entity;

import jakarta.persistence.*;
import lombok.*;

import java.math.BigDecimal;
import java.time.OffsetDateTime;

/**
 * Paso del recorrido de un pedido por el taller (V24). Al entrar a la primera area el pedido copia
 * el flujo vigente; control de calidad registra entrada y salida de cada area.
 */
@Entity
@Table(name = "pedido_area")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@EqualsAndHashCode(onlyExplicitlyIncluded = true)
public class PedidoArea {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_pedido_area")
    @EqualsAndHashCode.Include
    private Integer idPedidoArea;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "id_pedido", nullable = false)
    private Pedido pedido;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "id_area", nullable = false)
    private AreaTaller area;

    @Column(name = "orden", nullable = false)
    private Integer orden;

    @Column(name = "nombre_area", nullable = false, length = 60)
    private String nombreArea;

    @Column(name = "entrada")
    private OffsetDateTime entrada;

    @Column(name = "salida")
    private OffsetDateTime salida;

    @Column(name = "horas", precision = 10, scale = 2)
    private BigDecimal horas;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "id_usuario_entrada")
    private Usuario registroEntrada;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "id_usuario_salida")
    private Usuario registroSalida;

    @Column(name = "observacion", columnDefinition = "TEXT")
    private String observacion;

    public boolean adentro() {
        return entrada != null && salida == null;
    }
}
