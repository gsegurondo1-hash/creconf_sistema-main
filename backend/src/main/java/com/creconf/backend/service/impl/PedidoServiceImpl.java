package com.creconf.backend.service.impl;

import com.creconf.backend.dto.*;
import com.creconf.backend.entity.*;
import com.creconf.backend.exception.DuplicadoException;
import com.creconf.backend.exception.RecursoNoEncontradoException;
import com.creconf.backend.exception.ReglaDeNegocioException;
import com.creconf.backend.repository.ClienteRepository;
import com.creconf.backend.repository.EmpleadoRepository;
import com.creconf.backend.repository.PagoRepository;
import com.creconf.backend.repository.PedidoRepository;
import com.creconf.backend.repository.UsuarioRepository;
import com.creconf.backend.seguridad.Roles;
import com.creconf.backend.service.BitacoraService;
import com.creconf.backend.service.NotificacionService;
import com.creconf.backend.service.PedidoService;
import lombok.RequiredArgsConstructor;
import jakarta.persistence.criteria.Predicate;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import org.springframework.validation.annotation.Validated;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.LocalDate;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
@Validated
@RequiredArgsConstructor
@Transactional
public class PedidoServiceImpl implements PedidoService {

    /** Areas cuyos empleados pueden figurar como asesor de un pedido. */
    private static final Set<String> AREAS_ASESOR = Set.of(Areas.VENTAS, Areas.GERENCIA);

    private final PedidoRepository pedidoRepository;
    private final ClienteRepository clienteRepository;
    private final EmpleadoRepository empleadoRepository;
    private final CatalogoPrecios catalogo;
    private final PagoRepository pagoRepository;
    private final UsuarioRepository usuarioRepository;
    private final NotificacionService notificaciones;
    private final BitacoraService bitacoraService;
    private final Clock clock;

    // ------------------------------------------------------------------
    // Registro
    // ------------------------------------------------------------------

    @Override
    public PedidoResponse registrar(PedidoRequest request) {
        return registrar(request, null);
    }

    @Override
    public PedidoResponse registrar(PedidoRequest request, Integer idUsuario) {
        String nroHoja = resolverNroHoja(request.nroHoja());
        Cliente cliente = obtenerClienteActivo(request.idCliente());
        Empleado asesor = obtenerAsesorActivo(request.idAsesor());

        Pedido pedido = Pedido.builder()
                .nroHoja(nroHoja)
                .cliente(cliente)
                .asesor(asesor)
                .linea(request.linea())
                .fechaEntregaEstimada(request.fechaEntregaEstimada())
                .observaciones(texto(request.observaciones()))
                .build();
        List<String> bajoCatalogo = cargarLineas(pedido, request.detalles(), request.motivoPrecio(), idUsuario);

        // saveAndFlush: fuerza el INSERT ya, para que Hibernate relea las
        // columnas que calcula la BD (saldo, estado_pago, subtotales...).
        Pedido guardado = pedidoRepository.saveAndFlush(pedido);
        registrarPrecioBajoCatalogo(guardado, bajoCatalogo, idUsuario);
        return toResponse(guardado);
    }

