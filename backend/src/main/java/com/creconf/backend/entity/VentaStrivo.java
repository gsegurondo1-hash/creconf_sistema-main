package com.creconf.backend.entity;

import jakarta.persistence.*;
import lombok.*;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;

/** Venta directa de prendas STRIVO por unidad, con pago unico (V19). */
@Entity
@Table(name = "venta_strivo")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@EqualsAndHashCode(onlyExplicitlyIncluded = true)
public class VentaStrivo {

    public static final String PAGADA = "Pagada";
    public static final String ANULADA = "Anulada";

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_venta")
    @EqualsAndHashCode.Include
    private Integer idVenta;

    @Column(name = "nro_venta", nullable = false, unique = true, length = 20)
    private String nroVenta;

    /** Opcional: venta de mostrador sin cliente registrado. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "id_cliente")
    private Cliente cliente;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "id_vendedor", nullable = false)
    private Empleado vendedor;

    @Column(name = "fecha_venta", nullable = false, insertable = false, updatable = false)
    @org.hibernate.annotations.Generated
    private OffsetDateTime fechaVenta;

    @Column(name = "total", nullable = false, precision = 12, scale = 2)
    private BigDecimal total;

    @Column(name = "metodo_pago", nullable = false, length = 20)
    private String metodoPago;

    @Column(name = "nro_comprobante_qr", length = 100)
    private String nroComprobanteQr;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "id_archivo_comprobante")
    private Archivo archivoComprobante;

    @Column(name = "detalle", columnDefinition = "TEXT")
    private String detalle;

    @Column(name = "estado", nullable = false, length = 10)
    @Builder.Default
    private String estado = PAGADA;

    @Column(name = "motivo_anulacion", columnDefinition = "TEXT")
    private String motivoAnulacion;

    @Column(name = "fecha_anulacion")
    private OffsetDateTime fechaAnulacion;

    @OneToMany(mappedBy = "venta", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("idDetalle")
    @Builder.Default
    private List<VentaStrivoDetalle> lineas = new ArrayList<>();
}
