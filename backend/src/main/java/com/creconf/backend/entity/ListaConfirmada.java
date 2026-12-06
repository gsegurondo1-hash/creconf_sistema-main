package com.creconf.backend.entity;

import jakarta.persistence.*;
import lombok.*;

import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * Version de la lista confirmada de un pedido (V22): el RESUMEN de la lista (cuantas prendas de
 * cada tipo por molde y talla), no los nombres. Una version guardada no se modifica (trigger):
 * corregir = guardar la version siguiente.
 */
@Entity
@Table(name = "lista_confirmada")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@EqualsAndHashCode(onlyExplicitlyIncluded = true)
public class ListaConfirmada {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_lista")
    @EqualsAndHashCode.Include
    private Integer idLista;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "id_pedido", nullable = false)
    private Pedido pedido;

    @Column(name = "version", nullable = false)
    private Integer version;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "id_coordinador", nullable = false)
    private Usuario coordinador;

    @Column(name = "fecha", nullable = false, insertable = false, updatable = false)
    @org.hibernate.annotations.Generated
    private OffsetDateTime fecha;

    @Column(name = "tela", length = 150)
    private String tela;

    @Column(name = "modelo", length = 150)
    private String modelo;

    @Column(name = "observacion_general", columnDefinition = "TEXT")
    private String observacionGeneral;

    @Column(name = "motivo_cambio", columnDefinition = "TEXT")
    private String motivoCambio;

    @Column(name = "total_unidades", nullable = false)
    private Integer totalUnidades;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "id_archivo_respaldo")
    private Archivo archivoRespaldo;

    @OneToMany(mappedBy = "lista", cascade = CascadeType.PERSIST, orphanRemoval = false)
    @Builder.Default
    private List<ListaConfirmadaDetalle> detalles = new ArrayList<>();

    @OneToMany(mappedBy = "lista", cascade = CascadeType.PERSIST, orphanRemoval = false)
    @Builder.Default
    private List<ListaConfirmadaObservacion> observaciones = new ArrayList<>();
}