    /**
     * Agrega las lineas al pedido y calcula total y prendas. V28: si alguna linea se cobra por debajo
     * del catalogo hace falta el motivo, y solo el Administrador puede poner precio 0. Devuelve las
     * lineas bajo catalogo (vacia si no hay) para dejarlas en la bitacora.
     */
    private List<String> cargarLineas(Pedido pedido, List<DetallePedidoRequest> lineas, String motivo,
                                      Integer idUsuario) {
        Map<Integer, VarianteProducto> variantes = catalogo.cargarVariantes(lineas);
        boolean admin = esAdministrador(idUsuario);
        BigDecimal total = BigDecimal.ZERO;
        int prendas = 0;
        List<String> bajoCatalogo = new ArrayList<>();

        for (DetallePedidoRequest lineaReq : lineas) {
            VarianteProducto variante = variantes.get(lineaReq.idVariante());
            BigDecimal precio = catalogo.precioDeLinea(lineaReq, variante);
            BigDecimal deCatalogo = catalogo.precioDeCatalogo(variante);
            if (precio.signum() == 0 && !admin) {
                throw new ReglaDeNegocioException("Solo el Administrador puede registrar prendas sin costo ("
                        + CatalogoPrecios.describir(variante) + ")");
            }
            if (precio.compareTo(deCatalogo) < 0) {
                bajoCatalogo.add(CatalogoPrecios.describir(variante) + ": " + precio + " Bs (catálogo " + deCatalogo + " Bs)");
            }

            DetallePedido detalle = DetallePedido.builder()
                    .variante(variante)
                    .cantidad(lineaReq.cantidad())
                    .precioUnitario(precio)
                    .build();
            agregarPersonalizaciones(detalle, lineaReq, variante);
            pedido.agregarDetalle(detalle);

            total = total.add(precio.multiply(BigDecimal.valueOf(lineaReq.cantidad())));
            prendas += lineaReq.cantidad();
        }

        String motivoPrecio = texto(motivo);
        if (!bajoCatalogo.isEmpty() && motivoPrecio == null) {
            throw new ReglaDeNegocioException("Cobras menos que el catálogo en " + String.join("; ", bajoCatalogo)
                    + ". Escribe el motivo del precio (descuento acordado, alianza, cortesía…).");
        }
        pedido.setTotalPedido(total.setScale(2, RoundingMode.HALF_UP));
        pedido.setPrendasAEntregar(prendas);
        pedido.setMotivoPrecio(bajoCatalogo.isEmpty() ? null : motivoPrecio);
        return bajoCatalogo;
    }

    /** V28: un precio bajo catalogo queda en la bitacora con quien lo puso y por que. */
    private void registrarPrecioBajoCatalogo(Pedido pedido, List<String> bajoCatalogo, Integer idUsuario) {
        if (bajoCatalogo.isEmpty()) {
            return;
        }
        Map<String, Object> datos = new LinkedHashMap<>();
        datos.put("evento", "Precio por debajo del catálogo");
        datos.put("pedido", pedido.getNroHoja());
        datos.put("lineas", bajoCatalogo);
        datos.put("motivo", pedido.getMotivoPrecio());
        bitacoraService.registrar(idUsuario, "pedido", pedido.getIdPedido(), "ALERTA", null, datos);
    }

    private boolean esAdministrador(Integer idUsuario) {
        return idUsuario != null && usuarioRepository.findById(idUsuario)
                .map(u -> Roles.ADMINISTRADOR.equals(Roles.desdeNombreBd(u.getRol().getNombre())))
                .orElse(false);
    }

    private static String texto(String valor) {
        return StringUtils.hasText(valor) ? valor.trim() : null;
    }

    // ------------------------------------------------------------------
    // V28: prospectos
    // ------------------------------------------------------------------

    @Override
    public PedidoResponse registrarProspecto(Prospectos.Nuevo datos, Integer idUsuario) {
        if (datos.idCliente() == null) {
            throw new ReglaDeNegocioException("Elige el cliente del prospecto");
        }
        String prefijo = "PRO-" + LocalDate.now(clock).getYear() + "-";
        String codigo = prefijo + String.format("%04d", pedidoRepository.ultimoCorrelativoProspecto(prefijo + "%") + 1);
        Pedido prospecto = Pedido.builder()
                .nroHoja(codigo)
                .nroProspecto(codigo)
                .confirmado(false)
                .cliente(obtenerClienteActivo(datos.idCliente()))
                .asesor(obtenerAsesorActivo(datos.idAsesor()))
                .linea(datos.linea())
                .fechaEntregaEstimada(datos.fechaTentativa())
                .observaciones(texto(datos.descripcion()))
                .prendasAEntregar(0)
                .build();
        return toResponse(pedidoRepository.saveAndFlush(prospecto));
    }

