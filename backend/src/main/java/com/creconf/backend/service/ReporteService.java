package com.creconf.backend.service;

import jakarta.annotation.security.RolesAllowed;
import com.creconf.backend.seguridad.Roles;
import com.creconf.backend.dto.ReportesDto.*;
import jakarta.validation.constraints.NotNull;

import java.time.LocalDate;
import java.util.List;

/**
 * Panel gerencial. Lee las vistas y funciones de reporte de la BD (V3, V9,
 * V10), para que la logica de cada indicador viva en un solo lugar.
 */
public interface ReporteService {

    Dashboard dashboard();

    @RolesAllowed({Roles.ADMINISTRADOR})
    List<RankingAsesor> rankingAsesores();

    /**
     * CU33 (sexto ciclo): los {@code limite} clientes que mas compraron entre dos fechas (inclusive), de mayor a
     * menor monto. Cuentan los pedidos confirmados que no estan cancelados, por fecha de ingreso.
     */
    @RolesAllowed({Roles.ADMINISTRADOR})
    List<MejorCliente> mejoresClientes(@NotNull LocalDate desde, @NotNull LocalDate hasta,
                                       @jakarta.validation.constraints.Min(1) @jakarta.validation.constraints.Max(500) int limite);

    /** Doce filas (enero a diciembre) del año indicado: vendido vs cobrado. */
    @RolesAllowed({Roles.ADMINISTRADOR})
    List<VentaMensual> ventasMensuales(int anio);

    @RolesAllowed({Roles.ADMINISTRADOR})
    List<ProduccionPeriodo> produccionPeriodo(@NotNull LocalDate desde, @NotNull LocalDate hasta);

    @RolesAllowed({Roles.ADMINISTRADOR})
    List<RentabilidadProducto> rentabilidadProductos(int anio);

    /** Pedidos vivos sin cambio de estado hace mas de 3 dias. */
    @RolesAllowed({Roles.ADMINISTRADOR})
    List<PedidoEstancado> pedidosEstancados();

    /** Migraciones de Flyway aplicadas con exito (indicador de salud del sistema). */
    @RolesAllowed({Roles.ADMINISTRADOR})
    int migracionesAplicadas();
}
