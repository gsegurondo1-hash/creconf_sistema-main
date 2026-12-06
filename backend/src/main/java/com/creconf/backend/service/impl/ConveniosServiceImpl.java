package com.creconf.backend.service.impl;

import com.creconf.backend.dto.ClienteResponse;
import com.creconf.backend.dto.Comerciales;
import com.creconf.backend.entity.Alianza;
import com.creconf.backend.entity.Cliente;
import com.creconf.backend.entity.Promocion;
import com.creconf.backend.exception.DuplicadoException;
import com.creconf.backend.exception.RecursoNoEncontradoException;
import com.creconf.backend.exception.ReglaDeNegocioException;
import com.creconf.backend.repository.AlianzaRepository;
import com.creconf.backend.repository.ClienteRepository;
import com.creconf.backend.repository.PromocionRepository;
import com.creconf.backend.repository.UsuarioRepository;
import com.creconf.backend.service.ClienteService;
import com.creconf.backend.service.ConveniosService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import org.springframework.validation.annotation.Validated;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;

@Service
@Validated
@RequiredArgsConstructor
@Transactional
public class ConveniosServiceImpl implements ConveniosService {

    private final PromocionRepository promocionRepository;
    private final AlianzaRepository alianzaRepository;
    private final ClienteRepository clienteRepository;
    private final UsuarioRepository usuarioRepository;
    private final ClienteService clienteService;
    private final Clock clock;

    // ------------------------------------------------------------------ promociones

    @Override
    public Comerciales.Promocion crearPromocion(Comerciales.PromocionRequest r, Integer idUsuario) {
        validar(r);
        Promocion p = Promocion.builder()
                .creadaPor(idUsuario == null ? null : usuarioRepository.getReferenceById(idUsuario))
                .build();
        copiar(r, p);
        return toPromocion(promocionRepository.saveAndFlush(p));
    }

    @Override
    public Comerciales.Promocion actualizarPromocion(Integer idPromocion, Comerciales.PromocionRequest r) {
        validar(r);
        Promocion p = promocion(idPromocion);
        copiar(r, p);
        return toPromocion(promocionRepository.saveAndFlush(p));
    }

    @Override
    public void habilitarPromocion(Integer idPromocion, boolean habilitada) {
        promocion(idPromocion).setHabilitada(habilitada);
    }

