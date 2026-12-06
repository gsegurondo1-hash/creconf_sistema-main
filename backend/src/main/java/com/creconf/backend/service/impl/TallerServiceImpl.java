package com.creconf.backend.service.impl;

import com.creconf.backend.dto.Taller;
import com.creconf.backend.entity.*;
import com.creconf.backend.exception.DuplicadoException;
import com.creconf.backend.exception.RecursoNoEncontradoException;
import com.creconf.backend.exception.ReglaDeNegocioException;
import com.creconf.backend.repository.*;
import com.creconf.backend.service.InventarioService;
import com.creconf.backend.service.NotificacionService;
import com.creconf.backend.service.TallerService;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.*;
import java.util.*;
import java.util.stream.Collectors;

import static com.creconf.backend.service.impl.ReglasComunes.limpiar;

@Service
@Validated
@RequiredArgsConstructor
@Transactional
public class TallerServiceImpl implements TallerService {

    /** Areas de quien recibe en Atencion al Cliente. */
    private static final Set<String> RECIBE_ATC = Set.of("Ventas", "Gerencia");
    private static final ZoneId BOLIVIA = ZoneId.of("America/La_Paz");

    private final AreaTallerRepository areaRepository;
    private final PedidoAreaRepository pasoRepository;
    private final BajadaAtcRepository bajadaRepository;
    private final PedidoRepository pedidoRepository;
    private final SeguimientoProduccionRepository seguimientoRepository;
    private final ListaConfirmadaRepository listaRepository;
    private final EmpleadoRepository empleadoRepository;
    private final UsuarioRepository usuarioRepository;
    private final InventarioService inventarioService;
    private final NotificacionService notificaciones;
    private final Clock clock;

    // ------------------------------------------------------------------ flujo

    @Override
    @Transactional(readOnly = true)
    public List<Taller.Area> areas(boolean incluirOcultas) {
        return areaRepository.todasEnOrden().stream()
                .filter(a -> incluirOcultas || Boolean.TRUE.equals(a.getHabilitado()))
                .map(this::aArea).toList();
    }

    @Override
    public Taller.Area agregarArea(String nombre, BigDecimal metaHoras) {
        String n = nombreDeArea(nombre);
        if (areaRepository.existsByNombreIgnoreCase(n)) {
            throw new DuplicadoException("Ya existe el área «" + n + "»");
        }
        return aArea(areaRepository.saveAndFlush(AreaTaller.builder().nombre(n).metaHoras(meta(metaHoras))
                .orden(areaRepository.ultimoOrden() + 1).build()));
    }

    @Override
    public Taller.Area editarArea(Integer idArea, String nombre, BigDecimal metaHoras) {
        AreaTaller a = area(idArea);
        String n = nombreDeArea(nombre);
        BigDecimal m = meta(metaHoras); // se valida todo antes de tocar la entidad
        if (!a.getNombre().equalsIgnoreCase(n) && areaRepository.existsByNombreIgnoreCase(n)) {
            throw new DuplicadoException("Ya existe el área «" + n + "»");
        }
        a.setNombre(n);
        a.setMetaHoras(m);
        return aArea(areaRepository.saveAndFlush(a));
    }

    @Override
    public void moverArea(Integer idArea, boolean arriba) {
        AreaTaller a = area(idArea);
        List<AreaTaller> todas = new ArrayList<>(areaRepository.todasEnOrden());
        int i = todas.indexOf(a);
        int j = arriba ? i - 1 : i + 1;
        if (j < 0 || j >= todas.size()) {
            return;
        }
        Collections.swap(todas, i, j);
        for (int k = 0; k < todas.size(); k++) {
            todas.get(k).setOrden(k + 1);
        }
        areaRepository.saveAllAndFlush(todas);
    }

    @Override
    public void mostrarArea(Integer idArea, boolean visible) {
        AreaTaller a = area(idArea);
        if (!visible && areaRepository.todasEnOrden().stream()
                .filter(x -> Boolean.TRUE.equals(x.getHabilitado()) && !x.equals(a)).findAny().isEmpty()) {
            throw new ReglaDeNegocioException("El flujo necesita al menos un área visible");
        }
        a.setHabilitado(visible);
        areaRepository.saveAndFlush(a);
    }

