package com.creconf.backend.entity;

import jakarta.persistence.*;
import lombok.*;
import java.math.BigDecimal;

@Entity
@Table(name = "variante_producto")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@EqualsAndHashCode(onlyExplicitlyIncluded = true)
public class VarianteProducto {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_variante")
    @EqualsAndHashCode.Include
    private Integer idVariante;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "id_producto", nullable = false)
    private Producto producto;

    @Column(name = "talla", nullable = false, length = 10)
    private String talla;

    @Column(name = "color_base", nullable = false, length = 50)
    private String colorBase;

    @Column(name = "sobreprecio", nullable = false, precision = 12, scale = 2)
    @Builder.Default
    private BigDecimal sobreprecio = BigDecimal.ZERO;

    @Column(name = "habilitado", nullable = false)
    @Builder.Default
    private Boolean habilitado = true;
}
