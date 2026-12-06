package com.creconf.backend.service.impl;

import com.creconf.backend.dto.Archivos;
import com.creconf.backend.dto.Strivo;
import com.creconf.backend.entity.*;
import com.creconf.backend.exception.RecursoNoEncontradoException;
import com.creconf.backend.exception.ReglaDeNegocioException;
import com.creconf.backend.repository.*;
import com.creconf.backend.service.ArchivoService;
import com.creconf.backend.service.StrivoService;
import jakarta.persistence.EntityManager;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import org.springframework.validation.annotation.Validated;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
@Validated
@RequiredArgsConstructor
@Transactional
public class StrivoServiceImpl implements StrivoService {

    private final VarianteProductoRepository varianteRepository;
    private final StockStrivoRepository stockRepository;
    private final MovimientoStrivoRepository movimientoRepository;
    private final VentaStrivoRepository ventaRepository;
    private final ClienteRepository clienteRepository;
    private final EmpleadoRepository empleadoRepository;
    private final UsuarioRepository usuarioRepository;
    private final ArchivoService archivoService;
    private final EntityManager entityManager;
    private final Clock clock;

    // ------------------------------------------------------------------ stock

    @Override
    @Transactional(readOnly = true)
    public List<Strivo.Existencia> existencias(String texto, boolean soloBajoMinimo) {
        List<VarianteProducto> variantes = varianteRepository.variantesStrivoPorUnidad();
        Map<Integer, int[]> stock = new HashMap<>();
        if (!variantes.isEmpty()) {
            for (Object[] f : stockRepository.stockDe(variantes.stream().map(VarianteProducto::getIdVariante).toList())) {
                stock.put((Integer) f[0], new int[]{(Integer) f[1], (Integer) f[2]});
            }
        }
        // cada palabra se busca por separado: "exclusiva roj" encuentra "1ra Exclusiva · L · Rojo"
        List<String> palabras = texto == null || texto.isBlank() ? List.of()
                : List.of(texto.trim().toLowerCase(Locale.ROOT).split("\\s+"));
        return variantes.stream()
                .map(v -> existencia(v, stock.get(v.getIdVariante())))
                .filter(e -> {
                    String todo = (e.producto() + " " + e.coleccion() + " " + e.talla() + " " + e.color() + " " + e.codigo())
                            .toLowerCase(Locale.ROOT);
                    return palabras.stream().allMatch(todo::contains);
                })
                .filter(e -> !soloBajoMinimo || e.bajo())
                .toList();
    }

    @Override
    public void ingresar(Integer idVariante, int cantidad, String motivo, Integer idUsuario) {
        VarianteProducto v = strivoPorUnidad(idVariante);
        if (cantidad <= 0) {
            throw new ReglaDeNegocioException("La cantidad a ingresar debe ser mayor a cero");
        }
        mover(v, MovimientoStrivo.ENTRADA, cantidad, StringUtils.hasText(motivo) ? motivo.trim() : "Ingreso de prendas",
                null, idUsuario);
    }

    @Override
    public void retirar(Integer idVariante, int cantidad, String motivo, Integer idUsuario) {
        VarianteProducto v = strivoPorUnidad(idVariante);
        if (cantidad <= 0) {
            throw new ReglaDeNegocioException("La cantidad a retirar debe ser mayor a cero");
        }
        if (!StringUtils.hasText(motivo)) {
            throw new ReglaDeNegocioException("Escribe el motivo de la salida (muestra, merma, regalo…)");
        }
        exigirStock(v, cantidad);
        mover(v, MovimientoStrivo.SALIDA, cantidad, motivo.trim(), null, idUsuario);
    }

    @Override
    public void fijarMinimo(Integer idVariante, int minimo) {
        strivoPorUnidad(idVariante);
        if (minimo < 0) {
            throw new ReglaDeNegocioException("El stock mínimo no puede ser negativo");
        }
        StockStrivo s = stockRepository.findById(idVariante)
                .orElseGet(() -> StockStrivo.builder().idVariante(idVariante).build());
        s.setStockMinimo(minimo);
        stockRepository.saveAndFlush(s);
    }

    @Override
    @Transactional(readOnly = true)
    public List<Strivo.Movimiento> movimientos(Integer idVariante) {
        return movimientoRepository.findByVariante_IdVarianteOrderByFechaDescIdMovimientoDesc(idVariante).stream()
                .map(m -> new Strivo.Movimiento(m.getIdMovimiento(), m.getFecha(), m.getTipo(), m.getCantidad(), m.getMotivo(),
                        m.getVenta() == null ? null : m.getVenta().getNroVenta(),
                        m.getUsuario() == null ? null : m.getUsuario().getNombre()))
                .toList();
    }

