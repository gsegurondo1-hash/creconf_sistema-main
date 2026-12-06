package com.creconf.backend.service.impl;

import com.creconf.backend.config.TiempoConfig;
import com.creconf.backend.dto.DespachoResponse;
import com.creconf.backend.dto.Despachos;
import com.creconf.backend.dto.Listas;
import com.creconf.backend.dto.ProgramarDespachoRequest;
import com.creconf.backend.entity.*;
import com.creconf.backend.exception.DuplicadoException;
import com.creconf.backend.exception.RecursoNoEncontradoException;
import com.creconf.backend.exception.ReglaDeNegocioException;
import com.creconf.backend.repository.DespachoAgendaRepository;
import com.creconf.backend.repository.PedidoRepository;
import com.creconf.backend.repository.ReposicionRepository;
import com.creconf.backend.repository.UsuarioRepository;
import com.creconf.backend.service.DespachoService;
import com.creconf.backend.service.ListaConfirmadaService;
import jakarta.persistence.EntityManager;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import java.time.Clock;
import java.time.Duration;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.temporal.ChronoUnit;
import java.util.*;
import java.util.function.Predicate;

import static com.creconf.backend.service.impl.ReglasComunes.limpiar;

@Service
@Validated
@RequiredArgsConstructor
@Transactional
public class DespachoServiceImpl implements DespachoService {

    private static final String DIRECCION_ALMACEN = "Retiro en almacén CRECONF";
    private static final EnumSet<EstadoDespacho> NO_ENTREGADOS =
            EnumSet.of(EstadoDespacho.PROGRAMADO, EstadoDespacho.EN_TRANSITO, EstadoDespacho.OBSERVADO);
    /** La vista "Entregados" muestra los ultimos 60 dias. */
    private static final int DIAS_ENTREGADOS = 60;

    private final DespachoAgendaRepository despachoRepository;
    private final PedidoRepository pedidoRepository;
    private final UsuarioRepository usuarioRepository;
    private final ReposicionRepository reposicionRepository;
    private final ListaConfirmadaService listaService;
    private final ConstanciaEntregaPdf constanciaPdf;
    private final EntityManager entityManager;
    private final Clock clock;

    @Override
    public DespachoResponse programar(ProgramarDespachoRequest r) {
        Pedido pedido = pedidoRepository.findById(r.idPedido())
                .orElseThrow(() -> new RecursoNoEncontradoException("Pedido no encontrado: " + r.idPedido()));
        if (pedido.getEstadoPedido() != EstadoPedido.LISTO_PARA_DESPACHO) {
            throw new ReglaDeNegocioException("El pedido " + pedido.getNroHoja() + " no esta listo para despacho (esta '"
                    + pedido.getEstadoPedido().getValorBd() + "')");
        }
        if (despachoRepository.existsByPedido_IdPedido(pedido.getIdPedido())) {
            throw new DuplicadoException("El pedido " + pedido.getNroHoja() + " ya tiene su entrega programada; reprogramala");
        }
        long abiertas = reposicionRepository.countByPedido_IdPedidoAndEstadoIn(pedido.getIdPedido(),
                ProduccionServiceImpl.REPOSICION_ABIERTA);
        if (abiertas > 0) {
            throw new ReglaDeNegocioException("El pedido " + pedido.getNroHoja() + " tiene " + abiertas
                    + " reposicion(es) abiertas; no sale hasta resolverlas");
        }
        String empresa = limpiar(r.empresaTransporte());
        if (r.tipoEntrega() == TipoEntrega.ENVIO_NACIONAL && empresa == null) {
            throw new ReglaDeNegocioException("Un envio nacional necesita la empresa de transporte");
        }
        String direccion = limpiar(r.direccionDestino());
        if (direccion == null) {
            if (r.tipoEntrega() != TipoEntrega.RETIRO_ALMACEN) {
                throw new ReglaDeNegocioException("Falta la direccion de entrega");
            }
            direccion = DIRECCION_ALMACEN;
        }
        Usuario usuario = usuarioRepository.findById(r.idUsuarioRegistra())
                .orElseThrow(() -> new RecursoNoEncontradoException("Usuario no encontrado: " + r.idUsuarioRegistra()));

        DespachoAgenda d = DespachoAgenda.builder()
                .pedido(pedido)
                .usuarioRegistra(usuario)
                .tipoEntrega(r.tipoEntrega())
                .empresaTransporte(empresa)
                .ciudadDestino(r.ciudadDestino().trim())
                .direccionDestino(direccion)
                .fechaProgramada(r.fechaProgramada())
                .build();
        return toResponse(despachoRepository.saveAndFlush(d)); // la BD calcula semana y dia
    }

