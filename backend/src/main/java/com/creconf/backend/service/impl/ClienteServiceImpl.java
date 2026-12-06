package com.creconf.backend.service.impl;

import com.creconf.backend.dto.ClienteRequest;
import com.creconf.backend.dto.ClienteResponse;
import com.creconf.backend.entity.Cliente;
import com.creconf.backend.entity.Usuario;
import com.creconf.backend.exception.DuplicadoException;
import com.creconf.backend.exception.RecursoNoEncontradoException;
import com.creconf.backend.exception.ReglaDeNegocioException;
import com.creconf.backend.repository.ClienteRepository;
import com.creconf.backend.repository.UsuarioRepository;
import com.creconf.backend.service.ClienteService;
import jakarta.persistence.EntityManager;
import jakarta.persistence.criteria.Predicate;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import java.time.Clock;
import java.time.LocalDate;
import java.time.Month;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

@Service
@Validated
@RequiredArgsConstructor
@Transactional
public class ClienteServiceImpl implements ClienteService {

    /** Cumpleaños mas antiguo que se acepta (igual que el CHECK de V17). */
    static final LocalDate CUMPLEANOS_MINIMO = LocalDate.of(1900, 1, 1);

    private final ClienteRepository clienteRepository;
    private final UsuarioRepository usuarioRepository;
    private final EntityManager entityManager;
    private final Clock clock;

    @Override
    public ClienteResponse registrar(ClienteRequest request) {
        return registrar(request, null);
    }

    @Override
    public ClienteResponse registrar(ClienteRequest request, Integer idUsuarioRegistra) {
        String documento = request.nroDocumento().trim().replaceAll("\\s+", " ").toUpperCase(java.util.Locale.ROOT);
        if (clienteRepository.existeDocumentoNormalizado(documento.replaceAll("[\\s.-]", ""))) {
            throw new DuplicadoException("Ya existe un cliente con el documento " + documento
                    + " (se compara sin espacios, puntos ni guiones)");
        }
        validarCumpleanos(request.fechaNacimiento());
        Usuario registrador = idUsuarioRegistra == null ? null
                : usuarioRepository.findById(idUsuarioRegistra)
                        .orElseThrow(() -> new RecursoNoEncontradoException("Usuario no encontrado: " + idUsuarioRegistra));

        Cliente cliente = Cliente.builder()
                .nombre(request.nombre())
                .telefono(request.telefono())
                .nroDocumento(documento)
                .ciudad(request.ciudad())
                .fechaNacimiento(request.fechaNacimiento())
                .registradoPor(registrador)
                .habilitado(true)
                .build();

        clienteRepository.saveAndFlush(cliente);
        entityManager.refresh(cliente);   // "Cliente desde" lo pone la base (V17)
        return toResponse(cliente);
    }

    @Override
    @Transactional(readOnly = true)
    public ClienteResponse buscarPorId(Integer idCliente) {
        return toResponse(obtener(idCliente));
    }

    @Override
    @Transactional(readOnly = true)
    public Page<ClienteResponse> listar(Pageable pageable) {
        return clienteRepository.findByHabilitadoTrue(pageable).map(this::toResponse);
    }

    @Override
    @Transactional(readOnly = true)
    public Page<ClienteResponse> buscar(String texto, boolean incluirDeshabilitados, Pageable pageable) {
        Specification<Cliente> filtro = (raiz, consulta, cb) -> {
            List<Predicate> condiciones = new ArrayList<>();
            if (!incluirDeshabilitados) {
                condiciones.add(cb.isTrue(raiz.get("habilitado")));
            }
            if (texto != null && !texto.isBlank()) {
                String patron = "%" + texto.trim().toLowerCase(Locale.ROOT) + "%";
                condiciones.add(cb.or(
                        cb.like(cb.lower(raiz.get("nombre")), patron),
                        cb.like(cb.lower(raiz.get("nroDocumento")), patron),
                        cb.like(cb.lower(raiz.get("ciudad")), patron)));
            }
            return cb.and(condiciones.toArray(Predicate[]::new));
        };
        Pageable porNombre = PageRequest.of(pageable.getPageNumber(), pageable.getPageSize(), Sort.by("nombre"));
        return clienteRepository.findAll(filtro, porNombre).map(this::toResponse);
    }

