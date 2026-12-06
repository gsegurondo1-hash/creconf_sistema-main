package com.creconf.backend.service.impl;

import com.creconf.backend.config.TiempoConfig;
import com.creconf.backend.dto.Exportacion.Columna;
import com.creconf.backend.dto.Exportacion.Formato;
import com.creconf.backend.dto.Exportacion.Tabla;
import com.creconf.backend.dto.Exportacion.Tipo;
import com.creconf.backend.exception.ReglaDeNegocioException;
import com.creconf.backend.service.BitacoraService;
import com.creconf.backend.service.ExportacionService;
import com.lowagie.text.Document;
import com.lowagie.text.Element;
import com.lowagie.text.Font;
import com.lowagie.text.FontFactory;
import com.lowagie.text.PageSize;
import com.lowagie.text.Paragraph;
import com.lowagie.text.Phrase;
import com.lowagie.text.Rectangle;
import com.lowagie.text.pdf.ColumnText;
import com.lowagie.text.pdf.PdfPCell;
import com.lowagie.text.pdf.PdfPTable;
import com.lowagie.text.pdf.PdfPageEventHelper;
import com.lowagie.text.pdf.PdfWriter;
import lombok.RequiredArgsConstructor;
import org.dhatim.fastexcel.Workbook;
import org.dhatim.fastexcel.Worksheet;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import java.awt.Color;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.math.BigDecimal;
import java.text.Normalizer;
import java.text.NumberFormat;
import java.time.Clock;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

@Service
@Validated
@RequiredArgsConstructor
public class ExportacionServiceImpl implements ExportacionService {

    private static final Locale BOLIVIA = Locale.forLanguageTag("es-BO");
    private static final DateTimeFormatter FECHA = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private static final DateTimeFormatter FECHA_HORA = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");
    /** Lila muy suave de la marca para el encabezado (se imprime bien en blanco y negro). */
    private static final String ENCABEZADO_XLSX = "EDE3F5";
    private static final Color ENCABEZADO_PDF = new Color(0xED, 0xE3, 0xF5);

    private final BitacoraService bitacoraService;
    private final Clock clock;

    @Override
    @Transactional
    public byte[] exportar(Tabla tabla, Formato formato, Integer idUsuario) {
        int filas = tabla.filas().size();
        if (formato == Formato.PDF && filas > MAX_FILAS_PDF) {
            throw new ReglaDeNegocioException("Son " + filas + " filas: en PDF caben hasta " + MAX_FILAS_PDF
                    + ". Descarga la hoja de cálculo o filtra menos datos.");
        }
        if (filas > MAX_FILAS_XLSX) {
            throw new ReglaDeNegocioException("Son " + filas + " filas: se descargan hasta " + MAX_FILAS_XLSX
                    + ". Filtra por fechas o por estado.");
        }
        ZonedDateTime ahora = ZonedDateTime.now(clock).withZoneSameInstant(TiempoConfig.ZONA_BOLIVIA);
        byte[] archivo = formato == Formato.PDF ? pdf(tabla, ahora) : xlsx(tabla, ahora);

        Map<String, Object> detalle = new LinkedHashMap<>();
        detalle.put("titulo", tabla.titulo());
        detalle.put("formato", formato.extension);
        detalle.put("filas", filas);
        if (tabla.subtitulo() != null && !tabla.subtitulo().isBlank()) {
            detalle.put("filtros", tabla.subtitulo());
        }
        bitacoraService.registrarSeguridad(idUsuario, null, "Descargó «" + tabla.titulo() + "» ("
                + (formato == Formato.PDF ? "PDF" : "hoja de cálculo") + ", " + filas + " filas)", detalle);
        return archivo;
    }

    @Override
    public String nombreArchivo(String titulo, Formato formato) {
        String base = Normalizer.normalize(titulo, Normalizer.Form.NFD).replaceAll("\\p{M}", "")
                .toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", "-").replaceAll("(^-+|-+$)", "");
        return (base.isEmpty() ? "creconf" : base) + "_" + LocalDate.now(clock) + "." + formato.extension;
    }

    // ------------------------------------------------------------------ hoja de calculo (.xlsx)