    @Override
    public DespachoResponse reprogramar(Integer idAgenda, OffsetDateTime nuevaFecha, String motivo) {
        DespachoAgenda d = obtener(idAgenda);
        EstadoDespacho e = d.getEstadoDespacho();
        if (e != EstadoDespacho.PROGRAMADO && e != EstadoDespacho.OBSERVADO) {
            throw new ReglaDeNegocioException("Un despacho '" + e.getValorBd() + "' no se puede reprogramar");
        }
        d.setFechaProgramada(nuevaFecha);
        d.setEstadoDespacho(EstadoDespacho.PROGRAMADO);
        anotar(d, motivo == null ? null : "Reprogramado: " + motivo.trim());
        return toResponse(despachoRepository.saveAndFlush(d));
    }

    @Override
    public DespachoResponse marcarEnTransito(Despachos.Salir s) {
        DespachoAgenda d = obtener(s.idAgenda());
        if (d.getTipoEntrega() == TipoEntrega.RETIRO_ALMACEN) {
            throw new ReglaDeNegocioException("Un retiro en oficina no viaja: se confirma directamente la entrega");
        }
        if (!d.getEstadoDespacho().puedePasarA(EstadoDespacho.EN_TRANSITO)) {
            throw new ReglaDeNegocioException("Un despacho '" + d.getEstadoDespacho().getValorBd()
                    + "' no puede salir; si se observó, reprográmalo primero");
        }
        String repartidor = limpiar(s.repartidor());
        String guia = limpiar(s.nroGuia());
        if (d.getTipoEntrega() == TipoEntrega.DELIVERY_LOCAL && repartidor == null) {
            throw new ReglaDeNegocioException("Indica el repartidor que lleva el pedido " + d.getPedido().getNroHoja());
        }
        if (d.getTipoEntrega() == TipoEntrega.ENVIO_NACIONAL && guia == null) {
            throw new ReglaDeNegocioException("Anota el número de guía que dio " + d.getEmpresaTransporte());
        }
        d.setRepartidor(repartidor);
        d.setNroGuia(guia);
        d.setFechaSalida(OffsetDateTime.now(clock));
        return cambiar(d, EstadoDespacho.EN_TRANSITO);
    }

    @Override
    public DespachoResponse marcarObservado(Integer idAgenda, String motivo) {
        DespachoAgenda d = obtener(idAgenda);
        if (!d.getEstadoDespacho().puedePasarA(EstadoDespacho.OBSERVADO)) {
            throw new ReglaDeNegocioException("Un despacho '" + d.getEstadoDespacho().getValorBd()
                    + "' no puede pasar a 'Observado'");
        }
        anotar(d, "Observado: " + motivo.trim());
        return cambiar(d, EstadoDespacho.OBSERVADO);
    }

