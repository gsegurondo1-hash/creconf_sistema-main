package com.creconf.backend.service.impl;

import com.creconf.backend.dto.Salidas;
import com.creconf.backend.entity.*;
import com.creconf.backend.exception.RecursoNoEncontradoException;
import com.creconf.backend.exception.ReglaDeNegocioException;
import com.creconf.backend.repository.*;
import com.creconf.backend.service.SalidaTallerService;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import java.time.Clock;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.temporal.ChronoUnit;
import java.util.*;
import java.util.stream.Stream;

import static com.creconf.backend.service.impl.ReglasComunes.limpiar;

@Service
@Validated
@RequiredArgsConstructor
@Transactional
public class SalidaTallerServiceImpl implements SalidaTallerService {

    private static final List<String> TIPOS = List.of(SalidaTaller.MUESTRA, SalidaTaller.TALLAJE, SalidaTaller.OTRO);
    /** Cualquier area del personal puede ser encargada o recibir (el taller, Ventas, Almacen...). */
    private static final Set<String> PERSONAL = Set.of("Gerencia", "Ventas", "Diseño", "Producción", "Almacén",
            "Coordinación de listas");

    private final SalidaTallerRepository salidaRepository;
    private final ClienteRepository clienteRepository;
    private final EmpleadoRepository empleadoRepository;
    private final UsuarioRepository usuarioRepository;
    private final TallaListaRepository tallaRepository;
    private final Clock clock;

    @Override
    public List<String> tipos() {
        return TIPOS;
    }

    @Override
    public Salidas.Salida registrar(Salidas.Registrar d, Integer idUsuario) {
        if (d.tipo() == null || !TIPOS.contains(d.tipo())) {
            throw new ReglaDeNegocioException("Elige qué sale: muestra, tallaje u otro");
        }
        LocalDate hoy = LocalDate.now(clock);
        if (d.fechaCompromiso() == null) {
            throw new ReglaDeNegocioException("Indica la fecha comprometida de devolución");
        }
        if (d.fechaCompromiso().isBefore(hoy)) {
            throw new ReglaDeNegocioException("La fecha comprometida de devolución no puede ser anterior a hoy");
        }
        boolean aCliente = !SalidaTaller.OTRO.equals(d.tipo());
        Cliente cliente = null;
        if (d.idCliente() != null) {
            cliente = clienteRepository.findById(d.idCliente())
                    .orElseThrow(() -> new RecursoNoEncontradoException("Cliente no encontrado: " + d.idCliente()));
        } else if (aCliente) {
            throw new ReglaDeNegocioException("Elige el cliente al que se presta " + (SalidaTaller.MUESTRA.equals(d.tipo())
                    ? "la muestra" : "el tallaje"));
        }
        if (d.idEncargado() == null) {
            throw new ReglaDeNegocioException("Elige quién es el encargado de la salida");
        }
        Empleado encargado = ReglasComunes.empleadoActivoDeArea(empleadoRepository, d.idEncargado(), PERSONAL, "encargado");
        Empleado asesor = d.idAsesor() == null ? null
                : ReglasComunes.empleadoActivoDeArea(empleadoRepository, d.idAsesor(), Set.of("Ventas", "Gerencia"), "asesor");

        List<Salidas.Prenda> prendas = prendasValidas(d.prendas());
        String descripcion = limpiar(d.descripcion());
        if (prendas.isEmpty() && (aCliente || descripcion == null)) {
            throw new ReglaDeNegocioException(aCliente
                    ? "Anota las prendas o tallas que se prestan (molde, talla, prenda y cantidad)"
                    : "Anota qué sale del taller (prendas o una descripción)");
        }

        String prefijo = "SAL-" + hoy.getYear() + "-";
        SalidaTaller s = SalidaTaller.builder()
                .nroSalida(prefijo + String.format("%04d", salidaRepository.ultimoCorrelativo(prefijo + "%") + 1))
                .tipo(d.tipo()).fechaSalida(OffsetDateTime.now(clock)).cliente(cliente).asesor(asesor).encargado(encargado)
                .descripcion(descripcion).observacion(limpiar(d.observacion())).fechaCompromiso(d.fechaCompromiso())
                .registra(usuarioRepository.getReferenceById(idUsuario))
                .build();
        for (Salidas.Prenda p : prendas) {
            s.getDetalles().add(SalidaTallerDetalle.builder().salida(s).molde(p.molde().getValorBd()).talla(p.talla())
                    .prenda(p.prenda()).cantidad(p.cantidad()).build());
        }
        return aSalida(salidaRepository.saveAndFlush(s));
    }

