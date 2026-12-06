package com.creconf.backend.entity;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import java.time.OffsetDateTime;
import java.util.Map;

/**
 * Tabla de auditoria. Se llena automaticamente via triggers de BD para
 * pedido/cliente/insumo/usuario (ver V2__funciones_y_triggers.sql) y,
 * opcionalmente, la puede escribir tambien BitacoraService para
 * eventos que no tienen trigger (por ejemplo, acciones sobre
 * tipo_producto o variante_producto).
 */
@Entity
@Table(name = "bitacora")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@EqualsAndHashCode(onlyExplicitlyIncluded = true)
// V28: solo se agrega (la base rechaza UPDATE y DELETE); Hibernate tampoco intenta actualizarla.
@org.hibernate.annotations.Immutable
public class Bitacora {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_bitacora")
    @EqualsAndHashCode.Include
    private Long idBitacora;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "id_usuario")
    private Usuario usuario;

    @Column(name = "tabla_afectada", nullable = false, length = 50)
    private String tablaAfectada;

    @Column(name = "registro_afectado", nullable = false)
    private Integer registroAfectado;

    /** INSERT, UPDATE, DELETE o ALERTA. */
    @Column(name = "accion", nullable = false, length = 20)
    private String accion;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "datos_anteriores", columnDefinition = "jsonb")
    private Map<String, Object> datosAnteriores;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "datos_nuevos", columnDefinition = "jsonb")
    private Map<String, Object> datosNuevos;

    @Column(name = "fecha_evento", nullable = false, updatable = false)
    private OffsetDateTime fechaEvento;

    @PrePersist
    void prePersist() {
        if (fechaEvento == null) {
            fechaEvento = OffsetDateTime.now();
        }
    }
}
