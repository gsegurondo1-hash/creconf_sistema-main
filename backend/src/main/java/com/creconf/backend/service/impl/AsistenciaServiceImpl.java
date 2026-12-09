package com.creconf.backend.service.impl;

import com.creconf.backend.dto.Asistencias;
import com.creconf.backend.entity.Asistencia;
import com.creconf.backend.entity.Empleado;
import com.creconf.backend.exception.RecursoNoEncontradoException;
import com.creconf.backend.exception.ReglaDeNegocioException;
import com.creconf.backend.repository.AsistenciaRepository;
import com.creconf.backend.repository.EmpleadoRepository;
import com.creconf.backend.repository.UsuarioRepository;
import com.creconf.backend.service.AsistenciaService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import java.time.Clock;
import java.time.Duration;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static com.creconf.backend.service.impl.ReglasComunes.limpiar;

@Service
@Validated
@RequiredArgsConstructor
@Transactional
public class AsistenciaServiceImpl implements AsistenciaService {

    private final AsistenciaRepository asistenciaRepository;
    private final EmpleadoRepository empleadoRepository;
    private final UsuarioRepository usuarioRepository;
    private final Clock clock;

    @Override
    public Asistencias.Fila marcarEntrada(Integer idEmpleado, String observacion, Integer idUsuario) {
        Empleado e = empleadoRepository.findById(idEmpleado)
                .orElseThrow(() -> new RecursoNoEncontradoException("Empleado no encontrado: " + idEmpleado));
        if (!Boolean.TRUE.equals(e.getHabilitado())) {
            throw new ReglaDeNegocioException("El empleado " + ReglasComunes.nombre(e) + " está deshabilitado");
        }
        LocalDate hoy = LocalDate.now(clock);
        if (asistenciaRepository.existsByEmpleado_IdEmpleadoAndFecha(idEmpleado, hoy)) {
            throw new ReglaDeNegocioException(ReglasComunes.nombre(e) + " ya tiene la entrada marcada hoy");
        }
        String obs = limpiar(observacion);
        if (obs != null && obs.length() > 300) {
            throw new ReglaDeNegocioException("La observación es muy larga (máximo 300 letras)");
        }
        Asistencia a = Asistencia.builder().empleado(e).fecha(hoy).horaEntrada(OffsetDateTime.now(clock))
                .observacion(obs).registra(usuarioRepository.getReferenceById(idUsuario)).build();
        return aFila(asistenciaRepository.saveAndFlush(a));
    }

    @Override
    public Asistencias.Fila marcarSalida(Integer idAsistencia, Integer idUsuario) {
        Asistencia a = asistenciaRepository.findById(idAsistencia)
                .orElseThrow(() -> new RecursoNoEncontradoException("Asistencia no encontrada: " + idAsistencia));
        if (a.getHoraSalida() != null) {
            throw new ReglaDeNegocioException("La salida de " + ReglasComunes.nombre(a.getEmpleado())
                    + " ya fue marcada");
        }
        OffsetDateTime ahora = OffsetDateTime.now(clock);
        if (!ahora.isAfter(a.getHoraEntrada())) {
            throw new ReglaDeNegocioException("La salida debe ser posterior a la entrada");
        }
        a.setHoraSalida(ahora);
        return aFila(asistenciaRepository.saveAndFlush(a));
    }

    @Override
    @Transactional(readOnly = true)
    public List<Asistencias.Fila> listar(LocalDate desde, LocalDate hasta, Integer idEmpleado) {
        validarPeriodo(desde, hasta);
        return asistenciaRepository.delPeriodo(desde, hasta, idEmpleado).stream().map(this::aFila).toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<Asistencias.Resumen> resumen(LocalDate desde, LocalDate hasta) {
        validarPeriodo(desde, hasta);
        Map<Integer, long[]> acumulado = new LinkedHashMap<>(); // [dias, minutos, sinSalida]
        Map<Integer, Asistencia> muestra = new LinkedHashMap<>();
        for (Asistencia a : asistenciaRepository.delPeriodo(desde, hasta, null)) {
            Integer id = a.getEmpleado().getIdEmpleado();
            long[] acc = acumulado.computeIfAbsent(id, k -> new long[3]);
            muestra.putIfAbsent(id, a);
            if (a.getHoraSalida() == null) {
                acc[2]++;
            } else {
                acc[0]++;
                acc[1] += minutos(a);
            }
        }
        return acumulado.entrySet().stream()
                .map(en -> {
                    Empleado e = muestra.get(en.getKey()).getEmpleado();
                    long[] acc = en.getValue();
                    return new Asistencias.Resumen(en.getKey(), ReglasComunes.nombre(e), e.getAreaResponsable(),
                            acc[0], acc[1], acc[2]);
                })
                .sorted((x, y) -> x.empleado().compareToIgnoreCase(y.empleado()))
                .toList();
    }

    private static void validarPeriodo(LocalDate desde, LocalDate hasta) {
        if (hasta.isBefore(desde)) {
            throw new ReglaDeNegocioException("La fecha final no puede ser anterior a la inicial");
        }
    }

    private static long minutos(Asistencia a) {
        return Duration.between(a.getHoraEntrada(), a.getHoraSalida()).toMinutes();
    }

    private Asistencias.Fila aFila(Asistencia a) {
        Empleado e = a.getEmpleado();
        return new Asistencias.Fila(a.getIdAsistencia(), e.getIdEmpleado(), ReglasComunes.nombre(e),
                e.getAreaResponsable(), a.getFecha(), a.getHoraEntrada(), a.getHoraSalida(), a.getObservacion(),
                a.getHoraSalida() == null ? null : minutos(a));
    }
}