    @Override
    @Transactional(readOnly = true)
    public Page<ClienteResponse> buscarPorNombre(String nombre, Pageable pageable) {
        return clienteRepository.findByHabilitadoTrueAndNombreContainingIgnoreCase(nombre, pageable)
                .map(this::toResponse);
    }

    @Override
    @Transactional(readOnly = true)
    public Page<ClienteResponse> buscarPorCiudad(String ciudad, Pageable pageable) {
        return clienteRepository.findByHabilitadoTrueAndCiudadIgnoreCase(ciudad, pageable)
                .map(this::toResponse);
    }

    @Override
    public ClienteResponse actualizarDatos(Integer idCliente, ClienteRequest datos) {
        Cliente cliente = obtener(idCliente);
        validarCumpleanos(datos.fechaNacimiento());
        cliente.setNombre(datos.nombre());
        cliente.setTelefono(datos.telefono());
        cliente.setCiudad(datos.ciudad());
        cliente.setFechaNacimiento(datos.fechaNacimiento());
        return toResponse(clienteRepository.save(cliente));
    }

    @Override
    @Transactional(readOnly = true)
    public List<ClienteResponse> cumpleanosDeHoy() {
        LocalDate hoy = LocalDate.now(clock);
        // quien nacio un 29 de febrero lo festeja el 28 cuando el año no es bisiesto
        boolean incluir29Feb = hoy.getMonth() == Month.FEBRUARY && hoy.getDayOfMonth() == 28 && !hoy.isLeapYear();
        return clienteRepository.cumpleanerosDelMes(hoy.getMonthValue()).stream()
                .filter(c -> c.getFechaNacimiento().getDayOfMonth() == hoy.getDayOfMonth()
                        || (incluir29Feb && c.getFechaNacimiento().getDayOfMonth() == 29))
                .map(this::toResponse)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<ClienteResponse> cumpleanosDelMes(int mes) {
        if (mes < 1 || mes > 12) {
            throw new ReglaDeNegocioException("Elige un mes del 1 al 12");
        }
        return clienteRepository.cumpleanerosDelMes(mes).stream().map(this::toResponse).toList();
    }

    @Override
    public void deshabilitar(Integer idCliente) {
        Cliente cliente = obtener(idCliente);
        cliente.setHabilitado(false);
        clienteRepository.save(cliente);
    }

    @Override
    public void habilitar(Integer idCliente) {
        Cliente cliente = obtener(idCliente);
        cliente.setHabilitado(true);
        clienteRepository.save(cliente);
    }

    /** El cumpleaños es opcional; si viene, no puede ser hoy, ni futuro, ni anterior a 1900. */
    private void validarCumpleanos(LocalDate fecha) {
        if (fecha == null) {
            return;
        }
        if (!fecha.isBefore(LocalDate.now(clock))) {
            throw new ReglaDeNegocioException("El cumpleaños debe ser una fecha pasada");
        }
        if (fecha.isBefore(CUMPLEANOS_MINIMO)) {
            throw new ReglaDeNegocioException("Revisa el año del cumpleaños: no puede ser anterior a 1900");
        }
    }

    private Cliente obtener(Integer idCliente) {
        return clienteRepository.findById(idCliente)
                .orElseThrow(() -> new RecursoNoEncontradoException("Cliente no encontrado: " + idCliente));
    }

    private ClienteResponse toResponse(Cliente c) {
        Usuario u = c.getUsuario(); // null salvo clientes con cuenta de portal (futuro)
        Usuario registrador = c.getRegistradoPor();
        return new ClienteResponse(
                c.getIdCliente(), u != null ? u.getIdUsuario() : null, c.getNombre(), c.getTelefono(),
                c.getNroDocumento(), c.getCiudad(), u != null ? u.getEmail() : null, c.getHabilitado(),
                c.getFechaNacimiento(), c.getFechaRegistro(), registrador != null ? registrador.getNombre() : null,
                c.getAlianza() == null ? null : c.getAlianza().getIdAlianza(),
                c.getAlianza() == null ? null : c.getAlianza().getNombre(),
                c.getAlianza() == null ? null : c.getAlianza().getPorcentaje()
        );
    }
}