    // ------------------------------------------------------------------ ventas

    @Override
    public Strivo.Venta vender(Strivo.VentaRequest r, Archivos.Subido comprobante, Integer idEmpleadoVendedor, Integer idUsuario) {
        boolean qr = "QR".equals(r.metodoPago());
        String nroQr = qr && StringUtils.hasText(r.nroComprobanteQr()) ? r.nroComprobanteQr().trim() : null;
        if (qr && nroQr == null) {
            throw new ReglaDeNegocioException("Para pagos por QR el número de comprobante es obligatorio");
        }
        Set<Integer> vistas = new HashSet<>();
        for (Strivo.LineaVenta l : r.lineas()) {
            if (!vistas.add(l.idVariante())) {
                throw new ReglaDeNegocioException("La misma prenda (talla y color) aparece dos veces: junta las cantidades en una línea");
            }
        }
        Empleado vendedor = empleadoRepository.findById(idEmpleadoVendedor)
                .orElseThrow(() -> new RecursoNoEncontradoException("Empleado no encontrado: " + idEmpleadoVendedor));
        Cliente cliente = r.idCliente() == null ? null : clienteRepository.findById(r.idCliente())
                .orElseThrow(() -> new RecursoNoEncontradoException("Cliente no encontrado: " + r.idCliente()));

        LocalDate hoy = LocalDate.now(clock);
        String prefijo = "VTA-" + hoy.getYear() + "-";
        VentaStrivo venta = VentaStrivo.builder()
                .nroVenta(prefijo + String.format("%04d", ventaRepository.ultimoCorrelativo(prefijo + "%") + 1))
                .cliente(cliente)
                .vendedor(vendedor)
                .metodoPago(r.metodoPago())
                .nroComprobanteQr(nroQr)
                .detalle(StringUtils.hasText(r.detalle()) ? r.detalle().trim() : null)
                .total(BigDecimal.ZERO)
                .build();

        BigDecimal total = BigDecimal.ZERO;
        for (Strivo.LineaVenta l : r.lineas()) {
            VarianteProducto v = strivoPorUnidad(l.idVariante());
            exigirStock(v, l.cantidad());
            BigDecimal precio = v.getProducto().getPrecioBase().add(v.getSobreprecio());
            venta.getLineas().add(VentaStrivoDetalle.builder().venta(venta).variante(v)
                    .cantidad(l.cantidad()).precioUnitario(precio).build());
            total = total.add(precio.multiply(BigDecimal.valueOf(l.cantidad())));
        }
        venta.setTotal(total);
        if (comprobante != null && !comprobante.vacio()) {
            Integer idArchivo = archivoService.guardarImagen(comprobante, "ventas-strivo", idUsuario);
            venta.setArchivoComprobante(entityManager.getReference(Archivo.class, idArchivo));
        }
        ventaRepository.saveAndFlush(venta);
        for (VentaStrivoDetalle d : venta.getLineas()) {
            mover(d.getVariante(), MovimientoStrivo.SALIDA, d.getCantidad(), "Venta " + venta.getNroVenta(), venta, idUsuario);
        }
        entityManager.refresh(venta);
        return toVenta(venta);
    }

    @Override
    public Strivo.Venta anular(Integer idVenta, String motivo, Integer idUsuario) {
        VentaStrivo venta = obtener(idVenta);
        if (VentaStrivo.ANULADA.equals(venta.getEstado())) {
            throw new ReglaDeNegocioException("La venta " + venta.getNroVenta() + " ya estaba anulada");
        }
        if (!StringUtils.hasText(motivo)) {
            throw new ReglaDeNegocioException("Escribe el motivo de la anulación");
        }
        venta.setEstado(VentaStrivo.ANULADA);
        venta.setMotivoAnulacion(motivo.trim());
        venta.setFechaAnulacion(OffsetDateTime.now(clock));
        ventaRepository.saveAndFlush(venta);
        for (VentaStrivoDetalle d : venta.getLineas()) {
            mover(d.getVariante(), MovimientoStrivo.ENTRADA, d.getCantidad(), "Anulación de la venta " + venta.getNroVenta(),
                    venta, idUsuario);
        }
        return toVenta(venta);
    }