    @Override
    public void eliminarArea(Integer idArea) {
        AreaTaller a = area(idArea);
        long usos = pasoRepository.countByArea_IdArea(idArea);
        if (usos > 0) {
            throw new ReglaDeNegocioException("El área «" + a.getNombre() + "» ya está en el recorrido de pedidos; "
                    + "ocúltala en lugar de eliminarla");
        }
        if (Boolean.TRUE.equals(a.getHabilitado()) && areas(false).size() == 1) {
            throw new ReglaDeNegocioException("El flujo necesita al menos un área visible");
        }
        areaRepository.delete(a);
    }

    // ------------------------------------------------------------------ control de calidad

    @Override
    public Taller.Paso entrar(Integer idPedido, Integer idUsuario) {
        Pedido pedido = pedido(idPedido);
        List<PedidoArea> pasos = pasoRepository.findByPedido_IdPedidoOrderByOrden(idPedido);
        OffsetDateTime ahora = OffsetDateTime.now(clock);
        if (pasos.isEmpty()) {
            return aPaso(iniciar(pedido, idUsuario, ahora));
        }
        exigirEnTaller(pedido);
        pasos.stream().filter(PedidoArea::adentro).findFirst().ifPresent(p -> {
            throw new ReglaDeNegocioException("El pedido " + pedido.getNroHoja() + " está en " + p.getNombreArea()
                    + ": registra primero su salida");
        });
        PedidoArea siguiente = pasos.stream().filter(p -> p.getEntrada() == null).findFirst()
                .orElseThrow(() -> new ReglaDeNegocioException("El pedido " + pedido.getNroHoja()
                        + " ya pasó por todas sus áreas: ahora se baja a Atención al Cliente"));
        siguiente.setEntrada(ahora);
        siguiente.setRegistroEntrada(usuarioRepository.getReferenceById(idUsuario));
        return aPaso(pasoRepository.saveAndFlush(siguiente));
    }

    /** Primera entrada: valida, descuenta material, copia el flujo vigente y pasa el pedido a "En Producción". */
    private PedidoArea iniciar(Pedido pedido, Integer idUsuario, OffsetDateTime ahora) {
        if (pedido.getEstadoPedido() != EstadoPedido.COORDINANDO_LISTA) {
            throw new ReglaDeNegocioException("El pedido " + pedido.getNroHoja() + " entra al taller desde «Coordinando Lista» "
                    + "(ahora está «" + pedido.getEstadoPedido().getValorBd() + "»)");
        }
        if (!seguimientoRepository.findByPedido_IdPedidoOrderByFechaInicioAsc(pedido.getIdPedido()).isEmpty()) {
            throw new ReglaDeNegocioException("El pedido " + pedido.getNroHoja() + " ya empezó con el flujo anterior de 5 etapas");
        }
        if (!listaRepository.existsByPedido_IdPedido(pedido.getIdPedido())) {
            throw new ReglaDeNegocioException("El pedido " + pedido.getNroHoja()
                    + " necesita la lista confirmada (tallas por molde) para entrar al taller");
        }
        if (!pedido.tieneAnticipoParaProduccion()) {
            throw new ReglaDeNegocioException("El pedido " + pedido.getNroHoja()
                    + " necesita al menos 50% de anticipo verificado para entrar al taller (pagado: "
                    + pedido.getPorcentajePagado() + "%)");
        }
        List<AreaTaller> flujo = areaRepository.todasEnOrden().stream().filter(a -> Boolean.TRUE.equals(a.getHabilitado())).toList();
        if (flujo.isEmpty()) {
            throw new ReglaDeNegocioException("El flujo del taller no tiene áreas: pide al Administrador que las configure");
        }
        // al entrar al taller se usa la tela: se descuenta el material de la ficha tecnica (si falta, no entra)
        inventarioService.consumirParaProduccion(pedido.getIdPedido(), idUsuario);

        List<PedidoArea> pasos = new ArrayList<>();
        for (int i = 0; i < flujo.size(); i++) {
            pasos.add(PedidoArea.builder().pedido(pedido).area(flujo.get(i)).orden(i + 1)
                    .nombreArea(flujo.get(i).getNombre()).build());
        }
        PedidoArea primera = pasos.get(0);
        primera.setEntrada(ahora);
        primera.setRegistroEntrada(usuarioRepository.getReferenceById(idUsuario));
        pasoRepository.saveAllAndFlush(pasos);

        pedido.setEstadoPedido(EstadoPedido.EN_PRODUCCION);
        pedidoRepository.saveAndFlush(pedido);
        return primera;
    }

