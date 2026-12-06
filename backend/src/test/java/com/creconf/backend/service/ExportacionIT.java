package com.creconf.backend.service;

import com.creconf.backend.IntegracionBase;
import com.creconf.backend.dto.Exportacion.Columna;
import com.creconf.backend.dto.Exportacion.Formato;
import com.creconf.backend.dto.Exportacion.Tabla;
import com.creconf.backend.exception.ReglaDeNegocioException;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.io.IOException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Descargas en PDF y hoja de calculo: archivos validos, valores reales, sin formulas, topes y rastro en la bitacora. */
class ExportacionIT extends IntegracionBase {

    @Autowired
    ExportacionService exportacion;

    private Tabla ejemplo(int filas) {
        List<List<Object>> datos = new ArrayList<>();
        for (int i = 0; i < filas; i++) {
            datos.add(Arrays.asList("Cliente " + i, i, new BigDecimal("1234.50"), LocalDate.of(2026, 11, 1),
                    OffsetDateTime.of(2026, 11, 1, 14, 30, 0, 0, ZoneOffset.ofHours(-4)), null));
        }
        return new Tabla("Ventas de prueba", "Noviembre",
                List.of(Columna.texto("Cliente"), Columna.entero("Pedidos"), Columna.dinero("Vendido"),
                        Columna.fecha("Fecha"), Columna.fechaHora("Registrado"), Columna.texto("Nota")), datos);
    }

    @Test
    void laHojaDeCalculoEsUnXlsxConNumerosRealesYQuedaEnLaBitacora() throws IOException {
        Integer admin = idUsuarioPorEmail(ADMIN);
        byte[] xlsx = exportacion.exportar(ejemplo(3), Formato.XLSX, admin);

        String hoja = entrada(xlsx, "xl/worksheets/sheet1.xml");
        assertThat(hoja).contains("t=\"n\"><v>1234.50</v>");  // el monto es un numero (se puede sumar)
        assertThat(hoja).contains("t=\"n\"><v>46327.0</v>");  // la fecha 01/11/2026 es fecha real de Excel
        assertThat(hoja).contains("autoFilter");               // filtros en el encabezado
        assertThat(hoja).contains("pane");                     // encabezado fijo
        assertThat(hoja).doesNotContain("<f>");                // ninguna formula

        Long registros = jdbc.queryForObject("""
                SELECT COUNT(*) FROM bitacora WHERE accion = 'SEGURIDAD' AND id_usuario = ?
                  AND datos_nuevos ->> 'mensaje' = 'Descargó «Ventas de prueba» (hoja de cálculo, 3 filas)'""",
                Long.class, admin);
        assertThat(registros).isEqualTo(1);
    }

    @Test
    void unTextoQueEmpiezaConIgualQuedaComoTextoYNoComoFormula() throws IOException {
        Tabla peligrosa = new Tabla("Clientes", null, List.of(Columna.texto("Nombre")),
                List.of(List.of("=HYPERLINK(\"http://malo\",\"clic\")"), List.of("+1+1"), List.of("@SUMA(A1)")));
        byte[] xlsx = exportacion.exportar(peligrosa, Formato.XLSX, idUsuarioPorEmail(ADMIN));
        assertThat(entrada(xlsx, "xl/worksheets/sheet1.xml")).doesNotContain("<f>");
        assertThat(entrada(xlsx, "xl/sharedStrings.xml")).contains("HYPERLINK");
    }

    @Test
    void elPdfEsValidoYTieneVariasPaginasSiHayMuchasFilas() {
        byte[] pdf = exportacion.exportar(ejemplo(200), Formato.PDF, idUsuarioPorEmail(ADMIN));
        String texto = new String(pdf, StandardCharsets.ISO_8859_1);
        assertThat(texto).startsWith("%PDF-");
        assertThat(texto.split("/Type\\s*/Page[^s]").length - 1).isGreaterThan(1);
    }

    @Test
    void losTopesAvisanEnVezDeAgotarLaMemoria() {
        Integer admin = idUsuarioPorEmail(ADMIN);
        assertThatThrownBy(() -> exportacion.exportar(ejemplo(ExportacionService.MAX_FILAS_PDF + 1), Formato.PDF, admin))
                .isInstanceOf(ReglaDeNegocioException.class).hasMessageContaining("hoja de cálculo");
        Long registros = jdbc.queryForObject("SELECT COUNT(*) FROM bitacora WHERE accion = 'SEGURIDAD' AND id_usuario = ?"
                + " AND datos_nuevos ->> 'mensaje' LIKE 'Descargó%'", Long.class, admin);
        assertThat(registros).isZero(); // lo que no se descargo no queda como descarga
    }

    @Test
    void elNombreDelArchivoNoLlevaTildesNiEspacios() {
        String nombre = exportacion.nombreArchivo("Producción del período", Formato.XLSX);
        assertThat(nombre).matches("produccion-del-periodo_\\d{4}-\\d{2}-\\d{2}\\.xlsx");
    }

    /** Lee el zip por su indice central, como Excel y Google Sheets (FastExcel escribe en flujo). */
    private static String entrada(byte[] zip, String nombre) throws IOException {
        Path tmp = Files.createTempFile("exportacion", ".xlsx");
        try {
            Files.write(tmp, zip);
            try (ZipFile z = new ZipFile(tmp.toFile())) {
                ZipEntry e = z.getEntry(nombre);
                if (e == null) {
                    throw new AssertionError("El .xlsx no trae " + nombre);
                }
                return new String(z.getInputStream(e).readAllBytes(), StandardCharsets.UTF_8);
            }
        } finally {
            Files.deleteIfExists(tmp);
        }
    }
}