    @Override
    public PedidoResponse confirmarProspecto(Integer idPedido, Prospectos.Confirmar datos, Integer idUsuario) {
        Pedido pedido = obtenerConDetalles(idPedido);
        if (!pedido.esProspecto()) {
            throw new ReglaDeNegocioException("El pedido " + pedido.getNroHoja() + " ya está confirmado");
        }
        if (pedido.getEstadoPedido() != EstadoPedido.DISENO_APROBADO) {
            throw new ReglaDeNegocioException("El prospecto " + pedido.getNroHoja() + " se confirma cuando el cliente "
                    + "aprueba el diseño (hoy está '" + pedido.getEstadoPedido().getValorBd() + "')");
        }
        if (datos.fechaEntrega().isBefore(LocalDate.now(clock))) {
            throw new ReglaDeNegocioException("La fecha de entrega no puede ser anterior a hoy");
        }
        pedido.setLinea(datos.linea());
        pedido.setFechaEntregaEstimada(datos.fechaEntrega());
        if (texto(datos.observaciones()) != null) {
            pedido.setObservaciones(texto(datos.observaciones()));
        }
        pedido.getDetalles().clear();
        List<String> bajoCatalogo = cargarLineas(pedido, datos.detalles(), datos.motivoPrecio(), idUsuario);

        BigDecimal enVerificacion = pagoRepository.sumarPorPedidoYEstado(idPedido, EstadoConfirmacionPago.PENDIENTE);
        BigDecimal yaPagado = pedido.getMontoAnticipo().add(enVerificacion);
        if (pedido.getTotalPedido().compareTo(yaPagado) < 0) {
            throw new ReglaDeNegocioException("El total del pedido (" + pedido.getTotalPedido() + " Bs) es menor que lo "
                    + "que el cliente ya pagó (" + yaPagado + " Bs). Revisa las prendas o los precios.");
        }

        String prefijo = "PED-" + LocalDate.now(clock).getYear() + "-";
        pedido.setNroHoja(prefijo + String.format("%04d", pedidoRepository.ultimoCorrelativo(prefijo + "%") + 1));
        pedido.setConfirmado(true);
        pedidoRepository.saveAndFlush(pedido);
        registrarPrecioBajoCatalogo(pedido, bajoCatalogo, idUsuario);
        bitacoraService.registrar(idUsuario, "pedido", pedido.getIdPedido(), "ALERTA", null,
                Map.of("evento", "Prospecto confirmado como pedido", "prospecto", pedido.getNroProspecto(),
                        "pedido", pedido.getNroHoja(), "total", pedido.getTotalPedido()));
        // El paso manual del flujo (Diseño Aprobado -> Coordinando Lista): avisa a los coordinadores.
        return cambiarEstado(idPedido, EstadoPedido.COORDINANDO_LISTA);
    }

    @Override
    public PedidoResponse descartarProspecto(Integer idPedido, String motivo, Integer idUsuario) {
        Pedido pedido = obtenerConDetalles(idPedido);
        if (!pedido.esProspecto()) {
            throw new ReglaDeNegocioException("El pedido " + pedido.getNroHoja() + " ya está confirmado: "
                    + "se cancela como pedido, no se descarta");
        }
        if (pedido.getEstadoPedido() == EstadoPedido.CANCELADO) {
            throw new ReglaDeNegocioException("El prospecto " + pedido.getNroHoja() + " ya estaba descartado");
        }
        String nota = "Descartado: " + motivo.trim();
        pedido.setObservaciones(pedido.getObservaciones() == null ? nota
                : pedido.getObservaciones() + System.lineSeparator() + nota);
        PedidoResponse r = cambiarEstado(idPedido, EstadoPedido.CANCELADO);
        bitacoraService.registrar(idUsuario, "pedido", idPedido, "ALERTA", null,
                Map.of("evento", "Prospecto descartado", "prospecto", pedido.getNroHoja(), "motivo", motivo.trim(),
                        "anticipos", pedido.getMontoAnticipo()));
        return r;
    }

    @Override
    @Transactional(readOnly = true)
    public Page<PedidoResumenResponse> prospectos(boolean incluirDescartados, Pageable pageable) {
        Specification<Pedido> filtro = (raiz, consulta, cb) -> incluirDescartados
                ? cb.isFalse(raiz.get("confirmado"))
                : cb.and(cb.isFalse(raiz.get("confirmado")), cb.notEqual(raiz.get("estadoPedido"), EstadoPedido.CANCELADO));
        return pedidoRepository.findAll(filtro, PageRequest.of(pageable.getPageNumber(), pageable.getPageSize(),
                Sort.by(Sort.Direction.DESC, "fechaIngreso"))).map(this::toResumen);
    }

