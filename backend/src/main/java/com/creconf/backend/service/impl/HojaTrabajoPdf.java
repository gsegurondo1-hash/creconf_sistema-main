package com.creconf.backend.service.impl;

import com.creconf.backend.dto.Archivos;
import com.creconf.backend.dto.Listas;
import com.creconf.backend.entity.MoldeLista;
import com.lowagie.text.*;
import com.lowagie.text.pdf.PdfPCell;
import com.lowagie.text.pdf.PdfPTable;
import com.lowagie.text.pdf.PdfWriter;
import org.springframework.stereotype.Component;

import java.awt.Color;
import java.io.ByteArrayOutputStream;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

/**
 * Hoja de trabajo (Fase 3.5) en PDF A4 con OpenPDF, con el formato de la hoja que usa el taller:
 * encabezado (pedido, linea, cliente, tela, modelo, diseñador, asesor, cantidad, entrega), imagen del
 * diseño aprobado, observacion general y la tabla de tallas por molde (Hombre / Mujer / Niño) con
 * sus observaciones y totales. Sobria, en grises, para imprimir en blanco y negro.
 */
@Component
class HojaTrabajoPdf {

    /** Lo que va en el encabezado de la hoja. */
    record Encabezado(String nroHoja, String linea, String cliente, String disenador, String asesor, int prendas,
                      LocalDate entrega) {
    }

    private static final DateTimeFormatter FECHA = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private static final DateTimeFormatter FECHA_HORA = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");
    private static final ZoneId BOLIVIA = ZoneId.of("America/La_Paz");
    private static final Color GRIS = new Color(0x52, 0x52, 0x5B);
    private static final Color BORDE = new Color(0xA1, 0xA1, 0xAA);
    private static final Color FONDO = new Color(0xF4, 0xF4, 0xF5);

