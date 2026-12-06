package com.creconf.backend.service.impl;

import com.creconf.backend.dto.Archivos;
import com.creconf.backend.dto.Listas;
import com.creconf.backend.entity.*;
import com.creconf.backend.exception.DuplicadoException;
import com.creconf.backend.exception.RecursoNoEncontradoException;
import com.creconf.backend.exception.ReglaDeNegocioException;
import com.creconf.backend.repository.ListaConfirmadaRepository;
import com.creconf.backend.repository.PedidoRepository;
import com.creconf.backend.repository.TipoPrendaListaRepository;
import com.creconf.backend.repository.UsuarioRepository;
import com.creconf.backend.service.ArchivoService;
import com.creconf.backend.service.ListaConfirmadaService;
import com.creconf.backend.service.NotificacionService;
import jakarta.persistence.EntityManager;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import java.time.Clock;
import java.time.LocalDate;
import java.util.*;
import java.util.stream.Collectors;

import static com.creconf.backend.service.impl.ReglasComunes.limpiar;

@Service
@Validated
@RequiredArgsConstructor
@Transactional
public class ListaConfirmadaServiceImpl implements ListaConfirmadaService {

    /** Despues de la primera version, la lista se puede corregir mientras el pedido siga en curso. */
    private static final Set<EstadoPedido> SE_PUEDE_CORREGIR =
            EnumSet.of(EstadoPedido.COORDINANDO_LISTA, EstadoPedido.EN_PRODUCCION, EstadoPedido.LISTO_PARA_DESPACHO);

    private final ListaConfirmadaRepository listaRepository;
    private final TipoPrendaListaRepository tipoRepository;
    private final com.creconf.backend.repository.TallaListaRepository tallaRepository;
    private final PedidoRepository pedidoRepository;
    private final UsuarioRepository usuarioRepository;
    private final ArchivoService archivoService;
    private final NotificacionService notificaciones;
    private final EntityManager entityManager;
    private final com.creconf.backend.repository.DisenoRepository disenoRepository;
    private final HojaTrabajoPdf hojaTrabajoPdf;
    private final Clock clock;

    // ------------------------------------------------------------------ tipos de prenda

    @Override
    @Transactional(readOnly = true)
    public List<Listas.TipoPrenda> tiposDePrenda() {
        return tipoRepository.findByHabilitadoTrueOrderByOrdenAscNombreAsc().stream()
                .map(t -> new Listas.TipoPrenda(t.getIdTipoPrenda(), t.getNombre())).toList();
    }

    @Override
    public Listas.TipoPrenda agregarTipoDePrenda(String nombre) {
        String n = limpiar(nombre);
        if (n == null) {
            throw new ReglaDeNegocioException("Escribe el nombre del tipo de prenda");
        }
        if (n.length() > 60) {
            throw new ReglaDeNegocioException("El nombre del tipo de prenda es muy largo (máximo 60 letras)");
        }
        if (tipoRepository.existsByNombreIgnoreCase(n)) {
            throw new DuplicadoException("Ya existe el tipo de prenda «" + n + "»");
        }
        TipoPrendaLista t = tipoRepository.saveAndFlush(TipoPrendaLista.builder()
                .nombre(n).orden(tipoRepository.ultimoOrden() + 1).build());
        return new Listas.TipoPrenda(t.getIdTipoPrenda(), t.getNombre());
    }

    // ------------------------------------------------------------------ bandeja

