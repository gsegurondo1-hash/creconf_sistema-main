package com.creconf.backend.entity;

import jakarta.persistence.*;
import lombok.*;
import java.math.BigDecimal;

@Entity
@Table(name = "producto")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@EqualsAndHashCode(onlyExplicitlyIncluded = true)
public class Producto {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_producto")
    @EqualsAndHashCode.Include
    private Integer idProducto;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "id_tipo_producto", nullable = false)
    private TipoProducto tipoProducto;

    @Column(name = "nombre", nullable = false, length = 150)
    private String nombre;

    /** Linea comercial: Estándar, Premium o Élite (CHECK en BD). Opcional desde V19 (combos generales, STRIVO por unidad). */
    @Column(name = "linea", length = 50)
    private String linea;

    /** V19: CRECONF (uniformes a pedido) o STRIVO (marca propia). */
    @Column(name = "marca", nullable = false, length = 10)
    @Builder.Default
    private String marca = MARCA_CRECONF;

    /** V19: codigo del portafolio (COM-001...), unico, opcional. */
    @Column(name = "codigo", length = 20)
    private String codigo;

    /** V19: "A pedido" (se confecciona) o "Por unidad" (prenda STRIVO con stock). */
    @Column(name = "venta", nullable = false, length = 12)
    @Builder.Default
    private String venta = VENTA_A_PEDIDO;

    /** V19: coleccion STRIVO (por ejemplo "1ra Exclusiva"). */
    @Column(name = "coleccion", length = 80)
    private String coleccion;

    public static final String MARCA_CRECONF = "CRECONF";
    public static final String MARCA_STRIVO = "STRIVO";
    public static final String VENTA_A_PEDIDO = "A pedido";
    public static final String VENTA_POR_UNIDAD = "Por unidad";

    /** Prenda STRIVO que se vende suelta desde su stock. */
    public boolean esStrivoPorUnidad() {
        return MARCA_STRIVO.equals(marca) && VENTA_POR_UNIDAD.equals(venta);
    }

    @Column(name = "descripcion", columnDefinition = "TEXT")
    private String descripcion;

    @Column(name = "precio_base", nullable = false, precision = 12, scale = 2)
    @Builder.Default
    private BigDecimal precioBase = BigDecimal.ZERO;

    @Column(name = "moneda", nullable = false, length = 3)
    @Builder.Default
    private String moneda = "BOB";

    @Column(name = "habilitado", nullable = false)
    @Builder.Default
    private Boolean habilitado = true;
}
