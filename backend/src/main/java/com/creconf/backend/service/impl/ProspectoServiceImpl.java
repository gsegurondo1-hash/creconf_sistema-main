package com.creconf.backend.service.impl;

import com.creconf.backend.dto.Archivos;
import com.creconf.backend.dto.ClienteRequest;
import com.creconf.backend.dto.PagoRequest;
import com.creconf.backend.dto.PedidoResponse;
import com.creconf.backend.dto.Prospectos;
import com.creconf.backend.entity.TipoPago;
import com.creconf.backend.service.ClienteService;
import com.creconf.backend.service.PagoService;
import com.creconf.backend.service.PedidoService;
import com.creconf.backend.service.ProspectoService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

/** Todo en una transaccion: si el deposito falla, no queda ni el cliente ni el prospecto a medias. */
@Service
@Validated
@RequiredArgsConstructor
@Transactional
public class ProspectoServiceImpl implements ProspectoService {

    private final ClienteService clienteService;
    private final PedidoService pedidoService;
    private final PagoService pagoService;

    @Override
    public PedidoResponse nuevo(Prospectos.Nuevo datos, Prospectos.Deposito deposito, Archivos.Subido comprobante,
                                Integer idUsuario) {
        PedidoResponse prospecto = pedidoService.registrarProspecto(datos, idUsuario);
        if (deposito == null) {
            return prospecto;
        }
        pagoService.registrar(new PagoRequest(prospecto.idPedido(), deposito.monto(), deposito.metodoPago(),
                TipoPago.ANTICIPO_DISENO, deposito.nroComprobanteQr(), deposito.detalle()), comprobante, idUsuario);
        return pedidoService.buscarPorId(prospecto.idPedido());
    }

    @Override
    public PedidoResponse nuevoCliente(ClienteRequest cliente, Prospectos.Nuevo datos, Prospectos.Deposito deposito,
                                       Archivos.Subido comprobante, Integer idUsuario) {
        Integer idCliente = clienteService.registrar(cliente, idUsuario).idCliente();
        return nuevo(datos.conCliente(idCliente), deposito, comprobante, idUsuario);
    }
}
