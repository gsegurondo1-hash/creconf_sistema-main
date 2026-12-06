package com.creconf.backend.entity;

import jakarta.persistence.*;
import lombok.*;
import java.math.BigDecimal;
import java.time.OffsetDateTime;

@Entity
@Table(name = "insumo")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@EqualsAndHashCode(onlyExplicitlyIncluded = true)
public class Insumo {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_insumo")
    @EqualsAndHashCode.Include
    private Integer idInsumo;

    @Column(name = "codigo_sku", nullable = false, unique = true, length = 50)
    private String codigoSku;

    @Column(name = "nombre", nullable = false, length = 150)
    private String nombre;

    @Column(name = "categoria", nullable = false, length = 50)
    private String categoria;

    @Column(name = "unidad_medida", nullable = false, length = 20)
    private String unidadMedida;

    @Column(name = "stock_inicial", nullable = false, precision = 12, scale = 2)
    @Builder.Default
    private BigDecimal stockInicial = BigDecimal.ZERO;

    /**
     * Solo lectura desde la aplicacion en el flujo normal: la actualizan
     * los triggers de BD (trg_actualizar_stock) al insertar un
     * movimiento_inventario. El Service NO debe escribir este campo
     * directamente salvo una correccion administrativa explicita.
     */
    @Column(name = "existencias_actuales", nullable = false, precision = 12, scale = 2)
    @Builder.Default
    private BigDecimal existenciasActuales = BigDecimal.ZERO;

    @Column(name = "stock_minimo", nullable = false, precision = 12, scale = 2)
    @Builder.Default
    private BigDecimal stockMinimo = BigDecimal.ZERO;

    @Column(name = "ultima_actualizacion", nullable = false)
    private OffsetDateTime ultimaActualizacion;

    @Column(name = "detalles", columnDefinition = "TEXT")
    private String detalles;

    @PrePersist
    void prePersist() {
        if (ultimaActualizacion == null) {
            ultimaActualizacion = OffsetDateTime.now();
        }
    }

    /** true si existencias_actuales <= stock_minimo (alerta de reposicion). */
    @Transient
    public boolean isStockBajo() {
        return existenciasActuales != null && stockMinimo != null
                && existenciasActuales.compareTo(stockMinimo) <= 0;
    }
}
