package com.creconf.backend.entity;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.Generated;
import org.hibernate.generator.EventType;

import java.math.BigDecimal;
import java.time.OffsetDateTime;

/** Proforma que el asesor entrega al cliente antes de que confirme el pedido. */
@Entity
@Table(name = "cotizacion")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@EqualsAndHashCode(onlyExplicitlyIncluded = true)
public class Cotizacion {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_cotizacion")
    @EqualsAndHashCode.Include
    private Integer idCotizacion;

    @Column(name = "nro_proforma", nullable = false, unique = true, length = 30)
    private String nroProforma;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "id_cliente", nullable = false)
    private Cliente cliente;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "id_asesor", nullable = false)
    private Empleado asesor;

    @Generated(event = EventType.INSERT)
    @Column(name = "fecha_emision", nullable = false, insertable = false, updatable = false)
    private OffsetDateTime fechaEmision;

    /** Detalle legible de la proforma (una linea por producto). */
    @Column(name = "detalle_pedido", nullable = false, columnDefinition = "TEXT")
    private String detallePedido;

    @Column(name = "total", nullable = false, precision = 12, scale = 2)
    private BigDecimal total;

    @Column(name = "moneda", nullable = false, length = 3)
    @Builder.Default
    private String moneda = "BOB";

    @Column(name = "tipo_cambio", nullable = false, precision = 8, scale = 4)
    @Builder.Default
    private BigDecimal tipoCambio = BigDecimal.ONE;

    @Column(name = "enlace_pdf_url", columnDefinition = "TEXT")
    private String enlacePdfUrl;

    public static final String PERSONALIZADO = "Personalizado";
    public static final String STRIVO = "STRIVO";

    /** V20: "Personalizado" (todo el portafolio) o "STRIVO" (prendas STRIVO por unidad). */
    @Column(name = "tipo", nullable = false, length = 15)
    @Builder.Default
    private String tipo = PERSONALIZADO;

    @Column(name = "subtotal", precision = 12, scale = 2)
    private BigDecimal subtotal;

    @Column(name = "total_promociones", nullable = false, precision = 12, scale = 2)
    @Builder.Default
    private BigDecimal totalPromociones = BigDecimal.ZERO;

    @Column(name = "descuento_alianza", nullable = false, precision = 12, scale = 2)
    @Builder.Default
    private BigDecimal descuentoAlianza = BigDecimal.ZERO;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "id_alianza")
    private Alianza alianza;

    @Column(name = "porcentaje_alianza", precision = 5, scale = 2)
    private BigDecimal porcentajeAlianza;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "alianza_aplicada_por")
    private Usuario alianzaAplicadaPor;

    @OneToMany(mappedBy = "cotizacion", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("idDetalle")
    @Builder.Default
    private java.util.List<CotizacionDetalle> lineas = new java.util.ArrayList<>();

    @OneToMany(mappedBy = "cotizacion", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("id")
    @Builder.Default
    private java.util.List<CotizacionPromocion> promociones = new java.util.ArrayList<>();
}