    @Override
    @Transactional(readOnly = true)
    public List<Listas.PedidoLista> porCargar() {
        // Rendimiento: una sola consulta con sus lineas (antes: una consulta por pedido y otra por sus lineas)
        return pedidoRepository.sinListaConfirmada(EstadoPedido.COORDINANDO_LISTA, PageRequest.of(0, 500))
                .stream()
                .sorted(Comparator.comparing(Pedido::getFechaEntregaEstimada)) // lo que se entrega antes, primero
                .map(p -> aPedidoLista(p, null))
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<Listas.PedidoLista> confirmadas(int maximo) {
        // Rendimiento: todas de una vez, conservando el orden (antes: una consulta por lista)
        List<Integer> ids = listaRepository.vigentesRecientes(Math.max(1, maximo));
        Map<Integer, ListaConfirmada> porId = listaRepository.findAllById(ids).stream()
                .collect(java.util.stream.Collectors.toMap(ListaConfirmada::getIdLista, l -> l));
        return ids.stream().map(porId::get).filter(java.util.Objects::nonNull)
                .map(l -> aPedidoLista(l.getPedido(), l))
                .toList();
    }

    // ------------------------------------------------------------------ confirmar

    @Override
    public Listas.Lista confirmar(Listas.Confirmar datos, Archivos.Subido respaldo, Integer idUsuario) {
        Pedido pedido = pedidoRepository.findById(datos.idPedido())
                .orElseThrow(() -> new RecursoNoEncontradoException("Pedido no encontrado: " + datos.idPedido()));
        int version = listaRepository.ultimaVersion(pedido.getIdPedido()) + 1;
        String motivo = limpiar(datos.motivoCambio());

        if (version == 1 && pedido.getEstadoPedido() != EstadoPedido.COORDINANDO_LISTA) {
            throw new ReglaDeNegocioException("La lista del pedido " + pedido.getNroHoja() + " se carga cuando está en "
                    + "«Coordinando Lista» (ahora está «" + pedido.getEstadoPedido().getValorBd() + "»)");
        }
        if (version > 1 && !SE_PUEDE_CORREGIR.contains(pedido.getEstadoPedido())) {
            throw new ReglaDeNegocioException("El pedido " + pedido.getNroHoja() + " ya está «"
                    + pedido.getEstadoPedido().getValorBd() + "»; su lista ya no se corrige");
        }
        if (version > 1 && motivo == null) {
            throw new ReglaDeNegocioException("Escribe qué se corrigió en la lista (quedará en el historial)");
        }

        Map<Integer, TipoPrendaLista> tipos = tipoRepository.findAll().stream()
                .collect(Collectors.toMap(TipoPrendaLista::getIdTipoPrenda, t -> t));
        Set<String> permitidas = tallasPermitidas(pedido.getIdPedido());
        List<Listas.Celda> celdas = celdasValidas(datos.celdas(), tipos, permitidas);
        int total = celdas.stream().mapToInt(Listas.Celda::cantidad).sum();
        int delPedido = pedido.getPrendasAEntregar();
        if (total != delPedido) {
            throw new ReglaDeNegocioException("La lista suma " + total + " prenda" + (total == 1 ? "" : "s") + " y el pedido "
                    + pedido.getNroHoja() + " tiene " + delPedido + ". "
                    + (total < delPedido ? "Faltan " + (delPedido - total) : "Sobran " + (total - delPedido))
                    + "; corrige las cantidades antes de confirmar.");
        }

        Integer idRespaldo = respaldo == null || respaldo.vacio() ? null
                : archivoService.guardarHojaDeCalculo(respaldo, "listas", idUsuario);
        if (idRespaldo == null && version > 1) {
            // sin Excel nuevo, la correccion conserva el respaldo de la version anterior
            idRespaldo = listaRepository.findFirstByPedido_IdPedidoOrderByVersionDesc(pedido.getIdPedido())
                    .map(ListaConfirmada::getArchivoRespaldo).map(Archivo::getIdArchivo).orElse(null);
        }

        ListaConfirmada lista = ListaConfirmada.builder()
                .pedido(pedido)
                .version(version)
                .coordinador(usuarioRepository.getReferenceById(idUsuario))
                .tela(recortar(limpiar(datos.tela()), 150))
                .modelo(recortar(limpiar(datos.modelo()), 150))
                .observacionGeneral(limpiar(datos.observacionGeneral()))
                .motivoCambio(version > 1 ? motivo : null)
                .totalUnidades(total)
                .archivoRespaldo(idRespaldo == null ? null : entityManager.getReference(Archivo.class, idRespaldo))
                .build();
        for (Listas.Celda c : celdas) {
            lista.getDetalles().add(ListaConfirmadaDetalle.builder().lista(lista).tipoPrenda(tipos.get(c.idTipoPrenda()))
                    .molde(c.molde().getValorBd()).talla(c.talla()).cantidad(c.cantidad()).build());
        }
        for (Listas.Observacion o : observacionesValidas(datos.observaciones(), permitidas)) {
            lista.getObservaciones().add(ListaConfirmadaObservacion.builder().lista(lista)
                    .molde(o.molde().getValorBd()).talla(o.talla()).texto(o.texto()).build());
        }
        listaRepository.saveAndFlush(lista);

        // la primera confirmacion asigna el Nº de hoja de trabajo (automatico y unico)
        if (pedido.getNroHojaTrabajo() == null) {
            String prefijo = "HT-" + LocalDate.now(clock).getYear() + "-";
            pedido.setNroHojaTrabajo(prefijo + String.format("%04d",
                    pedidoRepository.ultimoCorrelativoHojaTrabajo(prefijo + "%") + 1));
            pedidoRepository.saveAndFlush(pedido);
        }

        avisarAlAsesor(pedido, version, idUsuario);
        entityManager.refresh(lista);
        return aLista(lista);
    }

    private void avisarAlAsesor(Pedido pedido, int version, Integer idUsuario) {
        Usuario asesor = pedido.getAsesor().getUsuario();
        if (asesor == null || asesor.getIdUsuario().equals(idUsuario)) {
            return;
        }
        notificaciones.notificar(asesor.getIdUsuario(), NotificacionService.LISTA_CONFIRMADA,
                (version == 1 ? "Lista confirmada · " : "Lista corregida (v" + version + ") · ") + pedido.getNroHoja(),
                "Hoja de trabajo " + pedido.getNroHojaTrabajo() + " de " + pedido.getCliente().getNombre()
                        + (version == 1 ? ". El pedido puede entrar a producción (Corte) con el 50% pagado." : "."),
                "pedidos/" + pedido.getIdPedido());
    }

    /** Quita las celdas en 0, valida molde/talla/tipo y junta celdas repetidas. */
    private static List<Listas.Celda> celdasValidas(List<Listas.Celda> celdas, Map<Integer, TipoPrendaLista> tipos,
                                                    Set<String> permitidas) {
        Map<String, Listas.Celda> juntas = new LinkedHashMap<>();
        for (Listas.Celda c : celdas == null ? List.<Listas.Celda>of() : celdas) {
            if (c == null || c.cantidad() == 0) {
                continue;
            }
            if (c.cantidad() < 0) {
                throw new ReglaDeNegocioException("Las cantidades no pueden ser negativas");
            }
            if (c.molde() == null || c.talla() == null || !permitidas.contains(c.molde() + "|" + c.talla())) {
                throw new ReglaDeNegocioException("La talla «" + c.talla() + "» no está en el molde "
                        + (c.molde() == null ? "?" : c.molde().getValorBd()) + " (o está oculta)");
            }
            TipoPrendaLista tipo = tipos.get(c.idTipoPrenda());
            if (tipo == null) {
                throw new ReglaDeNegocioException("Tipo de prenda no encontrado: " + c.idTipoPrenda());
            }
            String clave = c.molde() + "|" + c.talla() + "|" + c.idTipoPrenda();
            Listas.Celda previa = juntas.get(clave);
            juntas.put(clave, previa == null ? c
                    : new Listas.Celda(c.molde(), c.talla(), c.idTipoPrenda(), previa.cantidad() + c.cantidad()));
        }
        if (juntas.isEmpty()) {
            throw new ReglaDeNegocioException("La lista está vacía: escribe cuántas prendas van en cada talla");
        }
        return new ArrayList<>(juntas.values());
    }

    private static List<Listas.Observacion> observacionesValidas(List<Listas.Observacion> obs, Set<String> permitidas) {
        Map<String, Listas.Observacion> unicas = new LinkedHashMap<>();
        for (Listas.Observacion o : obs == null ? List.<Listas.Observacion>of() : obs) {
            String texto = o == null ? null : limpiar(o.texto());
            if (texto == null) {
                continue;
            }
            if (o.molde() == null || !permitidas.contains(o.molde() + "|" + o.talla())) {
                throw new ReglaDeNegocioException("La talla «" + o.talla() + "» no es del molde indicado");
            }
            unicas.put(o.molde() + "|" + o.talla(), new Listas.Observacion(o.molde(), o.talla(), texto));
        }
        return new ArrayList<>(unicas.values());
    }

    // ------------------------------------------------------------------ consultas

    @Override
    @Transactional(readOnly = true)
    public Optional<Listas.Lista> vigente(Integer idPedido) {
        return listaRepository.findFirstByPedido_IdPedidoOrderByVersionDesc(idPedido).map(this::aLista);
    }

    @Override
    @Transactional(readOnly = true)
    public Listas.Lista version(Integer idPedido, int version) {
        return listaRepository.findByPedido_IdPedidoAndVersion(idPedido, version).map(this::aLista)
                .orElseThrow(() -> new RecursoNoEncontradoException("El pedido no tiene la versión " + version + " de la lista"));
    }

    @Override
    @Transactional(readOnly = true)
    public List<Listas.Version> versiones(Integer idPedido) {
        return listaRepository.findByPedido_IdPedidoOrderByVersionDesc(idPedido).stream()
                .map(l -> new Listas.Version(l.getIdLista(), l.getVersion(), l.getCoordinador().getNombre(), l.getFecha(),
                        l.getTotalUnidades(), l.getMotivoCambio()))
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public Archivos.Contenido respaldo(Integer idLista) {
        ListaConfirmada l = listaRepository.findById(idLista)
                .orElseThrow(() -> new RecursoNoEncontradoException("Lista no encontrada: " + idLista));
        if (l.getArchivoRespaldo() == null) {
            throw new RecursoNoEncontradoException("Esta versión de la lista no tiene Excel de respaldo");
        }
        return archivoService.leer(l.getArchivoRespaldo().getIdArchivo());
    }

    @Override
    @Transactional(readOnly = true)
    public Listas.Reporte unidades(LocalDate desde, LocalDate hasta, String linea, Integer idCliente) {
        if (hasta.isBefore(desde)) {
            throw new ReglaDeNegocioException("La fecha «hasta» no puede ser anterior a «desde»");
        }
        String l = limpiar(linea);
        Map<String, Integer> ordenTipo = new HashMap<>();
        tipoRepository.findAll().forEach(t -> ordenTipo.put(t.getNombre(), t.getOrden()));
        List<Listas.Unidades> crudas = listaRepository.unidades(desde, hasta, l, idCliente).stream()
                .map(f -> new Listas.Unidades(MoldeLista.desdeBd((String) f[0]).orElseThrow(), (String) f[1], (String) f[2],
                        ((Number) f[3]).longValue()))
                .toList();
        Map<MoldeLista, List<String>> orden = ordenDeTallas(crudas.stream()
                .map(u -> Map.entry(u.molde(), u.talla())).toList());
        List<Listas.Unidades> filas = crudas.stream()
                .sorted(Comparator.comparing(Listas.Unidades::molde)
                        .thenComparing(u -> orden.get(u.molde()).indexOf(u.talla()))
                        .thenComparing(u -> ordenTipo.getOrDefault(u.tipoPrenda(), 999)))
                .toList();
        return new Listas.Reporte(filas, listaRepository.pedidosEnPeriodo(desde, hasta, l, idCliente), orden);
    }

    // ------------------------------------------------------------------ V23: tallas editables

    @Override
    @Transactional(readOnly = true)
    public List<Listas.Talla> tallas(boolean incluirOcultas) {
        return tallaRepository.todasEnOrden().stream()
                .filter(t -> incluirOcultas || Boolean.TRUE.equals(t.getHabilitado()))
                .sorted(Comparator.comparing((TallaLista t) -> MoldeLista.desdeBd(t.getMolde()).orElseThrow())
                        .thenComparing(TallaLista::getOrden).thenComparing(TallaLista::getIdTalla))
                .map(this::aTalla)
                .toList();
    }

    @Override
    public Listas.Talla agregarTalla(MoldeLista molde, String nombre) {
        String n = nombreDeTalla(nombre);
        if (tallaRepository.existsByMoldeAndNombreIgnoreCase(molde.getValorBd(), n)) {
            throw new DuplicadoException("El molde " + molde.getValorBd() + " ya tiene la talla «" + n + "»");
        }
        TallaLista t = tallaRepository.saveAndFlush(TallaLista.builder().molde(molde.getValorBd()).nombre(n)
                .orden(tallaRepository.ultimoOrden(molde.getValorBd()) + 1).build());
        return aTalla(t);
    }

    @Override
    public Listas.Talla renombrarTalla(Integer idTalla, String nombre) {
        TallaLista t = talla(idTalla);
        String n = nombreDeTalla(nombre);
        if (!t.getNombre().equalsIgnoreCase(n) && tallaRepository.existsByMoldeAndNombreIgnoreCase(t.getMolde(), n)) {
            throw new DuplicadoException("El molde " + t.getMolde() + " ya tiene la talla «" + n + "»");
        }
        t.setNombre(n);
        return aTalla(tallaRepository.saveAndFlush(t));
    }

    @Override
    public void moverTalla(Integer idTalla, boolean arriba) {
        TallaLista t = talla(idTalla);
        List<TallaLista> delMolde = new ArrayList<>(tallaRepository.delMolde(t.getMolde()));
        int i = delMolde.indexOf(t);
        int j = arriba ? i - 1 : i + 1;
        if (j < 0 || j >= delMolde.size()) {
            return; // ya es la primera o la ultima
        }
        Collections.swap(delMolde, i, j);
        for (int k = 0; k < delMolde.size(); k++) {
            delMolde.get(k).setOrden(k + 1); // se renumera todo el molde: 1, 2, 3...
        }
        tallaRepository.saveAllAndFlush(delMolde);
    }

    @Override
    public void mostrarTalla(Integer idTalla, boolean visible) {
        TallaLista t = talla(idTalla);
        t.setHabilitado(visible);
        tallaRepository.saveAndFlush(t);
    }

    @Override
    public void eliminarTalla(Integer idTalla) {
        TallaLista t = talla(idTalla);
        long usos = tallaRepository.usos(t.getMolde(), t.getNombre());
        if (usos > 0) {
            throw new ReglaDeNegocioException("La talla «" + t.getNombre() + "» ya se usó en " + usos
                    + (usos == 1 ? " lista" : " listas") + "; ocúltala en lugar de eliminarla");
        }
        tallaRepository.delete(t);
    }

    private TallaLista talla(Integer idTalla) {
        return tallaRepository.findById(idTalla)
                .orElseThrow(() -> new RecursoNoEncontradoException("Talla no encontrada: " + idTalla));
    }

    private static String nombreDeTalla(String nombre) {
        String n = limpiar(nombre);
        if (n == null) {
            throw new ReglaDeNegocioException("Escribe el nombre de la talla");
        }
        n = n.toUpperCase(Locale.ROOT);
        if (n.length() > 10) {
            throw new ReglaDeNegocioException("El nombre de la talla es muy largo (máximo 10 caracteres)");
        }
        if (n.contains("|")) {
            throw new ReglaDeNegocioException("El nombre de la talla no puede llevar «|»");
        }
        return n;
    }

    private Listas.Talla aTalla(TallaLista t) {
        return new Listas.Talla(t.getIdTalla(), MoldeLista.desdeBd(t.getMolde()).orElseThrow(), t.getNombre(), t.getOrden(),
                Boolean.TRUE.equals(t.getHabilitado()), tallaRepository.usos(t.getMolde(), t.getNombre()));
    }

    /**
     * Tallas que se pueden usar al confirmar: las visibles del catalogo y, al corregir, tambien las
     * que ya tenia la version anterior (aunque despues se hayan ocultado o renombrado). "Molde|talla".
     */
    private Set<String> tallasPermitidas(Integer idPedido) {
        Set<String> s = new HashSet<>();
        tallaRepository.todasEnOrden().stream().filter(t -> Boolean.TRUE.equals(t.getHabilitado()))
                .forEach(t -> s.add(MoldeLista.desdeBd(t.getMolde()).orElseThrow() + "|" + t.getNombre()));
        listaRepository.findFirstByPedido_IdPedidoOrderByVersionDesc(idPedido).ifPresent(anterior -> {
            anterior.getDetalles().forEach(d -> s.add(MoldeLista.desdeBd(d.getMolde()).orElseThrow() + "|" + d.getTalla()));
            anterior.getObservaciones().forEach(o -> s.add(MoldeLista.desdeBd(o.getMolde()).orElseThrow() + "|" + o.getTalla()));
        });
        return s;
    }

    /**
     * Orden de tallas por molde: todas las del catalogo (tambien las ocultas) en su orden y, al final,
     * las usadas que ya no estan en el catalogo (p. ej. renombradas despues de confirmar).
     */
    private Map<MoldeLista, List<String>> ordenDeTallas(List<Map.Entry<MoldeLista, String>> usadas) {
        Map<MoldeLista, List<String>> orden = new EnumMap<>(MoldeLista.class);
        for (MoldeLista m : MoldeLista.values()) {
            orden.put(m, new ArrayList<>());
        }
        tallaRepository.todasEnOrden().forEach(t -> orden.get(MoldeLista.desdeBd(t.getMolde()).orElseThrow()).add(t.getNombre()));
        for (Map.Entry<MoldeLista, String> u : usadas) {
            if (!orden.get(u.getKey()).contains(u.getValue())) {
                orden.get(u.getKey()).add(u.getValue());
            }
        }
        return orden;
    }

    @Override
    @Transactional(readOnly = true)
    public List<String> lineas() {
        return pedidoRepository.lineasUsadas();
    }

    @Override
    @Transactional(readOnly = true)
    public byte[] hojaDeTrabajoPdf(Integer idPedido, Integer version) {
        Listas.Lista l = version == null
                ? vigente(idPedido).orElseThrow(() -> new ReglaDeNegocioException("El pedido aún no tiene lista confirmada"))
                : version(idPedido, version);
        Pedido p = pedidoRepository.findById(idPedido).orElseThrow();
        Optional<Diseno> d = disenoRepository.findByPedido_IdPedido(idPedido);
        Archivos.Contenido imagen = d.map(Diseno::getArchivoMuestra)
                .map(a -> archivoService.leer(a.getIdArchivo())).orElse(null);
        HojaTrabajoPdf.Encabezado e = new HojaTrabajoPdf.Encabezado(p.getNroHoja(), p.getLinea(), p.getCliente().getNombre(),
                d.map(x -> ReglasComunes.nombre(x.getDisenador())).orElse(null), ReglasComunes.nombre(p.getAsesor()),
                p.getPrendasAEntregar(), p.getFechaEntregaEstimada());
        return hojaTrabajoPdf.generar(e, l, imagen);
    }

    // ------------------------------------------------------------------ conversion

    private Listas.Lista aLista(ListaConfirmada l) {
        Pedido p = l.getPedido();
        List<Listas.Celda> celdas = l.getDetalles().stream()
                .map(d -> new Listas.Celda(MoldeLista.desdeBd(d.getMolde()).orElseThrow(), d.getTalla(),
                        d.getTipoPrenda().getIdTipoPrenda(), d.getCantidad()))
                .toList();
        List<Listas.Observacion> obs = l.getObservaciones().stream()
                .map(o -> new Listas.Observacion(MoldeLista.desdeBd(o.getMolde()).orElseThrow(), o.getTalla(), o.getTexto()))
                .toList();
        // columnas: los tipos habilitados mas los que use esta version aunque luego se hayan deshabilitado
        Set<Integer> usados = celdas.stream().map(Listas.Celda::idTipoPrenda).collect(Collectors.toSet());
        List<Listas.TipoPrenda> tipos = tipoRepository.findAll().stream()
                .filter(t -> Boolean.TRUE.equals(t.getHabilitado()) || usados.contains(t.getIdTipoPrenda()))
                .sorted(Comparator.comparing(TipoPrendaLista::getOrden).thenComparing(TipoPrendaLista::getNombre))
                .map(t -> new Listas.TipoPrenda(t.getIdTipoPrenda(), t.getNombre()))
                .toList();
        List<Map.Entry<MoldeLista, String>> usadas = new ArrayList<>();
        celdas.forEach(c -> usadas.add(Map.entry(c.molde(), c.talla())));
        obs.forEach(o -> usadas.add(Map.entry(o.molde(), o.talla())));
        Archivo r = l.getArchivoRespaldo();
        return new Listas.Lista(l.getIdLista(), p.getIdPedido(), p.getNroHoja(), p.getNroHojaTrabajo(), l.getVersion(),
                l.getCoordinador().getNombre(), l.getFecha(), l.getTela(), l.getModelo(), l.getObservacionGeneral(),
                l.getMotivoCambio(), l.getTotalUnidades(), r == null ? null : r.getIdArchivo(),
                r == null ? null : r.getNombreOriginal(), celdas, obs, tipos, ordenDeTallas(usadas));
    }

    private Listas.PedidoLista aPedidoLista(Pedido p, ListaConfirmada vigente) {
        String modelo = p.getDetalles().stream()
                .map(d -> d.getVariante().getProducto().getNombre())
                .distinct().collect(Collectors.joining(", "));
        return new Listas.PedidoLista(p.getIdPedido(), p.getNroHoja(), p.getNroHojaTrabajo(), p.getCliente().getNombre(),
                p.getLinea(), ReglasComunes.nombre(p.getAsesor()), p.getPrendasAEntregar(), p.getFechaEntregaEstimada(),
                p.getEstadoPedido(), vigente == null ? 0 : vigente.getVersion(), vigente == null ? null : vigente.getFecha(),
                modelo.isEmpty() ? null : modelo);
    }

    private static String recortar(String s, int max) {
        return s == null || s.length() <= max ? s : s.substring(0, max);
    }
}