    private static final Font TITULO = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 18, Color.BLACK);
    private static final Font HOJA = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 14, Color.BLACK);
    private static final Font MOLDE = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 11, Color.BLACK);
    private static final Font NORMAL = FontFactory.getFont(FontFactory.HELVETICA, 9, Color.BLACK);
    private static final Font NEGRITA = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 9, Color.BLACK);
    private static final Font PEQUENA = FontFactory.getFont(FontFactory.HELVETICA, 8, GRIS);

    byte[] generar(Encabezado e, Listas.Lista l, Archivos.Contenido imagenDiseno) {
        ByteArrayOutputStream salida = new ByteArrayOutputStream();
        Document doc = new Document(PageSize.A4, 32, 32, 30, 30);
        PdfWriter.getInstance(doc, salida);
        doc.addTitle("Hoja de trabajo " + texto(l.nroHojaTrabajo()));
        doc.open();

        // titulo: marca y Nº de hoja de trabajo
        PdfPTable titulo = new PdfPTable(new float[]{3, 2});
        titulo.setWidthPercentage(100);
        PdfPCell izq = sinBorde();
        izq.addElement(new Paragraph("HOJA DE TRABAJO", TITULO));
        izq.addElement(new Paragraph("CRECONF · Uniformes deportivos personalizados", PEQUENA));
        titulo.addCell(izq);
        PdfPCell der = sinBorde();
        Paragraph nro = new Paragraph("Nº " + texto(l.nroHojaTrabajo()), HOJA);
        nro.setAlignment(Element.ALIGN_RIGHT);
        der.addElement(nro);
        Paragraph ver = new Paragraph("Lista v" + l.version() + " · " + fechaHora(l.fecha()), PEQUENA);
        ver.setAlignment(Element.ALIGN_RIGHT);
        der.addElement(ver);
        titulo.addCell(der);
        doc.add(titulo);
        doc.add(espacio(6));

        // encabezado de datos (3 pares por fila)
        PdfPTable datos = new PdfPTable(new float[]{1.1f, 2.2f, 1f, 2f, 1f, 1.6f});
        datos.setWidthPercentage(100);
        dato(datos, "Pedido", e.nroHoja());
        dato(datos, "Línea", e.linea());
        dato(datos, "Cantidad", e.prendas() + " prendas");
        dato(datos, "Cliente", e.cliente());
        dato(datos, "Tela", l.tela());
        dato(datos, "Entrega", e.entrega() == null ? "" : FECHA.format(e.entrega()));
        dato(datos, "Modelo", l.modelo());
        dato(datos, "Diseñador", e.disenador());
        dato(datos, "Asesor", e.asesor());
        doc.add(datos);
        doc.add(espacio(8));

        // imagen del diseño aprobado
        Image img = imagen(imagenDiseno);
        if (img != null) {
            img.scaleToFit(doc.getPageSize().getWidth() - 64, 210);
            img.setAlignment(Element.ALIGN_CENTER);
            img.setBorder(Rectangle.BOX);
            img.setBorderColor(BORDE);
            img.setBorderWidth(0.5f);
            doc.add(img);
        } else {
            doc.add(new Paragraph(imagenDiseno == null ? "(Sin imagen del diseño aprobado en el sistema)"
                    : "(La imagen del diseño está en un formato que no se puede imprimir aquí: ábrela en el sistema)", PEQUENA));
        }
        doc.add(espacio(6));

        if (l.observacionGeneral() != null) {
            Paragraph obs = new Paragraph();
            obs.add(new Chunk("Observación general: ", NEGRITA));
            obs.add(new Chunk(l.observacionGeneral(), NORMAL));
            doc.add(obs);
            doc.add(espacio(6));
        }

        // tabla por molde: solo los tipos de prenda que usa la lista
        List<Listas.TipoPrenda> tipos = l.tipos().stream()
                .filter(t -> l.celdas().stream().anyMatch(c -> c.idTipoPrenda().equals(t.idTipoPrenda())))
                .toList();
        for (MoldeLista m : MoldeLista.values()) {
            if (l.totalMolde(m) == 0) {
                continue;
            }
            doc.add(new Paragraph(m.getValorBd().toUpperCase() + "  (" + l.totalMolde(m) + ")", MOLDE));
            doc.add(espacio(3));
            float[] anchos = new float[tipos.size() + 3];
            anchos[0] = 1f;
            for (int i = 0; i < tipos.size(); i++) {
                anchos[i + 1] = 1.25f;
            }
            anchos[tipos.size() + 1] = 0.9f;
            anchos[tipos.size() + 2] = 3.2f;
            PdfPTable t = new PdfPTable(anchos);
            t.setWidthPercentage(100);
            t.setHeaderRows(1);
            cabecera(t, "Talla");
            tipos.forEach(tp -> cabecera(t, tp.nombre()));
            cabecera(t, "Total");
            cabecera(t, "Observaciones");
            for (String talla : l.tallasDe(m)) {
                int totalTalla = tipos.stream().mapToInt(tp -> l.cantidad(m, talla, tp.idTipoPrenda())).sum();
                String obs = l.observacion(m, talla);
                if (totalTalla == 0 && obs == null) {
                    continue; // tallas vacias no se imprimen
                }
                celda(t, talla, NEGRITA, Element.ALIGN_CENTER, false);
                for (Listas.TipoPrenda tp : tipos) {
                    int n = l.cantidad(m, talla, tp.idTipoPrenda());
                    celda(t, n == 0 ? "" : String.valueOf(n), NORMAL, Element.ALIGN_CENTER, false);
                }
                celda(t, String.valueOf(totalTalla), NEGRITA, Element.ALIGN_CENTER, false);
                celda(t, obs == null ? "" : obs, NORMAL, Element.ALIGN_LEFT, false);
            }
            celda(t, "Total", NEGRITA, Element.ALIGN_CENTER, true);
            for (Listas.TipoPrenda tp : tipos) {
                int n = l.tallasDe(m).stream().mapToInt(ta -> l.cantidad(m, ta, tp.idTipoPrenda())).sum();
                celda(t, n == 0 ? "" : String.valueOf(n), NEGRITA, Element.ALIGN_CENTER, true);
            }
            celda(t, String.valueOf(l.totalMolde(m)), NEGRITA, Element.ALIGN_CENTER, true);
            celda(t, "", NORMAL, Element.ALIGN_LEFT, true);
            doc.add(t);
            doc.add(espacio(8));
        }

        // totales generales por tipo de prenda
        List<String> partes = new ArrayList<>();
        for (Listas.TipoPrenda tp : tipos) {
            int n = l.celdas().stream().filter(c -> c.idTipoPrenda().equals(tp.idTipoPrenda())).mapToInt(Listas.Celda::cantidad).sum();
            partes.add(tp.nombre() + ": " + n);
        }
        Paragraph total = new Paragraph();
        total.add(new Chunk("TOTAL GENERAL: " + l.totalUnidades() + " prendas", MOLDE));
        total.add(new Chunk("    " + String.join("  ·  ", partes), NORMAL));
        doc.add(total);
        doc.add(espacio(10));
        String pie = "Lista confirmada por " + texto(l.coordinador()) + " el " + fechaHora(l.fecha())
                + (l.version() > 1 ? " (versión " + l.version() + ": " + texto(l.motivoCambio()) + ")" : "")
                + ". Los nombres y números de cada prenda están en el Excel de personalización.";
        doc.add(new Paragraph(pie, PEQUENA));
        doc.close();
        return salida.toByteArray();
    }

    private static Image imagen(Archivos.Contenido c) {
        if (c == null || c.datos() == null || "image/webp".equals(c.tipoMime())) {
            return null; // OpenPDF no lee WebP
        }
        try {
            return Image.getInstance(c.datos());
        } catch (Exception e) {
            return null;
        }
    }

    private static void dato(PdfPTable t, String etiqueta, String valor) {
        PdfPCell a = new PdfPCell(new Phrase(etiqueta, PEQUENA));
        a.setBorderColor(BORDE);
        a.setBackgroundColor(FONDO);
        a.setPadding(4);
        t.addCell(a);
        PdfPCell b = new PdfPCell(new Phrase(texto(valor), NEGRITA));
        b.setBorderColor(BORDE);
        b.setPadding(4);
        t.addCell(b);
    }

    private static void cabecera(PdfPTable t, String texto) {
        PdfPCell c = new PdfPCell(new Phrase(texto, NEGRITA));
        c.setBackgroundColor(FONDO);
        c.setBorderColor(BORDE);
        c.setHorizontalAlignment(Element.ALIGN_CENTER);
        c.setPadding(4);
        t.addCell(c);
    }

    private static void celda(PdfPTable t, String texto, Font f, int alineacion, boolean fondo) {
        PdfPCell c = new PdfPCell(new Phrase(texto, f));
        c.setBorderColor(BORDE);
        c.setHorizontalAlignment(alineacion);
        c.setPadding(4);
        if (fondo) {
            c.setBackgroundColor(FONDO);
        }
        t.addCell(c);
    }

    private static PdfPCell sinBorde() {
        PdfPCell c = new PdfPCell();
        c.setBorder(Rectangle.NO_BORDER);
        return c;
    }

    private static Paragraph espacio(float alto) {
        Paragraph p = new Paragraph(" ", NORMAL);
        p.setLeading(alto);
        return p;
    }

    private static String fechaHora(OffsetDateTime f) {
        return f == null ? "" : FECHA_HORA.format(f.atZoneSameInstant(BOLIVIA));
    }

    /** Helvetica (WinAnsi) no tiene el signo menos U+2212; se usa el guion. */
    private static String texto(String s) {
        return s == null ? "" : s.replace('−', '-');
    }
}
