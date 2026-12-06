package com.creconf.backend.service.impl;

import com.creconf.backend.dto.CotizacionRequest;
import com.creconf.backend.dto.CotizacionResponse;
import com.creconf.backend.dto.DetallePedidoRequest;
import com.creconf.backend.entity.*;
import com.creconf.backend.exception.RecursoNoEncontradoException;
import com.creconf.backend.exception.ReglaDeNegocioException;
import com.creconf.backend.repository.ClienteRepository;
import com.creconf.backend.repository.CotizacionRepository;
import com.creconf.backend.repository.EmpleadoRepository;
import com.creconf.backend.repository.PromocionRepository;
import com.creconf.backend.repository.UsuarioRepository;
import com.creconf.backend.service.CotizacionService;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.LocalDate;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static com.creconf.backend.service.impl.ReglasComunes.empleadoActivoDeArea;

@Service
@Validated
@RequiredArgsConstructor
@Transactional
public class CotizacionServiceImpl implements CotizacionService {

    private final CotizacionRepository cotizacionRepository;
    private final ClienteRepository clienteRepository;
    private final EmpleadoRepository empleadoRepository;
    private final PromocionRepository promocionRepository;
    private final UsuarioRepository usuarioRepository;
    private final CatalogoPrecios catalogo;
    private final ProformaPdf proformaPdf;
    private final Clock clock;

    @Override
    public CotizacionResponse cotizar(CotizacionRequest r) {
        return cotizar(r, null);
    }

    @Override
    public CotizacionResponse cotizar(CotizacionRequest r, Integer idUsuario) {
        Cliente cliente = clienteRepository.findById(r.idCliente())
                .orElseThrow(() -> new RecursoNoEncontradoException("Cliente no encontrado: " + r.idCliente()));
        if (!Boolean.TRUE.equals(cliente.getHabilitado())) {
            throw new ReglaDeNegocioException("El cliente " + cliente.getNombre() + " esta deshabilitado");
        }
        Empleado asesor = empleadoActivoDeArea(empleadoRepository, r.idAsesor(), Set.of(Areas.VENTAS, Areas.GERENCIA), "asesor");
        Map<Integer, VarianteProducto> variantes = catalogo.cargarVariantes(r.lineas());
        boolean strivo = Cotizacion.STRIVO.equals(r.tipo());
        LocalDate hoy = LocalDate.now(clock);

        String prefijo = "PRO-" + hoy.getYear() + "-";
        Cotizacion c = Cotizacion.builder()
                .nroProforma(prefijo + String.format("%04d", cotizacionRepository.ultimoCorrelativo(prefijo + "%") + 1))
                .cliente(cliente)
                .asesor(asesor)
                .tipo(r.tipo())
                .build();

        // 1) lineas: precio base + ajuste de la talla (o el negociado)
        StringBuilder detalle = new StringBuilder();
        BigDecimal subtotal = BigDecimal.ZERO;
        int prendas = 0;
        for (DetallePedidoRequest l : r.lineas()) {
            VarianteProducto v = variantes.get(l.idVariante());
            if (strivo && !v.getProducto().esStrivoPorUnidad()) {
                throw new ReglaDeNegocioException("Una proforma STRIVO lleva solo prendas STRIVO por unidad: «"
                        + v.getProducto().getNombre() + "» no lo es (usa una proforma Personalizado)");
            }
            BigDecimal precio = catalogo.precioDeLinea(l, v);
            BigDecimal deCatalogo = v.getProducto().getPrecioBase().add(v.getSobreprecio());
            BigDecimal linea = precio.multiply(BigDecimal.valueOf(l.cantidad()));
            c.getLineas().add(CotizacionDetalle.builder().cotizacion(c).variante(v).cantidad(l.cantidad())
                    .precioBase(v.getProducto().getPrecioBase()).ajusteTalla(v.getSobreprecio())
                    .precioUnitario(precio).negociado(precio.compareTo(deCatalogo) != 0).build());
            subtotal = subtotal.add(linea);
            prendas += l.cantidad();
            detalle.append(l.cantidad()).append(" x ").append(CatalogoPrecios.describir(v))
                    .append(" a ").append(precio).append(" Bs = ").append(linea).append(" Bs\n");
        }

        // 2) promociones vigentes
        BigDecimal promos = BigDecimal.ZERO;
        Set<Integer> idsPromos = r.idsPromociones() == null ? Set.of() : new LinkedHashSet<>(r.idsPromociones());
        for (Integer idPromo : idsPromos) {
            Promocion p = promocionRepository.findById(idPromo)
                    .orElseThrow(() -> new RecursoNoEncontradoException("Promoción no encontrada: " + idPromo));
            if (!p.vigenteEl(hoy)) {
                throw new ReglaDeNegocioException("La promoción «" + p.getNombre() + "» no está vigente (válida del "
                        + p.getVigenteDesde() + " al " + p.getVigenteHasta() + ")");
            }
            BigDecimal monto = p.montoSobre(subtotal, prendas);
            c.getPromociones().add(CotizacionPromocion.builder().cotizacion(c).promocion(p).monto(monto).build());
            promos = promos.add(monto);
            detalle.append("Promoción ").append(p.getNombre()).append(": ").append(monto).append(" Bs\n");
        }

        // 3) alianza del cliente (se aplica sola)
        BigDecimal descuento = BigDecimal.ZERO;
        Alianza alianza = cliente.getAlianza();
        if (alianza != null && alianza.vigenteEl(hoy)) {
            descuento = subtotal.add(promos).max(BigDecimal.ZERO)
                    .multiply(alianza.getPorcentaje()).divide(BigDecimal.valueOf(100), 2, RoundingMode.HALF_UP);
            c.setAlianza(alianza);
            c.setPorcentajeAlianza(alianza.getPorcentaje());
            c.setAlianzaAplicadaPor(idUsuario == null ? null : usuarioRepository.getReferenceById(idUsuario));
            detalle.append("Alianza ").append(alianza.getNombre()).append(" (").append(alianza.getPorcentaje().stripTrailingZeros()
                    .toPlainString()).append("%): -").append(descuento).append(" Bs\n");
        }

        BigDecimal total = subtotal.add(promos).subtract(descuento);
        if (total.signum() < 0) {
            throw new ReglaDeNegocioException("Con esas promociones el total queda negativo: revisa los descuentos");
        }
        c.setSubtotal(subtotal);
        c.setTotalPromociones(promos);
        c.setDescuentoAlianza(descuento);
        c.setTotal(total);
        c.setDetallePedido(detalle.toString().strip());
        return toResponse(cotizacionRepository.saveAndFlush(c));
    }