    @Override
    @Transactional(readOnly = true)
    public List<Comerciales.Promocion> promociones() {
        return promocionRepository.findAllByOrderByVigenteHastaDescNombreAsc().stream().map(this::toPromocion).toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<Comerciales.Promocion> promocionesVigentes() {
        return promociones().stream().filter(Comerciales.Promocion::vigente).toList();
    }

    private void validar(Comerciales.PromocionRequest r) {
        if (r.vigenteHasta().isBefore(r.vigenteDesde())) {
            throw new ReglaDeNegocioException("La promoción no puede terminar antes de empezar");
        }
        if ("Porcentaje".equals(r.tipoValor()) && r.valor().compareTo(BigDecimal.valueOf(100)) > 0) {
            throw new ReglaDeNegocioException("Un porcentaje no puede pasar de 100");
        }
    }

    private static void copiar(Comerciales.PromocionRequest r, Promocion p) {
        p.setNombre(r.nombre().trim());
        p.setTipoValor(r.tipoValor());
        p.setValor(r.valor());
        p.setSentido(r.sentido());
        p.setAplica(r.aplica());
        p.setVigenteDesde(r.vigenteDesde());
        p.setVigenteHasta(r.vigenteHasta());
    }

    private Promocion promocion(Integer id) {
        return promocionRepository.findById(id)
                .orElseThrow(() -> new RecursoNoEncontradoException("Promoción no encontrada: " + id));
    }

    private Comerciales.Promocion toPromocion(Promocion p) {
        return new Comerciales.Promocion(p.getIdPromocion(), p.getNombre(), p.getTipoValor(), p.getValor(), p.getSentido(),
                p.getAplica(), p.getVigenteDesde(), p.getVigenteHasta(), Boolean.TRUE.equals(p.getHabilitada()),
                p.vigenteEl(LocalDate.now(clock)));
    }

    // ------------------------------------------------------------------ alianzas

    @Override
    public Comerciales.Alianza crearAlianza(Comerciales.AlianzaRequest r) {
        validar(r, null);
        Alianza a = new Alianza();
        a.setHabilitada(true);
        copiar(r, a);
        return toAlianza(alianzaRepository.saveAndFlush(a));
    }

    @Override
    public Comerciales.Alianza actualizarAlianza(Integer idAlianza, Comerciales.AlianzaRequest r) {
        validar(r, idAlianza);
        Alianza a = alianza(idAlianza);
        copiar(r, a);
        return toAlianza(alianzaRepository.saveAndFlush(a));
    }

    @Override
    public void habilitarAlianza(Integer idAlianza, boolean habilitada) {
        alianza(idAlianza).setHabilitada(habilitada);
    }

    @Override
    @Transactional(readOnly = true)
    public List<Comerciales.Alianza> alianzas() {
        return alianzaRepository.findAllByOrderByNombreAsc().stream().map(this::toAlianza).toList();
    }

    @Override
    public ClienteResponse asignarAlianza(Integer idCliente, Integer idAlianza, Integer idUsuario) {
        Cliente c = clienteRepository.findById(idCliente)
                .orElseThrow(() -> new RecursoNoEncontradoException("Cliente no encontrado: " + idCliente));
        Alianza a = idAlianza == null ? null : alianza(idAlianza);
        if (a != null && !Boolean.TRUE.equals(a.getHabilitada())) {
            throw new ReglaDeNegocioException("La alianza «" + a.getNombre() + "» está deshabilitada");
        }
        c.setAlianza(a);
        c.setAlianzaAsignadaPor(idUsuario == null ? null : usuarioRepository.getReferenceById(idUsuario));
        c.setAlianzaAsignadaEn(OffsetDateTime.now(clock));
        clienteRepository.saveAndFlush(c);
        return clienteService.buscarPorId(idCliente);
    }

    private void validar(Comerciales.AlianzaRequest r, Integer idActual) {
        if (r.vigenteHasta() != null && r.vigenteHasta().isBefore(r.vigenteDesde())) {
            throw new ReglaDeNegocioException("La alianza no puede terminar antes de empezar");
        }
        alianzaRepository.findByNombreIgnoreCase(r.nombre().trim())
                .filter(otra -> !otra.getIdAlianza().equals(idActual))
                .ifPresent(otra -> {
                    throw new DuplicadoException("Ya existe la alianza «" + otra.getNombre() + "»");
                });
    }

    private static void copiar(Comerciales.AlianzaRequest r, Alianza a) {
        a.setNombre(r.nombre().trim());
        a.setPorcentaje(r.porcentaje());
        a.setVigenteDesde(r.vigenteDesde());
        a.setVigenteHasta(r.vigenteHasta());
        a.setObservacion(StringUtils.hasText(r.observacion()) ? r.observacion().trim() : null);
    }

    private Alianza alianza(Integer id) {
        return alianzaRepository.findById(id)
                .orElseThrow(() -> new RecursoNoEncontradoException("Alianza no encontrada: " + id));
    }

    private Comerciales.Alianza toAlianza(Alianza a) {
        return new Comerciales.Alianza(a.getIdAlianza(), a.getNombre(), a.getPorcentaje(), a.getVigenteDesde(),
                a.getVigenteHasta(), a.getObservacion(), Boolean.TRUE.equals(a.getHabilitada()),
                a.vigenteEl(LocalDate.now(clock)), a.getIdAlianza() == null ? 0 : clienteRepository.countByAlianza_IdAlianza(a.getIdAlianza()));
    }
}