    private byte[] xlsx(Tabla t, ZonedDateTime ahora) {
        try (ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Workbook libro = new Workbook(out, "CRECONF", "1.0");
            Worksheet hoja = libro.newWorksheet(nombreHoja(t.titulo()));
            hoja.value(0, 0, t.titulo());
            hoja.style(0, 0).bold().fontSize(14).set();
            hoja.value(1, 0, conFiltros(t.subtitulo()) + "Generado el " + ahora.format(FECHA_HORA));
            int cab = 3;
            List<Columna> cols = t.columnas();
            int[] ancho = new int[cols.size()];
            for (int c = 0; c < cols.size(); c++) {
                hoja.value(cab, c, cols.get(c).nombre());
                hoja.style(cab, c).bold().fillColor(ENCABEZADO_XLSX).wrapText(true).set();
                ancho[c] = cols.get(c).nombre().length();
            }
            for (int f = 0; f < t.filas().size(); f++) {
                List<Object> fila = t.filas().get(f);
                for (int c = 0; c < cols.size(); c++) {
                    Object v = c < fila.size() ? fila.get(c) : null;
                    celdaXlsx(hoja, cab + 1 + f, c, v, cols.get(c).tipo());
                    if (f < 500) { // el ancho con las primeras filas basta y no recorre 50 mil textos
                        ancho[c] = Math.max(ancho[c], textoPlano(v, cols.get(c).tipo()).length());
                    }
                }
            }
            for (int c = 0; c < cols.size(); c++) {
                hoja.width(c, Math.min(60, Math.max(10, ancho[c] + 2)));
            }
            hoja.freezePane(0, cab + 1);
            if (!t.filas().isEmpty() && !cols.isEmpty()) {
                hoja.setAutoFilter(cab, 0, cab + t.filas().size(), cols.size() - 1);
            }
            libro.finish();
            return out.toByteArray();
        } catch (IOException e) {
            throw new UncheckedIOException("No se pudo escribir la hoja de cálculo", e);
        }
    }

    /** Numeros y fechas como VALORES (para sumar y ordenar); el texto siempre como texto, nunca como formula. */
    private static void celdaXlsx(Worksheet hoja, int f, int c, Object v, Tipo tipo) {
        if (v == null) {
            return;
        }
        if (v instanceof Number n && tipo != Tipo.TEXTO) {
            hoja.value(f, c, n);
            String formato = switch (tipo) {
                case DINERO -> "#,##0.00";
                case PORCENTAJE -> "0.00\"%\"";
                case ENTERO -> "0";
                default -> "#,##0.##";
            };
            hoja.style(f, c).format(formato).set();
        } else if (v instanceof LocalDate d) {
            hoja.value(f, c, d);
            hoja.style(f, c).format("dd/mm/yyyy").set();
        } else if (v instanceof OffsetDateTime odt) {
            hoja.value(f, c, odt.atZoneSameInstant(TiempoConfig.ZONA_BOLIVIA).toLocalDateTime());
            hoja.style(f, c).format("dd/mm/yyyy hh:mm").set();
        } else {
            hoja.value(f, c, String.valueOf(v));
        }
    }

    /** Excel limita el nombre de la hoja a 31 caracteres y prohibe algunos signos. */
    static String nombreHoja(String titulo) {
        StringBuilder sb = new StringBuilder();
        for (char ch : titulo.toCharArray()) {
            sb.append("[]:*?/\\'".indexOf(ch) >= 0 ? ' ' : ch);
        }
        String n = sb.toString().trim();
        return n.isEmpty() ? "Datos" : n.length() > 31 ? n.substring(0, 31).trim() : n;
    }

    private static String conFiltros(String subtitulo) {
        return subtitulo == null || subtitulo.isBlank() ? "" : subtitulo + " · ";
    }

    // ------------------------------------------------------------------ PDF