    @Override
    public Taller.Paso salir(Integer idPedido, String observacion, Integer idUsuario) {
        Pedido pedido = pedido(idPedido);
        exigirEnTaller(pedido);
        PedidoArea p = pasoRepository.findByPedido_IdPedidoOrderByOrden(idPedido).stream().filter(PedidoArea::adentro)
                .findFirst().orElseThrow(() -> new ReglaDeNegocioException("El pedido " + pedido.getNroHoja()
                        + " no está dentro de ningún área: registra primero su entrada"));
        OffsetDateTime ahora = OffsetDateTime.now(clock);
        p.setSalida(ahora);
        p.setHoras(horas(p.getEntrada(), ahora));
        p.setRegistroSalida(usuarioRepository.getReferenceById(idUsuario));
        String obs = limpiar(observacion);
        if (obs != null) {
            p.setObservacion(p.getObservacion() == null ? obs : p.getObservacion() + "\n" + obs);
        }
        return aPaso(pasoRepository.saveAndFlush(p));
    }

    @Override
    public Taller.Paso pasarASiguiente(Integer idPedido, String observacion, Integer idUsuario) {
        salir(idPedido, observacion, idUsuario);
        return entrar(idPedido, idUsuario);
    }

    @Override
    @Transactional(readOnly = true)
    public List<Taller.Paso> recorrido(Integer idPedido) {
        return pasoRepository.findByPedido_IdPedidoOrderByOrden(idPedido).stream().map(this::aPaso).toList();
    }

    @Override
    @Transactional(readOnly = true)
    public boolean usaFlujoDeAreas(Integer idPedido) {
        return pasoRepository.existsByPedido_IdPedido(idPedido)
                || seguimientoRepository.findByPedido_IdPedidoOrderByFechaInicioAsc(idPedido).isEmpty();
    }

    @Override
    @Transactional(readOnly = true)
    public java.util.Set<Integer> conFlujoAnterior(java.util.Collection<Integer> idsPedido) {
        return idsPedido.isEmpty() ? java.util.Set.of() : new java.util.HashSet<>(pedidoRepository.idsConFlujoAnterior(idsPedido));
    }