    @Override
    @Transactional(readOnly = true)
    public CotizacionResponse buscarPorId(Integer idCotizacion) {
        return toResponse(obtener(idCotizacion));
    }

    @Override
    @Transactional(readOnly = true)
    public List<CotizacionResponse> listarPorCliente(Integer idCliente) {
        return cotizacionRepository.findByCliente_IdClienteOrderByFechaEmisionDesc(idCliente)
                .stream().map(this::toResponse).toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<CotizacionResponse> recientes(int maximo) {
        return cotizacionRepository.findAllByOrderByFechaEmisionDesc(PageRequest.of(0, Math.max(1, maximo)))
                .stream().map(this::toResponse).toList();
    }

    @Override
    @Transactional(readOnly = true)
    public byte[] pdf(Integer idCotizacion) {
        return proformaPdf.generar(toResponse(obtener(idCotizacion)));
    }

    private Cotizacion obtener(Integer idCotizacion) {
        return cotizacionRepository.findConRelacionesByIdCotizacion(idCotizacion)
                .orElseThrow(() -> new RecursoNoEncontradoException("Cotizacion no encontrada: " + idCotizacion));
    }

    private CotizacionResponse toResponse(Cotizacion c) {
        List<CotizacionResponse.Linea> lineas = c.getLineas().stream().map(d -> {
            Producto p = d.getVariante().getProducto();
            return new CotizacionResponse.Linea(p.getCodigo(), p.getNombre(), p.getMarca(), d.getVariante().getTalla(),
                    d.getVariante().getColorBase(), d.getCantidad(), d.getPrecioBase(), d.getAjusteTalla(),
                    d.getPrecioUnitario(), Boolean.TRUE.equals(d.getNegociado()),
                    d.getSubtotal() != null ? d.getSubtotal() : d.getPrecioUnitario().multiply(BigDecimal.valueOf(d.getCantidad())));
        }).toList();
        List<CotizacionResponse.PromocionAplicada> promos = c.getPromociones().stream()
                .map(cp -> new CotizacionResponse.PromocionAplicada(cp.getPromocion().getNombre(),
                        resumen(cp.getPromocion()), cp.getMonto()))
                .toList();
        return new CotizacionResponse(c.getIdCotizacion(), c.getNroProforma(), c.getCliente().getIdCliente(),
                c.getCliente().getNombre(), c.getAsesor().getIdEmpleado(), ReglasComunes.nombre(c.getAsesor()),
                c.getFechaEmision(), c.getDetallePedido(), c.getTotal(), c.getMoneda(), c.getTipo(),
                c.getSubtotal() != null ? c.getSubtotal() : c.getTotal(), c.getTotalPromociones(), c.getDescuentoAlianza(),
                c.getAlianza() == null ? null : c.getAlianza().getNombre(), c.getPorcentajeAlianza(),
                c.getAlianzaAplicadaPor() == null ? null : c.getAlianzaAplicadaPor().getNombre(), lineas, promos);
    }

    private static String resumen(Promocion p) {
        String signo = Promocion.DESCUENTO.equals(p.getSentido()) ? "−" : "+";
        String v = Promocion.PORCENTAJE.equals(p.getTipoValor()) ? p.getValor().stripTrailingZeros().toPlainString() + "%"
                : "Bs " + p.getValor().stripTrailingZeros().toPlainString();
        return signo + v + (Promocion.POR_PRENDA.equals(p.getAplica()) && Promocion.MONTO.equals(p.getTipoValor()) ? " por prenda" : "");
    }
}