    @Override
    @Transactional(readOnly = true)
    public Strivo.Venta buscar(Integer idVenta) {
        return toVenta(obtener(idVenta));
    }

    @Override
    @Transactional(readOnly = true)
    public List<Strivo.Venta> ventas(LocalDate desde, LocalDate hasta) {
        ZoneId zona = clock.getZone();
        return ventaRepository.findByFechaVentaBetweenOrderByFechaVentaDesc(
                        desde.atStartOfDay(zona).toOffsetDateTime(), hasta.plusDays(1).atStartOfDay(zona).toOffsetDateTime())
                .stream().map(this::toVenta).toList();
    }

    @Override
    @Transactional(readOnly = true)
    public Archivos.Contenido comprobante(Integer idVenta) {
        VentaStrivo v = obtener(idVenta);
        if (v.getArchivoComprobante() == null) {
            throw new RecursoNoEncontradoException("La venta " + v.getNroVenta() + " no tiene imagen de comprobante");
        }
        return archivoService.leer(v.getArchivoComprobante().getIdArchivo());
    }

    // ------------------------------------------------------------------

    private VarianteProducto strivoPorUnidad(Integer idVariante) {
        VarianteProducto v = varianteRepository.findById(idVariante)
                .orElseThrow(() -> new RecursoNoEncontradoException("Prenda no encontrada: " + idVariante));
        if (!v.getProducto().esStrivoPorUnidad()) {
            throw new ReglaDeNegocioException("«" + v.getProducto().getNombre() + "» no es una prenda STRIVO que se venda por unidad");
        }
        if (!Boolean.TRUE.equals(v.getHabilitado()) || !Boolean.TRUE.equals(v.getProducto().getHabilitado())) {
            throw new ReglaDeNegocioException("La prenda " + nombre(v) + " no está disponible");
        }
        return v;
    }

    private void exigirStock(VarianteProducto v, int cantidad) {
        int hay = stockRepository.cantidadDe(v.getIdVariante()).orElse(0);
        if (hay < cantidad) {
            throw new ReglaDeNegocioException("No hay stock suficiente de " + nombre(v) + ": hay " + hay + " y se piden " + cantidad);
        }
    }

    private void mover(VarianteProducto v, String tipo, int cantidad, String motivo, VentaStrivo venta, Integer idUsuario) {
        movimientoRepository.saveAndFlush(MovimientoStrivo.builder()
                .variante(v).tipo(tipo).cantidad(cantidad).motivo(motivo).venta(venta)
                .usuario(idUsuario == null ? null : usuarioRepository.getReferenceById(idUsuario))
                .build());
    }

    private VentaStrivo obtener(Integer idVenta) {
        return ventaRepository.findById(idVenta)
                .orElseThrow(() -> new RecursoNoEncontradoException("Venta no encontrada: " + idVenta));
    }

    private static String nombre(VarianteProducto v) {
        return v.getProducto().getNombre() + " " + v.getTalla() + " / " + v.getColorBase();
    }

    private Strivo.Existencia existencia(VarianteProducto v, int[] s) {
        Producto p = v.getProducto();
        return new Strivo.Existencia(v.getIdVariante(), p.getIdProducto(), p.getCodigo(), p.getNombre(), p.getColeccion(),
                v.getTalla(), v.getColorBase(), p.getPrecioBase().add(v.getSobreprecio()),
                s == null ? 0 : s[0], s == null ? 0 : s[1]);
    }

    private Strivo.Venta toVenta(VentaStrivo v) {
        List<Strivo.LineaVendida> lineas = v.getLineas().stream().map(d -> new Strivo.LineaVendida(
                d.getVariante().getProducto().getNombre(), d.getVariante().getTalla(), d.getVariante().getColorBase(),
                d.getCantidad(), d.getPrecioUnitario(),
                d.getSubtotal() != null ? d.getSubtotal() : d.getPrecioUnitario().multiply(BigDecimal.valueOf(d.getCantidad()))))
                .toList();
        return new Strivo.Venta(v.getIdVenta(), v.getNroVenta(), v.getFechaVenta(),
                v.getCliente() == null ? "Venta de mostrador" : v.getCliente().getNombre(),
                v.getVendedor().getUsuario().getNombre(), v.getTotal(), v.getMetodoPago(), v.getNroComprobanteQr(),
                v.getArchivoComprobante() == null ? null : v.getArchivoComprobante().getIdArchivo(),
                v.getDetalle(), v.getEstado(), v.getMotivoAnulacion(), lineas);
    }
}
