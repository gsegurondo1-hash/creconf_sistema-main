package com.creconf.backend.repository;

import com.creconf.backend.entity.EstadoConfirmacionPago;
import com.creconf.backend.entity.Pago;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.util.List;

public interface PagoRepository extends JpaRepository<Pago, Integer> {

    List<Pago> findByPedido_IdPedidoOrderByFechaPagoAsc(Integer idPedido);

    /** Panel "pagos por verificar" (usa el indice parcial idx_pago_pendientes). */
    @EntityGraph(attributePaths = {"pedido", "pedido.cliente"})
    Page<Pago> findByEstadoConfirmacionOrderByFechaPagoAsc(EstadoConfirmacionPago estado, Pageable pageable);

    boolean existsByPedido_IdPedido(Integer idPedido);

    /** Suma de pagos de un pedido en un estado dado (p. ej. los que siguen en verificacion). */
    @Query("""
            SELECT COALESCE(SUM(p.montoPagado), 0)
            FROM Pago p
            WHERE p.pedido.idPedido = :idPedido AND p.estadoConfirmacion = :estado
            """)
    BigDecimal sumarPorPedidoYEstado(@Param("idPedido") Integer idPedido,
                                     @Param("estado") EstadoConfirmacionPago estado);

    /** Mismo criterio que el indice unico ux_pago_comprobante_qr (V6). */
    boolean existsByNroComprobanteQrAndEstadoConfirmacionNot(String nroComprobanteQr,
                                                             EstadoConfirmacionPago estado);
}