    @Override
    @Transactional(readOnly = true)
    public Taller.Tablero tablero() {
        OffsetDateTime ahora = OffsetDateTime.now(clock);
        Map<Integer, List<PedidoArea>> porPedido = pasoRepository.deLosPedidosEn(EstadoPedido.EN_PRODUCCION).stream()
                .collect(Collectors.groupingBy(pa -> pa.getPedido().getIdPedido(), LinkedHashMap::new, Collectors.toList()));

        // columnas: las areas visibles y las ocultas que todavia tengan pedidos
        Map<Integer, List<Taller.PedidoTaller>> adentro = new HashMap<>();
        Map<Integer, List<Taller.PedidoTaller>> porEntrar = new HashMap<>();
        List<Taller.PedidoTaller> listos = new ArrayList<>();
        Set<Integer> conPedidos = new HashSet<>();
        for (List<PedidoArea> pasos : porPedido.values()) {
            Pedido p = pasos.get(0).getPedido();
            Optional<PedidoArea> actual = pasos.stream().filter(PedidoArea::adentro).findFirst();
            if (actual.isPresent()) {
                PedidoArea pa = actual.get();
                BigDecimal h = horas(pa.getEntrada(), ahora);
                BigDecimal meta = pa.getArea().getMetaHoras();
                adentro.computeIfAbsent(pa.getArea().getIdArea(), k -> new ArrayList<>())
                        .add(pedidoTaller(p, pa.getNombreArea(), pa.getEntrada(), h, meta, siguiente(pasos, pa)));
                conPedidos.add(pa.getArea().getIdArea());
                continue;
            }
            Optional<PedidoArea> sig = pasos.stream().filter(x -> x.getEntrada() == null).findFirst();
            OffsetDateTime ultimaSalida = pasos.stream().map(PedidoArea::getSalida).filter(Objects::nonNull)
                    .max(Comparator.naturalOrder()).orElse(null);
            if (sig.isPresent()) {
                PedidoArea pa = sig.get();
                porEntrar.computeIfAbsent(pa.getArea().getIdArea(), k -> new ArrayList<>())
                        .add(pedidoTaller(p, pa.getNombreArea(), ultimaSalida, horas(ultimaSalida, ahora), null,
                                "Esperando entrar"));
                conPedidos.add(pa.getArea().getIdArea());
            } else if (!bajadaRepository.existsByPedido_IdPedidoAndCompletoTrue(p.getIdPedido())) {
                List<com.creconf.backend.entity.BajadaAtc> intentos = bajadaRepository.findByPedido_IdPedidoOrderByFechaDesc(p.getIdPedido());
                String nota = intentos.isEmpty() ? "Pasó por todas sus áreas" : "No se bajó: " + intentos.get(0).getObservacion();
                listos.add(pedidoTaller(p, null, ultimaSalida, horas(ultimaSalida, ahora), null, nota));
            }
        }
        List<Taller.Columna> columnas = areaRepository.todasEnOrden().stream()
                .filter(a -> Boolean.TRUE.equals(a.getHabilitado()) || conPedidos.contains(a.getIdArea()))
                .map(a -> new Taller.Columna(a.getIdArea(), a.getNombre(), a.getMetaHoras(),
                        ordenar(adentro.getOrDefault(a.getIdArea(), List.of())),
                        ordenar(porEntrar.getOrDefault(a.getIdArea(), List.of()))))
                .toList();

        // Rendimiento: una sola consulta (antes: 2 consultas por pedido; la campana lo pide en cada pantalla)
        List<Taller.PedidoTaller> porIniciar = pedidoRepository
                .conListaSinFlujoAnterior(EstadoPedido.COORDINANDO_LISTA, PageRequest.of(0, 500)).stream()
                .sorted(Comparator.comparing(Pedido::getFechaEntregaEstimada))
                .map(p -> pedidoTaller(p, null, null, null, null, p.tieneAnticipoParaProduccion()
                        ? "Listo para entrar" : "Falta el 50% (pagado " + p.getPorcentajePagado().setScale(0, RoundingMode.HALF_UP) + "%)"))
                .toList();
        // Rendimiento: se cuenta en la base (antes se traian hasta 1000 pedidos completos solo para contarlos)
        long anterior = pedidoRepository.sinFlujoPorAreas(EstadoPedido.EN_PRODUCCION);
        return new Taller.Tablero(porIniciar, columnas, ordenar(listos), anterior);
    }

    // ------------------------------------------------------------------ bajada a ATC

    @Override
    public Taller.Bajada bajarAAtc(Taller.Bajar datos, Integer idUsuario) {
        Pedido pedido = pedido(datos.idPedido());
        exigirEnTaller(pedido);
        List<PedidoArea> pasos = pasoRepository.findByPedido_IdPedidoOrderByOrden(pedido.getIdPedido());
        if (pasos.isEmpty()) {
            throw new ReglaDeNegocioException("El pedido " + pedido.getNroHoja() + " no se trabaja con el flujo de áreas");
        }
        if (pasos.stream().anyMatch(p -> p.getSalida() == null)) {
            throw new ReglaDeNegocioException("El pedido " + pedido.getNroHoja() + " aún no sale de todas sus áreas");
        }
        if (bajadaRepository.existsByPedido_IdPedidoAndCompletoTrue(pedido.getIdPedido())) {
            throw new ReglaDeNegocioException("El pedido " + pedido.getNroHoja() + " ya se bajó a Atención al Cliente");
        }
        String obs = limpiar(datos.observacion());
        Integer contadas = datos.prendasContadas();
        if (contadas != null && contadas < 0) {
            throw new ReglaDeNegocioException("Las prendas contadas no pueden ser negativas");
        }
        if (datos.completo() && contadas != null && contadas != pedido.getPrendasAEntregar()) {
            throw new ReglaDeNegocioException("Contaste " + contadas + " de " + pedido.getPrendasAEntregar()
                    + " prendas: el pedido no está completo. Márcalo como incompleto y anota qué falta.");
        }
        if (!datos.completo() && obs == null) {
            throw new ReglaDeNegocioException("Anota qué falta: el pedido incompleto no se baja y la observación queda registrada");
        }
        Empleado recibe = null;
        if (datos.completo()) {
            if (datos.idEmpleadoRecibe() == null) {
                throw new ReglaDeNegocioException("Elige quién recibe en Atención al Cliente");
            }
            recibe = ReglasComunes.empleadoActivoDeArea(empleadoRepository, datos.idEmpleadoRecibe(), RECIBE_ATC,
                    "quien recibe en Atención al Cliente");
        }
        BajadaAtc b = bajadaRepository.saveAndFlush(BajadaAtc.builder()
                .pedido(pedido).fecha(OffsetDateTime.now(clock)).completo(datos.completo()).prendasContadas(contadas)
                .observacion(obs).entrega(usuarioRepository.getReferenceById(idUsuario)).recibe(recibe).build());
        if (datos.completo()) {
            pedido.setEstadoPedido(EstadoPedido.LISTO_PARA_DESPACHO);
            pedidoRepository.saveAndFlush(pedido);
            Usuario asesor = pedido.getAsesor().getUsuario();
            if (asesor != null && !asesor.getIdUsuario().equals(idUsuario)) {
                notificaciones.notificar(asesor.getIdUsuario(), NotificacionService.PEDIDO_EN_ATC,
                        "Pedido listo en ATC · " + pedido.getNroHoja(),
                        pedido.getCliente().getNombre() + ": " + pedido.getPrendasAEntregar() + " prendas bajaron completas del taller. "
                                + "Coordina la entrega o el recojo.", "pedidos/" + pedido.getIdPedido());
            }
        }
        return aBajada(b);
    }