    @Override
    public DespachoResponse confirmarEntrega(Despachos.Entregar e, Integer idUsuario) {
        DespachoAgenda d = obtener(e.idAgenda());
        Pedido p = d.getPedido();
        // validar todo antes de tocar la entidad
        if (!d.getEstadoDespacho().puedePasarA(EstadoDespacho.ENTREGADO)) {
            throw new ReglaDeNegocioException("Un despacho '" + d.getEstadoDespacho().getValorBd()
                    + "' no se puede entregar" + (d.getEstadoDespacho() == EstadoDespacho.OBSERVADO ? "; reprográmalo primero" : ""));
        }
        if (p.getSaldoPendiente().signum() > 0) {
            throw new ReglaDeNegocioException("El pedido " + p.getNroHoja() + " debe " + p.getSaldoPendiente()
                    + " Bs; registra el cobro del saldo antes de entregar");
        }
        String recibe = limpiar(e.recibidoPor());
        if (recibe == null && d.getTipoEntrega() != TipoEntrega.ENVIO_NACIONAL) {
            throw new ReglaDeNegocioException("Anota quién recibe el pedido " + p.getNroHoja()
                    + " (nombre de la persona que lo recogió o lo recibió)");
        }
        Usuario usuario = usuarioRepository.findById(idUsuario)
                .orElseThrow(() -> new RecursoNoEncontradoException("Usuario no encontrado: " + idUsuario));
        OffsetDateTime ahora = OffsetDateTime.now(clock);
        String prefijo = "CE-" + LocalDate.now(clock).getYear() + "-";

        d.setRecibidoPor(recibe);
        d.setDocumentoRecibe(limpiar(e.documento()));
        d.setUsuarioEntrega(usuario);
        d.setFechaEntregado(d.getFechaSalida() != null && ahora.isBefore(d.getFechaSalida()) ? d.getFechaSalida() : ahora);
        d.setNroConstancia(prefijo + String.format("%04d", despachoRepository.ultimaConstancia(prefijo + "%") + 1));
        anotar(d, limpiar(e.observaciones()));
        cambiar(d, EstadoDespacho.ENTREGADO);
        entityManager.refresh(p); // la BD lo paso a 'Entregado'
        return toResponse(d);
    }

    @Override
    @Transactional(readOnly = true)
    public DespachoResponse buscarPorPedido(Integer idPedido) {
        return toResponse(despachoRepository.findByPedido_IdPedido(idPedido)
                .orElseThrow(() -> new RecursoNoEncontradoException("El pedido " + idPedido + " no tiene entrega programada")));
    }

    @Override
    @Transactional(readOnly = true)
    public List<DespachoResponse> agenda(LocalDate desde, LocalDate hasta) {
        if (hasta.isBefore(desde)) {
            throw new ReglaDeNegocioException("El rango de fechas esta al reves");
        }
        OffsetDateTime inicio = desde.atStartOfDay(TiempoConfig.ZONA_BOLIVIA).toOffsetDateTime();
        OffsetDateTime fin = hasta.plusDays(1).atStartOfDay(TiempoConfig.ZONA_BOLIVIA).toOffsetDateTime().minusNanos(1);
        return despachoRepository.findByFechaProgramadaBetweenOrderByFechaProgramadaAsc(inicio, fin)
                .stream().map(this::toResponse).toList();
    }

