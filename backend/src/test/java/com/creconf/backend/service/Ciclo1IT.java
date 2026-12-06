package com.creconf.backend.service;

import com.creconf.backend.IntegracionBase;
import com.creconf.backend.dto.ClienteRequest;
import com.creconf.backend.dto.InsumoResponse;
import com.creconf.backend.dto.TipoProductoRequest;
import com.creconf.backend.entity.DificultadProduccion;
import jakarta.validation.ConstraintViolationException;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Humo del Ciclo 1 contra la BD real: el Ciclo 1 se escribio sin poder
 * ejecutarse; esto confirma que sus mapeos y consultas funcionan.
 */
class Ciclo1IT extends IntegracionBase {

    @Autowired InsumoService insumoService;
    @Autowired TipoProductoService tipoProductoService;
    @Autowired ClienteService clienteService;

    @Test
    void alertasDeInsumo_detectanLosDelDemo() {
        assertThat(insumoService.listarConAlerta())
                .extracting(InsumoResponse::codigoSku)
                .containsExactly("SKU-TIN-001", "SKU-TEL-002"); // agotado primero
    }

    @Test
    void enumNativoTipoDificultad_seLeeYSeEscribe() {
        var t = tipoProductoService.crear(new TipoProductoRequest("Chaleco", "prueba", DificultadProduccion.Alta, 6));
        assertThat(tipoProductoService.buscarPorId(t.getIdTipoProducto()).getDificultadProduccion())
                .isEqualTo(DificultadProduccion.Alta);
    }

    @Test
    void validacionesDelDto_ahoraSeAplicanEnElServicio() {
        var sinDocumento = new ClienteRequest("Juan", null, " ", "Santa Cruz", null);
        assertThatThrownBy(() -> clienteService.registrar(sinDocumento))
                .isInstanceOf(ConstraintViolationException.class).hasMessageContaining("nroDocumento");
    }

    @Test
    void registrarCliente_yaNoCreaUsuario() {
        Integer usuariosAntes = jdbc.queryForObject("SELECT COUNT(*) FROM usuario", Integer.class);

        var c = clienteService.registrar(new ClienteRequest("Colegio La Salle", "591-700", "99887766", "Santa Cruz", null));

        assertThat(c.idCliente()).isNotNull();
        assertThat(c.idUsuario()).isNull();
        assertThat(c.email()).isNull();
        assertThat(clienteService.buscarPorId(c.idCliente()).nombre()).isEqualTo("Colegio La Salle");
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM usuario", Integer.class)).isEqualTo(usuariosAntes);
    }

    @Test
    void clientesDelDemo_quedanSinUsuario() {
        assertThat(clienteService.buscarPorId(idClientePorNombre("Carlos Medina")).idUsuario()).isNull();
        assertThat(clienteService.buscarPorId(idClientePorNombre("Club Deportivo Oriente")).email()).isNull();
    }

    @Test
    void buscarClientes_porNombreDocumentoOCiudad_yDeshabilitados() {
        var c = clienteService.registrar(new ClienteRequest("Colegio La Salle", null, "99887766", "Tarija", null));
        var pagina = org.springframework.data.domain.PageRequest.of(0, 50);

        assertThat(clienteService.buscar("salle", false, pagina).getContent()).extracting("idCliente").contains(c.idCliente());
        assertThat(clienteService.buscar("998877", false, pagina).getContent()).extracting("idCliente").contains(c.idCliente());
        assertThat(clienteService.buscar("TARIJA", false, pagina).getContent()).extracting("idCliente").containsExactly(c.idCliente());
        assertThat(clienteService.buscar("", false, pagina).getContent()).hasSizeGreaterThanOrEqualTo(3)
                .extracting("nombre").isSorted();

        clienteService.deshabilitar(c.idCliente());
        assertThat(clienteService.buscar("salle", false, pagina).getContent()).isEmpty();
        assertThat(clienteService.buscar("salle", true, pagina).getContent()).extracting("habilitado").containsExactly(false);
    }
}