    private String resolverNroHoja(String solicitado) {
        if (StringUtils.hasText(solicitado)) {
            String nro = solicitado.trim().toUpperCase(Locale.ROOT);
            if (pedidoRepository.existsByNroHoja(nro)) {
                throw new DuplicadoException("Ya existe un pedido con la hoja " + nro);
            }
            return nro;
        }
        // Si dos asesores registran a la vez y chocan en el mismo numero,
        // el UNIQUE de nro_hoja lo rechaza y basta con reintentar.
        String prefijo = "PED-" + LocalDate.now(clock).getYear() + "-";
        int siguiente = pedidoRepository.ultimoCorrelativo(prefijo + "%") + 1;
        return prefijo + String.format("%04d", siguiente);
    }

    private Cliente obtenerClienteActivo(Integer idCliente) {
        Cliente cliente = clienteRepository.findById(idCliente)
                .orElseThrow(() -> new RecursoNoEncontradoException("Cliente no encontrado: " + idCliente));
        if (!Boolean.TRUE.equals(cliente.getHabilitado())) {
            throw new ReglaDeNegocioException("El cliente " + cliente.getNombre() + " esta deshabilitado");
        }
        return cliente;
    }

    private Empleado obtenerAsesorActivo(Integer idEmpleado) {
        Empleado asesor = empleadoRepository.findById(idEmpleado)
                .orElseThrow(() -> new RecursoNoEncontradoException("Empleado no encontrado: " + idEmpleado));
        if (!Boolean.TRUE.equals(asesor.getHabilitado())) {
            throw new ReglaDeNegocioException("El empleado " + idEmpleado + " esta deshabilitado");
        }
        if (!AREAS_ASESOR.contains(asesor.getAreaResponsable())) {
            throw new ReglaDeNegocioException("El empleado " + idEmpleado + " es del area '"
                    + asesor.getAreaResponsable() + "' y no puede ser asesor de un pedido");
        }
        return asesor;
    }

    private void agregarPersonalizaciones(DetallePedido detalle, DetallePedidoRequest linea, VarianteProducto variante) {
        List<DetallePedidoItemRequest> items = linea.items();
        if (items == null || items.isEmpty()) {
            return;
        }
        if (items.size() > linea.cantidad()) {
            throw new ReglaDeNegocioException("La linea " + CatalogoPrecios.describir(variante) + " tiene " + items.size()
                    + " personalizaciones pero solo " + linea.cantidad() + " prendas");
        }
        Set<Integer> dorsales = new HashSet<>();
        for (DetallePedidoItemRequest it : items) {
            if (it.numeroDorsal() != null && !dorsales.add(it.numeroDorsal())) {
                throw new ReglaDeNegocioException("El dorsal " + it.numeroDorsal()
                        + " esta repetido en la linea " + CatalogoPrecios.describir(variante));
            }
            detalle.agregarItem(DetallePedidoItem.builder()
                    .numeroDorsal(it.numeroDorsal())
                    .nombrePersonalizado(StringUtils.hasText(it.nombrePersonalizado()) ? it.nombrePersonalizado().trim() : null)
                    .observacion(it.observacion())
                    .build());
        }
    }

    // ------------------------------------------------------------------
    // Consultas
    // ------------------------------------------------------------------

    @Override
    @Transactional(readOnly = true)
    public PedidoResponse buscarPorId(Integer idPedido) {
        return toResponse(obtenerConDetalles(idPedido));
    }

    @Override
    @Transactional(readOnly = true)
    public PedidoResponse buscarPorNroHoja(String nroHoja) {
        String nro = nroHoja.trim().toUpperCase(Locale.ROOT);
        return toResponse(pedidoRepository.findConDetallesByNroHoja(nro)
                .orElseThrow(() -> new RecursoNoEncontradoException("No existe el pedido con hoja " + nro)));
    }

    @Override
    @Transactional(readOnly = true)
    public Page<PedidoResumenResponse> listar(Pageable pageable) {
        return pedidoRepository.findAllByOrderByFechaIngresoDesc(pageable).map(this::toResumen);
    }