    @Override
    @Transactional(readOnly = true)
    public java.util.Set<Integer> conDespacho(java.util.Collection<Integer> idsPedido) {
        return idsPedido.isEmpty() ? java.util.Set.of() : new java.util.HashSet<>(despachoRepository.idsPedidoConDespacho(idsPedido));
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<DespachoResponse> delPedido(Integer idPedido) {
        return despachoRepository.findByPedido_IdPedido(idPedido).map(this::toResponse);
    }

    @Override
    @Transactional(readOnly = true)
    public List<DespachoResponse> pendientes() {
        return despachoRepository.findByEstadoDespachoInOrderByFechaProgramadaAsc(NO_ENTREGADOS)
                .stream().map(this::toResponse).toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<DespachoResponse> seguimiento(Despachos.Vista vista, String texto) {
        List<DespachoResponse> base = vista == Despachos.Vista.ENTREGADOS ? entregadosRecientes() : pendientes();
        String t = limpiar(texto) == null ? null : texto.trim().toLowerCase(Locale.ROOT);
        return base.stream().filter(filtro(vista))
                .filter(d -> t == null || buscable(d).contains(t))
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public Despachos.Conteo conteo() {
        List<DespachoResponse> pend = pendientes();
        Map<Despachos.Vista, Long> porVista = new EnumMap<>(Despachos.Vista.class);
        for (Despachos.Vista v : Despachos.Vista.values()) {
            porVista.put(v, v == Despachos.Vista.ENTREGADOS ? entregadosRecientes().size()
                    : pend.stream().filter(filtro(v)).count());
        }
        return new Despachos.Conteo(porVista, despachoRepository.listosSinProgramar());
    }

    @Override
    @Transactional(readOnly = true)
    public List<String> repartidores() {
        return despachoRepository.repartidoresUsados();
    }

    @Override
    @Transactional(readOnly = true)
    public byte[] constanciaPdf(Integer idAgenda) {
        DespachoAgenda d = obtener(idAgenda);
        if (d.getEstadoDespacho() != EstadoDespacho.ENTREGADO) {
            throw new ReglaDeNegocioException("La constancia se imprime cuando el pedido ya se entregó");
        }
        DespachoResponse r = toResponse(d);
        Pedido p = d.getPedido();
        return constanciaPdf.generar(new ConstanciaEntregaPdf.Constancia(r.nroConstancia(), r.nroHoja(),
                p.getNroHojaTrabajo(), r.nombreCliente(), r.telefonoCliente(), r.tipoEntrega().getValorBd(),
                r.ciudadDestino() + (r.direccionDestino() == null ? "" : ", " + r.direccionDestino()),
                r.fechaSalida(), r.fechaEntregado(), r.recibidoPor(), r.documentoRecibe(), r.entregadoPor(),
                r.repartidor(), r.empresaTransporte(), r.nroGuia(), r.observacionesFinales(),
                p.getPrendasAEntregar() == null ? 0 : p.getPrendasAEntregar(), filasConstancia(p)));
    }

    // ------------------------------------------------------------------

    /** Lo entregado: de la lista confirmada (molde x tipo de prenda con sus tallas) o, si no hay, de las lineas del pedido. */
    private List<ConstanciaEntregaPdf.Fila> filasConstancia(Pedido p) {
        Optional<Listas.Lista> lista = listaService.vigente(p.getIdPedido());
        List<ConstanciaEntregaPdf.Fila> filas = new ArrayList<>();
        if (lista.isPresent()) {
            Listas.Lista l = lista.get();
            for (MoldeLista m : MoldeLista.values()) {
                for (Listas.TipoPrenda tp : l.tipos()) {
                    List<String> tallas = new ArrayList<>();
                    int total = 0;
                    for (String talla : l.tallasDe(m)) {
                        int n = l.cantidad(m, talla, tp.idTipoPrenda());
                        if (n > 0) {
                            tallas.add(talla + ": " + n);
                            total += n;
                        }
                    }
                    if (total > 0) {
                        filas.add(new ConstanciaEntregaPdf.Fila(m.getValorBd() + " · " + tp.nombre(),
                                String.join("   ", tallas), total));
                    }
                }
            }
        } else {
            for (DetallePedido det : p.getDetalles()) {
                filas.add(new ConstanciaEntregaPdf.Fila(det.getVariante().getProducto().getNombre(),
                        det.getVariante().getTalla(), det.getCantidad()));
            }
        }
        return filas;
    }

    private List<DespachoResponse> entregadosRecientes() {
        OffsetDateTime desde = LocalDate.now(clock).minusDays(DIAS_ENTREGADOS)
                .atStartOfDay(TiempoConfig.ZONA_BOLIVIA).toOffsetDateTime();
        return despachoRepository.findByEstadoDespachoAndFechaEntregadoGreaterThanEqualOrderByFechaEntregadoDesc(
                EstadoDespacho.ENTREGADO, desde).stream().map(this::toResponse).toList();
    }

    private static Predicate<DespachoResponse> filtro(Despachos.Vista v) {
        return switch (v) {
            case EN_ESPERA -> d -> d.tipoEntrega() != TipoEntrega.RETIRO_ALMACEN && !d.enRuta();
            case SIN_RECOGER -> d -> d.tipoEntrega() == TipoEntrega.RETIRO_ALMACEN;
            case EN_RUTA -> d -> d.tipoEntrega() == TipoEntrega.DELIVERY_LOCAL && d.enRuta();
            case ENVIOS_NACIONALES -> d -> d.tipoEntrega() == TipoEntrega.ENVIO_NACIONAL;
            case CON_RETRASO -> DespachoResponse::conRetraso;
            case ENTREGADOS -> DespachoResponse::entregado;
        };
    }

    private static String buscable(DespachoResponse d) {
        return (d.nroHoja() + " " + d.nombreCliente() + " " + Objects.toString(d.repartidor(), "") + " "
                + Objects.toString(d.nroGuia(), "") + " " + d.ciudadDestino() + " " + Objects.toString(d.recibidoPor(), "")
                + " " + Objects.toString(d.nroConstancia(), "")).toLowerCase(Locale.ROOT);
    }

    private DespachoAgenda obtener(Integer idAgenda) {
        return despachoRepository.findConRelacionesByIdAgenda(idAgenda)
                .orElseThrow(() -> new RecursoNoEncontradoException("Despacho no encontrado: " + idAgenda));
    }

    private DespachoResponse cambiar(DespachoAgenda d, EstadoDespacho destino) {
        if (!d.getEstadoDespacho().puedePasarA(destino)) {
            throw new ReglaDeNegocioException("Un despacho '" + d.getEstadoDespacho().getValorBd()
                    + "' no puede pasar a '" + destino.getValorBd() + "'");
        }
        d.setEstadoDespacho(destino);
        return toResponse(despachoRepository.saveAndFlush(d));
    }

    private static void anotar(DespachoAgenda d, String nota) {
        if (nota == null) {
            return;
        }
        d.setObservacionesFinales(d.getObservacionesFinales() == null ? nota : d.getObservacionesFinales() + "\n" + nota);
    }

    private DespachoResponse toResponse(DespachoAgenda d) {
        Pedido p = d.getPedido();
        OffsetDateTime ahora = OffsetDateTime.now(clock);
        LocalDate hoy = LocalDate.now(clock);
        boolean entregado = d.getEstadoDespacho() == EstadoDespacho.ENTREGADO;

        Long minutosEnRuta = null;
        if (d.getFechaSalida() != null) {
            OffsetDateTime fin = entregado && d.getFechaEntregado() != null ? d.getFechaEntregado() : ahora;
            minutosEnRuta = Math.max(0, Duration.between(d.getFechaSalida(), fin).toMinutes());
        }
        long diasRetraso = 0;
        if (!entregado) {
            LocalDate programado = d.getFechaProgramada().atZoneSameInstant(TiempoConfig.ZONA_BOLIVIA).toLocalDate();
            diasRetraso = Math.max(0, ChronoUnit.DAYS.between(programado, hoy));
            if (p.getFechaEntregaEstimada() != null) {
                diasRetraso = Math.max(diasRetraso, ChronoUnit.DAYS.between(p.getFechaEntregaEstimada(), hoy));
            }
        }
        return new DespachoResponse(d.getIdAgenda(), p.getIdPedido(), p.getNroHoja(), p.getCliente().getNombre(),
                p.getCliente().getTelefono(), d.getTipoEntrega(), d.getEmpresaTransporte(), d.getCiudadDestino(),
                d.getDireccionDestino(), d.getFechaProgramada(), d.getSemanaAgenda(), d.getDiaSemana(),
                d.getEstadoDespacho(), d.getFechaEntregado(), d.getObservacionesFinales(),
                d.getUsuarioRegistra().getNombre(), p.getSaldoPendiente(), p.getEstadoPedido(),
                d.getRepartidor(), d.getFechaSalida(), d.getNroGuia(), d.getRecibidoPor(), d.getDocumentoRecibe(),
                d.getUsuarioEntrega() == null ? null : d.getUsuarioEntrega().getNombre(), d.getNroConstancia(),
                minutosEnRuta, diasRetraso > 0, diasRetraso, p.getFechaEntregaEstimada(), p.getPrendasAEntregar());
    }
}