    private byte[] pdf(Tabla t, ZonedDateTime ahora) {
        List<Columna> cols = t.columnas();
        Document doc = new Document(cols.size() > 5 ? PageSize.A4.rotate() : PageSize.A4, 28, 28, 32, 36);
        try (ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            PdfWriter escritor = PdfWriter.getInstance(doc, out);
            escritor.setPageEvent(new PiePagina(sinSignosRaros("CRECONF · " + t.titulo() + " · " + ahora.format(FECHA_HORA))));
            doc.open();
            doc.add(new Paragraph(sinSignosRaros(t.titulo()), FontFactory.getFont(FontFactory.HELVETICA_BOLD, 14)));
            Font chica = FontFactory.getFont(FontFactory.HELVETICA, 8, Color.DARK_GRAY);
            doc.add(new Paragraph(sinSignosRaros(conFiltros(t.subtitulo()) + "Generado el " + ahora.format(FECHA_HORA)
                    + " · " + t.filas().size() + " filas"), chica));
            doc.add(new Paragraph(" ", chica));

            if (cols.isEmpty()) {
                doc.close();
                return out.toByteArray();
            }
            PdfPTable tabla = new PdfPTable(cols.size());
            tabla.setWidthPercentage(100);
            tabla.setHeaderRows(1);
            float[] pesos = new float[cols.size()];
            Font cab = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 8);
            Font celda = FontFactory.getFont(FontFactory.HELVETICA, 8);
            for (int c = 0; c < cols.size(); c++) {
                PdfPCell h = new PdfPCell(new Phrase(sinSignosRaros(cols.get(c).nombre()), cab));
                h.setBackgroundColor(ENCABEZADO_PDF);
                h.setPadding(4);
                h.setHorizontalAlignment(alineacion(cols.get(c).tipo()));
                tabla.addCell(h);
                pesos[c] = Math.max(4, Math.min(30, cols.get(c).nombre().length()));
            }
            for (List<Object> fila : t.filas()) {
                for (int c = 0; c < cols.size(); c++) {
                    Object v = c < fila.size() ? fila.get(c) : null;
                    String texto = sinSignosRaros(textoPlano(v, cols.get(c).tipo()));
                    PdfPCell cel = new PdfPCell(new Phrase(texto, celda));
                    cel.setPadding(3);
                    cel.setBorderColor(Color.LIGHT_GRAY);
                    cel.setHorizontalAlignment(alineacion(cols.get(c).tipo()));
                    tabla.addCell(cel);
                    pesos[c] = Math.max(pesos[c], Math.min(30, texto.length()));
                }
            }
            tabla.setWidths(pesos);
            doc.add(tabla);
            doc.close();
            return out.toByteArray();
        } catch (IOException e) {
            throw new UncheckedIOException("No se pudo escribir el PDF", e);
        }
    }

    private static int alineacion(Tipo tipo) {
        return switch (tipo) {
            case TEXTO -> Element.ALIGN_LEFT;
            case FECHA, FECHA_HORA -> Element.ALIGN_CENTER;
            default -> Element.ALIGN_RIGHT;
        };
    }

    /** Helvetica no tiene el signo menos (U+2212) ni algunas comillas tipograficas: se cambian por ASCII. */
    private static String sinSignosRaros(String s) {
        return s.replace('−', '-').replace('–', '-').replace('—', '-');
    }

    /** Valor como texto en formato de Bolivia (Bs 1.234,50; 21/11/2026). */
    static String textoPlano(Object v, Tipo tipo) {
        if (v == null) {
            return "";
        }
        if (v instanceof Number n && tipo != Tipo.TEXTO) {
            NumberFormat nf = NumberFormat.getNumberInstance(BOLIVIA);
            switch (tipo) {
                case DINERO -> {
                    nf.setMinimumFractionDigits(2);
                    nf.setMaximumFractionDigits(2);
                    return "Bs " + nf.format(n);
                }
                case PORCENTAJE -> {
                    nf.setMaximumFractionDigits(2);
                    return nf.format(n) + " %";
                }
                case ENTERO -> {
                    return nf.format(n instanceof BigDecimal b ? b.longValue() : n.longValue());
                }
                default -> {
                    nf.setMaximumFractionDigits(2);
                    return nf.format(n);
                }
            }
        }
        if (v instanceof LocalDate d) {
            return d.format(FECHA);
        }
        if (v instanceof OffsetDateTime odt) {
            return odt.atZoneSameInstant(TiempoConfig.ZONA_BOLIVIA).format(FECHA_HORA);
        }
        return String.valueOf(v);
    }

    /** Titulo y "Pagina N" al pie de cada hoja. */
    private static final class PiePagina extends PdfPageEventHelper {
        private final String texto;
        private final Font fuente = FontFactory.getFont(FontFactory.HELVETICA, 7, Color.GRAY);

        PiePagina(String texto) {
            this.texto = texto;
        }

        @Override
        public void onEndPage(PdfWriter escritor, Document doc) {
            Rectangle pagina = doc.getPageSize();
            ColumnText.showTextAligned(escritor.getDirectContent(), Element.ALIGN_LEFT, new Phrase(texto, fuente),
                    doc.leftMargin(), 18, 0);
            ColumnText.showTextAligned(escritor.getDirectContent(), Element.ALIGN_RIGHT,
                    new Phrase("Página " + escritor.getPageNumber(), fuente), pagina.getWidth() - doc.rightMargin(), 18, 0);
        }
    }
}