    @Override
    @Transactional(readOnly = true)
    public List<Taller.Bajada> bajadas(Integer idPedido) {
        return bajadaRepository.findByPedido_IdPedidoOrderByFechaDesc(idPedido).stream().map(this::aBajada).toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<Taller.Bajada> bajadasRecientes(int maximo) {
        return bajadaRepository.findAllByOrderByFechaDesc(PageRequest.of(0, Math.max(1, maximo))).stream()
                .map(this::aBajada).toList();
    }

    // ------------------------------------------------------------------ metricas

    @Override
    @Transactional(readOnly = true)
    public List<Taller.Metrica> metricas(LocalDate desde, LocalDate hasta) {
        if (hasta.isBefore(desde)) {
            throw new ReglaDeNegocioException("La fecha «hasta» no puede ser anterior a «desde»");
        }
        OffsetDateTime d = desde.atStartOfDay(BOLIVIA).toOffsetDateTime();
        OffsetDateTime h = hasta.plusDays(1).atStartOfDay(BOLIVIA).toOffsetDateTime();
        Map<Integer, List<PedidoArea>> porArea = pasoRepository.cerradosEntre(d, h).stream()
                .collect(Collectors.groupingBy(pa -> pa.getArea().getIdArea()));
        List<Taller.Metrica> r = new ArrayList<>();
        for (AreaTaller a : areaRepository.todasEnOrden()) {
            List<PedidoArea> pasos = porArea.getOrDefault(a.getIdArea(), List.of());
            if (pasos.isEmpty() && !Boolean.TRUE.equals(a.getHabilitado())) {
                continue;
            }
            BigDecimal promedio = pasos.isEmpty() ? null : pasos.stream().map(PedidoArea::getHoras)
                    .reduce(BigDecimal.ZERO, BigDecimal::add).divide(BigDecimal.valueOf(pasos.size()), 2, RoundingMode.HALF_UP);
            long demorados = a.getMetaHoras() == null ? 0
                    : pasos.stream().filter(p -> p.getHoras().compareTo(a.getMetaHoras()) > 0).count();
            r.add(new Taller.Metrica(a.getNombre(), pasos.size(), promedio, a.getMetaHoras(), demorados));
        }
        return r;
    }

    // ------------------------------------------------------------------ utilitarios

    private Pedido pedido(Integer idPedido) {
        return pedidoRepository.findById(idPedido)
                .orElseThrow(() -> new RecursoNoEncontradoException("Pedido no encontrado: " + idPedido));
    }

    private AreaTaller area(Integer idArea) {
        return areaRepository.findById(idArea)
                .orElseThrow(() -> new RecursoNoEncontradoException("Área no encontrada: " + idArea));
    }

    private static void exigirEnTaller(Pedido pedido) {
        if (pedido.getEstadoPedido() != EstadoPedido.EN_PRODUCCION) {
            throw new ReglaDeNegocioException("El pedido " + pedido.getNroHoja() + " no está en el taller (está «"
                    + pedido.getEstadoPedido().getValorBd() + "»)");
        }
    }

    private static String nombreDeArea(String nombre) {
        String n = limpiar(nombre);
        if (n == null) {
            throw new ReglaDeNegocioException("Escribe el nombre del área");
        }
        if (n.length() > 60) {
            throw new ReglaDeNegocioException("El nombre del área es muy largo (máximo 60 letras)");
        }
        return n;
    }

    private static BigDecimal meta(BigDecimal m) {
        if (m == null || m.signum() == 0) {
            return null;
        }
        if (m.signum() < 0) {
            throw new ReglaDeNegocioException("La meta de horas no puede ser negativa");
        }
        return m.setScale(2, RoundingMode.HALF_UP);
    }

    /** Horas entre dos momentos, con 2 decimales. */
    static BigDecimal horas(OffsetDateTime desde, OffsetDateTime hasta) {
        if (desde == null || hasta == null) {
            return null;
        }
        return BigDecimal.valueOf(Duration.between(desde, hasta).toSeconds())
                .divide(BigDecimal.valueOf(3600), 2, RoundingMode.HALF_UP);
    }

    private static boolean demorado(BigDecimal horas, BigDecimal meta) {
        return horas != null && meta != null && horas.compareTo(meta) > 0;
    }

    private static String siguiente(List<PedidoArea> pasos, PedidoArea actual) {
        return pasos.stream().filter(p -> p.getOrden() > actual.getOrden()).findFirst()
                .map(p -> "Sigue: " + p.getNombreArea()).orElse("Última área; luego baja a ATC");
    }

    private static List<Taller.PedidoTaller> ordenar(List<Taller.PedidoTaller> l) {
        // los mas demorados (o los que llevan mas tiempo) primero
        return l.stream().sorted(Comparator.comparing(Taller.PedidoTaller::demorado).reversed()
                .thenComparing(Taller.PedidoTaller::horas, Comparator.nullsLast(Comparator.reverseOrder()))).toList();
    }

    private static Taller.PedidoTaller pedidoTaller(Pedido p, String area, OffsetDateTime desde, BigDecimal horas,
                                                    BigDecimal meta, String nota) {
        return new Taller.PedidoTaller(p.getIdPedido(), p.getNroHoja(), p.getCliente().getNombre(), p.getPrendasAEntregar(),
                p.getFechaEntregaEstimada(), area, desde, horas, meta, demorado(horas, meta), nota);
    }

    private Taller.Area aArea(AreaTaller a) {
        return new Taller.Area(a.getIdArea(), a.getNombre(), a.getOrden(), a.getMetaHoras(), Boolean.TRUE.equals(a.getHabilitado()),
                a.getIdArea() == null ? 0 : pasoRepository.countByArea_IdArea(a.getIdArea()));
    }

    private Taller.Paso aPaso(PedidoArea p) {
        BigDecimal h = p.getSalida() != null ? p.getHoras()
                : p.getEntrada() != null ? horas(p.getEntrada(), OffsetDateTime.now(clock)) : null;
        BigDecimal meta = p.getArea().getMetaHoras();
        return new Taller.Paso(p.getIdPedidoArea(), p.getOrden(), p.getNombreArea(), p.getEntrada(), p.getSalida(), h, meta,
                demorado(h, meta), p.getRegistroEntrada() == null ? null : p.getRegistroEntrada().getNombre(),
                p.getRegistroSalida() == null ? null : p.getRegistroSalida().getNombre(), p.getObservacion());
    }

    private Taller.Bajada aBajada(BajadaAtc b) {
        Pedido p = b.getPedido();
        return new Taller.Bajada(b.getIdBajada(), p.getIdPedido(), p.getNroHoja(), p.getCliente().getNombre(), b.getFecha(),
                Boolean.TRUE.equals(b.getCompleto()), b.getPrendasContadas(), p.getPrendasAEntregar(), b.getObservacion(),
                b.getEntrega().getNombre(), b.getRecibe() == null ? null : ReglasComunes.nombre(b.getRecibe()));
    }
}
