package com.creconf.backend.service.impl;

import com.creconf.backend.dto.StockProductoRequest;
import com.creconf.backend.dto.StockProductoResponse;
import com.creconf.backend.entity.*;
import com.creconf.backend.exception.RecursoNoEncontradoException;
import com.creconf.backend.exception.ReglaDeNegocioException;
import com.creconf.backend.repository.PedidoRepository;
import com.creconf.backend.repository.ProductoRepository;
import com.creconf.backend.repository.ReposicionRepository;
import com.creconf.backend.repository.StockProductoRepository;
import com.creconf.backend.service.StockProductoService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

import static com.creconf.backend.service.impl.ReglasComunes.limpiar;

@Service
@Validated
@RequiredArgsConstructor
@Transactional
public class StockProductoServiceImpl implements StockProductoService {

    /** Solo sobran prendas de un pedido ya producido. */
    private static final Set<EstadoPedido> PEDIDO_PRODUCIDO =
            EnumSet.of(EstadoPedido.LISTO_PARA_DESPACHO, EstadoPedido.ENTREGADO);

    private final StockProductoRepository stockRepository;
    private final ProductoRepository productoRepository;
    private final PedidoRepository pedidoRepository;
    private final ReposicionRepository reposicionRepository;

    @Override
    public StockProductoResponse registrar(StockProductoRequest request) {
        Producto producto = productoRepository.findById(request.idProducto())
                .orElseThrow(() -> new RecursoNoEncontradoException("Producto no encontrado: " + request.idProducto()));

        Pedido pedido = null;
        if (request.idPedidoOrigen() != null) {
            pedido = pedidoRepository.findById(request.idPedidoOrigen())
                    .orElseThrow(() -> new RecursoNoEncontradoException("Pedido no encontrado: " + request.idPedidoOrigen()));
            if (!PEDIDO_PRODUCIDO.contains(pedido.getEstadoPedido())) {
                throw new ReglaDeNegocioException("El pedido " + pedido.getNroHoja() + " aun no termino su produccion ("
                        + pedido.getEstadoPedido().getValorBd() + "); todavia no puede tener sobrantes");
            }
            if (reposicionRepository.prendasDelProductoEnPedido(pedido.getIdPedido(), producto.getIdProducto()) == 0) {
                throw new ReglaDeNegocioException("El pedido " + pedido.getNroHoja() + " no incluye " + producto.getNombre());
            }
        } else if (request.tipoAlmacen() == TipoAlmacen.SOBRANTE_PRODUCCION) {
            throw new ReglaDeNegocioException("Un sobrante de produccion debe indicar de que pedido salio");
        }

        StockProducto s = StockProducto.builder()
                .producto(producto)
                .pedidoOrigen(pedido)
                .tipoAlmacen(request.tipoAlmacen())
                .cantidad(request.cantidad())
                .estaPersonalizado(request.estaPersonalizado())
                .precioRemate(request.precioRemate() == null ? BigDecimal.ZERO
                        : request.precioRemate().setScale(2, RoundingMode.HALF_UP))
                .ubicacionAlmacen(limpiar(request.ubicacionAlmacen()))
                .motivoIngreso(limpiar(request.motivoIngreso()))
                .build();
        return toResponse(stockRepository.saveAndFlush(s));
    }

    @Override
    public StockProductoResponse retirar(Integer idStockProducto, Integer cantidad) {
        StockProducto s = stockRepository.findById(idStockProducto)
                .orElseThrow(() -> new RecursoNoEncontradoException("Stock no encontrado: " + idStockProducto));
        if (cantidad > s.getCantidad()) {
            throw new ReglaDeNegocioException("Solo hay " + s.getCantidad() + " unidades de " + s.getProducto().getNombre());
        }
        StockProductoResponse antes = toResponse(s);
        if (cantidad.equals(s.getCantidad())) {
            stockRepository.delete(s);
            return new StockProductoResponse(antes.idStockProducto(), antes.idProducto(), antes.nombreProducto(),
                    antes.idPedidoOrigen(), antes.nroHojaPedidoOrigen(), antes.tipoAlmacen(), 0,
                    antes.estaPersonalizado(), antes.precioRemate(), antes.moneda(), antes.ubicacionAlmacen(),
                    antes.motivoIngreso(), antes.fechaIngreso());
        }
        s.setCantidad(s.getCantidad() - cantidad);
        return toResponse(stockRepository.saveAndFlush(s));
    }

    @Override
    @Transactional(readOnly = true)
    public List<StockProductoResponse> listar(TipoAlmacen tipo) {
        List<StockProducto> lista = tipo == null ? stockRepository.findAllByOrderByFechaIngresoDesc()
                : stockRepository.findByTipoAlmacenOrderByFechaIngresoDesc(tipo);
        return lista.stream().map(this::toResponse).toList();
    }

    private StockProductoResponse toResponse(StockProducto s) {
        Pedido p = s.getPedidoOrigen();
        return new StockProductoResponse(s.getIdStockProducto(), s.getProducto().getIdProducto(), s.getProducto().getNombre(),
                p == null ? null : p.getIdPedido(), p == null ? null : p.getNroHoja(), s.getTipoAlmacen(), s.getCantidad(),
                Boolean.TRUE.equals(s.getEstaPersonalizado()), s.getPrecioRemate(), s.getMoneda(),
                s.getUbicacionAlmacen(), s.getMotivoIngreso(), s.getFechaIngreso());
    }
}