    /** Quita las filas vacias, valida talla (del catalogo del molde), prenda y cantidad. */
    private List<Salidas.Prenda> prendasValidas(List<Salidas.Prenda> prendas) {
        Set<String> tallas = new HashSet<>();
        tallaRepository.todasEnOrden().forEach(t -> tallas.add(t.getMolde() + "|" + t.getNombre()));
        List<Salidas.Prenda> r = new ArrayList<>();
        for (Salidas.Prenda p : prendas == null ? List.<Salidas.Prenda>of() : prendas) {
            if (p == null || p.cantidad() == 0) {
                continue;
            }
            if (p.cantidad() < 0) {
                throw new ReglaDeNegocioException("Las cantidades no pueden ser negativas");
            }
            if (p.molde() == null || p.talla() == null || !tallas.contains(p.molde().getValorBd() + "|" + p.talla())) {
                throw new ReglaDeNegocioException("La talla «" + p.talla() + "» no está en el molde "
                        + (p.molde() == null ? "?" : p.molde().getValorBd()));
            }
            String prenda = limpiar(p.prenda());
            if (prenda == null) {
                throw new ReglaDeNegocioException("Indica qué prenda sale (p. ej. Conjunto, Polera)");
            }
            if (prenda.length() > 80) {
                throw new ReglaDeNegocioException("El nombre de la prenda es muy largo (máximo 80 letras)");
            }
            r.add(new Salidas.Prenda(p.molde(), p.talla(), prenda, p.cantidad()));
        }
        return r;
    }

    @Override
    public Salidas.Salida devolver(Salidas.Devolver d) {
        SalidaTaller s = obtener(d.idSalida());
        if (s.getFechaDevolucion() != null) {
            throw new ReglaDeNegocioException("La salida " + s.getNroSalida() + " ya se devolvió");
        }
        if (d.idEmpleadoRecibe() == null) {
            throw new ReglaDeNegocioException("Indica quién recibe la devolución en el taller");
        }
        Empleado recibe = ReglasComunes.empleadoActivoDeArea(empleadoRepository, d.idEmpleadoRecibe(), PERSONAL,
                "quien recibe la devolución");
        String devueltoPor = limpiar(d.devueltoPor());
        if (devueltoPor != null && devueltoPor.length() > 150) {
            devueltoPor = devueltoPor.substring(0, 150);
        }
        s.setFechaDevolucion(OffsetDateTime.now(clock));
        s.setRecibe(recibe);
        s.setDevueltoPor(devueltoPor);
        s.setObservacionDevolucion(limpiar(d.observacion()));
        return aSalida(salidaRepository.saveAndFlush(s));
    }

    @Override
    @Transactional(readOnly = true)
    public List<Salidas.Salida> listar(EstadoSalida estado, String texto) {
        Stream<SalidaTaller> base = estado == EstadoSalida.DEVUELTO
                ? salidaRepository.findAllByOrderByFechaSalidaDesc(PageRequest.of(0, 500)).stream()
                        .filter(s -> s.getFechaDevolucion() != null)
                : salidaRepository.findByFechaDevolucionIsNullOrderByFechaCompromisoAscIdSalidaAsc().stream();
        String t = limpiar(texto) == null ? null : texto.trim().toLowerCase(Locale.ROOT);
        return base.map(this::aSalida)
                .filter(s -> estado == null || estado == EstadoSalida.DEVUELTO || s.estado() == estado)
                .filter(s -> t == null || (s.nroSalida() + " " + Objects.toString(s.cliente(), "") + " "
                        + Objects.toString(s.descripcion(), "") + " " + s.resumen()).toLowerCase(Locale.ROOT).contains(t))
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public Salidas.Salida buscar(Integer idSalida) {
        return aSalida(obtener(idSalida));
    }

    @Override
    @Transactional(readOnly = true)
    public Salidas.Conteo conteo() {
        LocalDate hoy = LocalDate.now(clock);
        long pendientes = salidaRepository.findByFechaDevolucionIsNullOrderByFechaCompromisoAscIdSalidaAsc().size();
        return new Salidas.Conteo(pendientes, salidaRepository.vencenHoy(hoy), salidaRepository.vencidas(hoy));
    }

    private SalidaTaller obtener(Integer idSalida) {
        return salidaRepository.findById(idSalida)
                .orElseThrow(() -> new RecursoNoEncontradoException("Salida no encontrada: " + idSalida));
    }

    private Salidas.Salida aSalida(SalidaTaller s) {
        LocalDate hoy = LocalDate.now(clock);
        EstadoSalida estado = EstadoSalida.de(s.getFechaDevolucion() != null, s.getFechaCompromiso(), hoy);
        long atraso = estado == EstadoSalida.VENCIDO ? ChronoUnit.DAYS.between(s.getFechaCompromiso(), hoy) : 0;
        List<Salidas.Prenda> prendas = s.getDetalles().stream()
                .map(x -> new Salidas.Prenda(MoldeLista.desdeBd(x.getMolde()).orElseThrow(), x.getTalla(), x.getPrenda(), x.getCantidad()))
                .toList();
        return new Salidas.Salida(s.getIdSalida(), s.getNroSalida(), s.getTipo(), s.getFechaSalida(),
                s.getCliente() == null ? null : s.getCliente().getIdCliente(),
                s.getCliente() == null ? null : s.getCliente().getNombre(),
                s.getAsesor() == null ? null : ReglasComunes.nombre(s.getAsesor()), ReglasComunes.nombre(s.getEncargado()),
                s.getDescripcion(), s.getObservacion(), s.getFechaCompromiso(), estado, atraso, prendas, s.getFechaDevolucion(),
                s.getRecibe() == null ? null : ReglasComunes.nombre(s.getRecibe()), s.getDevueltoPor(),
                s.getObservacionDevolucion(), s.getRegistra().getNombre());
    }
}