    @Override
    @Transactional(readOnly = true)
    public Page<PedidoResumenResponse> buscar(EstadoPedido estado, Integer idCliente, boolean soloAtrasados,
                                              Pageable pageable) {
        Specification<Pedido> filtro = (raiz, consulta, cb) -> {
            List<Predicate> condiciones = new ArrayList<>();
            condiciones.add(cb.isTrue(raiz.get("confirmado"))); // V28: los prospectos van aparte
            if (estado != null) {
                condiciones.add(cb.equal(raiz.get("estadoPedido"), estado));
            }
            if (idCliente != null) {
                condiciones.add(cb.equal(raiz.get("cliente").get("idCliente"), idCliente));
            }
            if (soloAtrasados) { // misma regla que estaAtrasado()
                condiciones.add(cb.lessThan(raiz.get("fechaEntregaEstimada"), LocalDate.now(clock)));
                condiciones.add(cb.not(raiz.get("estadoPedido").in(EstadoPedido.ENTREGADO, EstadoPedido.CANCELADO)));
            }
            return cb.and(condiciones.toArray(Predicate[]::new));
        };
        Pageable masRecientePrimero = PageRequest.of(pageable.getPageNumber(), pageable.getPageSize(),
                Sort.by(Sort.Direction.DESC, "fechaIngreso"));
        return pedidoRepository.findAll(filtro, masRecientePrimero).map(this::toResumen);
    }

    @Override
    @Transactional(readOnly = true)
    public Page<PedidoResumenResponse> listarPorEstado(EstadoPedido estado, Pageable pageable) {
        return pedidoRepository.findByEstadoPedidoOrderByFechaIngresoDesc(estado, pageable).map(this::toResumen);
    }

    @Override
    @Transactional(readOnly = true)
    public Page<PedidoResumenResponse> listarPorCliente(Integer idCliente, Pageable pageable) {
        return pedidoRepository.findByCliente_IdClienteOrderByFechaIngresoDesc(idCliente, pageable).map(this::toResumen);
    }

    @Override
    @Transactional(readOnly = true)
    public Page<PedidoResumenResponse> listarPorAsesor(Integer idAsesor, Pageable pageable) {
        return pedidoRepository.findByAsesor_IdEmpleadoOrderByFechaIngresoDesc(idAsesor, pageable).map(this::toResumen);
    }

    // ------------------------------------------------------------------
    // Cambios de estado / fecha
    // ------------------------------------------------------------------

    @Override
    public PedidoResponse cambiarEstado(Integer idPedido, EstadoPedido nuevoEstado) {
        Pedido pedido = obtenerConDetalles(idPedido);
        EstadoPedido actual = pedido.getEstadoPedido();

        if (actual == nuevoEstado) {
            return toResponse(pedido);
        }
        if (!actual.puedePasarManualmenteA(nuevoEstado)) {
            throw new ReglaDeNegocioException("El pedido " + pedido.getNroHoja() + " no se puede pasar de '"
                    + actual.getValorBd() + "' a '" + nuevoEstado.getValorBd() + "' a mano; a ese estado se llega "
                    + nuevoEstado.comoSeLlega());
        }
        if (nuevoEstado == EstadoPedido.COORDINANDO_LISTA && pedido.esProspecto()) {
            throw new ReglaDeNegocioException("El prospecto " + pedido.getNroHoja() + " aún no es un pedido: "
                    + "confírmalo con sus prendas y la fecha de entrega («Confirmar pedido»)");
        }
        if (nuevoEstado == EstadoPedido.CANCELADO) {
            BigDecimal enVerificacion = pagoRepository.sumarPorPedidoYEstado(idPedido, EstadoConfirmacionPago.PENDIENTE);
            if (enVerificacion.signum() > 0) {
                throw new ReglaDeNegocioException("El pedido " + pedido.getNroHoja() + " tiene " + enVerificacion
                        + " Bs en pagos QR sin revisar; verificalos o rechazalos antes de cancelar");
            }
        }

        pedido.setEstadoPedido(nuevoEstado);
        PedidoResponse r = toResponse(pedidoRepository.saveAndFlush(pedido));
        if (nuevoEstado == EstadoPedido.COORDINANDO_LISTA) {
            // V22: aviso a los coordinadores de listas en su campana
            for (Integer idCoordinador : usuarioRepository.idsActivosDelRol("Coordinador de listas")) {
                notificaciones.notificar(idCoordinador, NotificacionService.LISTA_POR_CARGAR,
                        "Lista por cargar · " + pedido.getNroHoja(),
                        pedido.getCliente().getNombre() + ": " + pedido.getPrendasAEntregar() + " prendas, entrega el "
                                + pedido.getFechaEntregaEstimada().format(java.time.format.DateTimeFormatter.ofPattern("dd/MM/yyyy"))
                                + ". Carga la lista confirmada para que pase a producción.",
                        "listas");
            }
        }
        return r;
    }

