package com.creconf.backend.service.impl;

import com.creconf.backend.dto.DetallePedidoRequest;
import com.creconf.backend.dto.PedidoRequest;
import com.creconf.backend.dto.PedidoResponse;
import com.creconf.backend.dto.Repeticiones;
import com.creconf.backend.entity.DetallePedido;
import com.creconf.backend.entity.Pedido;
import com.creconf.backend.entity.VarianteProducto;
import com.creconf.backend.exception.RecursoNoEncontradoException;
import com.creconf.backend.exception.ReglaDeNegocioException;
import com.creconf.backend.repository.PedidoRepository;
import com.creconf.backend.service.PedidoService;
import com.creconf.backend.service.RepetirPedidoService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

@Service
@Validated
@RequiredArgsConstructor
@Transactional
public class RepetirPedidoServiceImpl implements RepetirPedidoService {

    /** Plazo de entrega que se propone para el pedido repetido. */
    static final int DIAS_DE_ENTREGA = 20;

    private final PedidoRepository pedidoRepository;
    private final PedidoService pedidoService;
    private final CatalogoPrecios catalogo;
    private final Clock clock;

    @Override
    @Transactional(readOnly = true)
    public Repeticiones.Propuesta preparar(Integer idPedido) {
        Pedido original = pedidoRepository.findConDetallesByIdPedido(idPedido)
                .orElseThrow(() -> new RecursoNoEncontradoException("Pedido no encontrado: " + idPedido));
        if (original.esProspecto()) {
            throw new ReglaDeNegocioException("El prospecto " + original.getNroHoja()
                    + " aún no es un pedido confirmado: no se puede repetir");
        }
        List<Repeticiones.Linea> lineas = new ArrayList<>();
        List<String> omitidas = new ArrayList<>();
        for (DetallePedido d : original.getDetalles()) {
            VarianteProducto v = d.getVariante();
            String descripcion = CatalogoPrecios.describir(v);
            if (!Boolean.TRUE.equals(v.getHabilitado()) || !Boolean.TRUE.equals(v.getProducto().getHabilitado())) {
                omitidas.add(descripcion + " (ya no está disponible para la venta)");
                continue;
            }
            lineas.add(new Repeticiones.Linea(v.getIdVariante(), descripcion, d.getCantidad(), d.getPrecioUnitario(),
                    catalogo.precioDeCatalogo(v)));
        }
        String observaciones = "Repite el pedido " + original.getNroHoja() + "."
                + (original.getObservaciones() == null ? "" : " " + original.getObservaciones());
        return new Repeticiones.Propuesta(original.getIdPedido(), original.getNroHoja(),
                original.getCliente().getIdCliente(), original.getCliente().getNombre(), original.getLinea(),
                observaciones, LocalDate.now(clock).plusDays(DIAS_DE_ENTREGA), lineas, omitidas);
    }

    @Override
    public PedidoResponse repetir(Integer idPedido, LocalDate fechaEntrega, Integer idAsesor, Integer idUsuario) {
        Repeticiones.Propuesta p = preparar(idPedido);
        if (p.lineas().isEmpty()) {
            throw new ReglaDeNegocioException("Ninguna prenda del pedido " + p.nroHojaOriginal()
                    + " sigue disponible para la venta");
        }
        LocalDate entrega = fechaEntrega == null ? p.fechaEntrega() : fechaEntrega;
        if (entrega.isBefore(LocalDate.now(clock))) {
            throw new ReglaDeNegocioException("La fecha de entrega no puede ser anterior a hoy");
        }
        List<DetallePedidoRequest> detalles = p.lineas().stream()
                .map(l -> new DetallePedidoRequest(l.idVariante(), l.cantidad(), null, null)).toList();
        return pedidoService.registrar(new PedidoRequest(null, p.idCliente(), idAsesor, p.linea(), entrega,
                p.observaciones(), detalles), idUsuario);
    }
}
