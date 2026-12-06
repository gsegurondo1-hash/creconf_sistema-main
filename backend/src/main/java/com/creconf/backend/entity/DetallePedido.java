package com.creconf.backend.entity;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.BatchSize;
import org.hibernate.annotations.Generated;
import org.hibernate.generator.EventType;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

/** Linea de un pedido: una variante (producto+talla+color) con su cantidad y precio. */
@Entity
@Table(name = "detalle_pedido")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@EqualsAndHashCode(onlyExplicitlyIncluded = true)
public class DetallePedido {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_detalle_pedido")
    @EqualsAndHashCode.Include
    private Integer idDetallePedido;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "id_pedido", nullable = false)
    private Pedido pedido;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "id_variante", nullable = false)
    private VarianteProducto variante;

    @Column(name = "cantidad", nullable = false)
    private Integer cantidad;

    @Column(name = "precio_unitario", nullable = false, precision = 12, scale = 2)
    private BigDecimal precioUnitario;

    /** Columna GENERATED ALWAYS (cantidad * precio_unitario) en BD. */
    @Generated(event = {EventType.INSERT, EventType.UPDATE})
    @Column(name = "subtotal", precision = 12, scale = 2, insertable = false, updatable = false)
    private BigDecimal subtotal;

    /**
     * Personalizacion por prenda (dorsal, nombre). @BatchSize evita el
     * problema N+1 al cargar los items de varios detalles a la vez.
     */
    @OneToMany(mappedBy = "detallePedido", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("idItem ASC")
    @BatchSize(size = 50)
    @Builder.Default
    private List<DetallePedidoItem> items = new ArrayList<>();

    public void agregarItem(DetallePedidoItem item) {
        items.add(item);
        item.setDetallePedido(this);
    }
}