    @Override
    public PedidoResponse reprogramarEntrega(Integer idPedido, LocalDate nuevaFecha) {
        Pedido pedido = obtenerConDetalles(idPedido);
        if (pedido.getEstadoPedido().esFinal()) {
            throw new ReglaDeNegocioException("El pedido " + pedido.getNroHoja() + " ya esta '"
                    + pedido.getEstadoPedido().getValorBd() + "' y no se puede reprogramar");
        }
        if (nuevaFecha.isBefore(LocalDate.now(clock))) {
            throw new ReglaDeNegocioException("La nueva fecha de entrega no puede ser anterior a hoy");
        }
        pedido.setFechaEntregaEstimada(nuevaFecha);
        return toResponse(pedidoRepository.saveAndFlush(pedido));
    }

    // ------------------------------------------------------------------
    // Utilitarios
    // ------------------------------------------------------------------

    private Pedido obtenerConDetalles(Integer idPedido) {
        return pedidoRepository.findConDetallesByIdPedido(idPedido)
                .orElseThrow(() -> new RecursoNoEncontradoException("Pedido no encontrado: " + idPedido));
    }

    private boolean estaAtrasado(Pedido p) {
        return !p.esProspecto() && !p.getEstadoPedido().esFinal()
                && p.getFechaEntregaEstimada().isBefore(LocalDate.now(clock));
    }

    private PedidoResumenResponse toResumen(Pedido p) {
        return new PedidoResumenResponse(
                p.getIdPedido(), p.getNroHoja(),
                p.getCliente().getIdCliente(), p.getCliente().getNombre(),
                p.getAsesor().getIdEmpleado(), p.getAsesor().getUsuario().getNombre(),
                p.getLinea(), p.getFechaIngreso(), p.getFechaEntregaEstimada(),
                p.getTotalPedido(), p.getMontoAnticipo(), p.getSaldoPendiente(),
                p.getEstadoPago(), p.getEstadoPedido(), p.getPrendasAEntregar(),
                estaAtrasado(p), !p.esProspecto());
    }

    private PedidoResponse toResponse(Pedido p) {
        List<DetallePedidoResponse> detalles = p.getDetalles().stream().map(d -> {
            VarianteProducto v = d.getVariante();
            List<DetallePedidoItemResponse> items = d.getItems().stream()
                    .map(i -> new DetallePedidoItemResponse(i.getIdItem(), i.getNumeroDorsal(),
                            i.getNombrePersonalizado(), i.getObservacion()))
                    .toList();
            return new DetallePedidoResponse(
                    d.getIdDetallePedido(), v.getIdVariante(), v.getProducto().getIdProducto(),
                    v.getProducto().getNombre(), v.getTalla(), v.getColorBase(),
                    d.getCantidad(), d.getPrecioUnitario(), d.getSubtotal(), items);
        }).toList();

        return new PedidoResponse(
                p.getIdPedido(), p.getNroHoja(),
                p.getCliente().getIdCliente(), p.getCliente().getNombre(),
                p.getAsesor().getIdEmpleado(), p.getAsesor().getUsuario().getNombre(),
                p.getLinea(), p.getFechaIngreso(), p.getFechaEntregaEstimada(),
                p.getTotalPedido(), p.getMontoAnticipo(), p.getSaldoPendiente(), p.getPorcentajePagado(),
                p.getMoneda(), p.getEstadoPago(), p.getEstadoPedido(), p.getFechaUltimoEstado(),
                p.getPrendasAEntregar(), p.getObservaciones(), estaAtrasado(p), detalles,
                !p.esProspecto(), p.getFechaConfirmacion(), p.getMotivoPrecio(), p.getNroProspecto());
    }
}
