package com.creconf.backend.service.impl;

import com.lowagie.text.*;
import com.lowagie.text.pdf.PdfPCell;
import com.lowagie.text.pdf.PdfPTable;
import com.lowagie.text.pdf.PdfWriter;
import org.springframework.stereotype.Component;

import java.awt.Color;
import java.io.ByteArrayOutputStream;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;

/**
 * Constancia de entrega (Fase 3.8) en PDF A4 con OpenPDF: numero CE-AAAA-NNNN, pedido, cliente,
 * como se entrego, hora de salida y de entrega, quien recibio, lo entregado y lineas de firma.
 * Sobria, en grises, para imprimir en blanco y negro y firmar.
 */
@Component
class ConstanciaEntregaPdf {

    /** Una fila de lo entregado: "Hombre · Conjunto" con "S: 3  M: 5" y la cantidad. */
    record Fila(String prenda, String detalle, int cantidad) {
    }

    record Constancia(String nroConstancia, String nroHoja, String nroHojaTrabajo, String cliente, String telefono,
                      String tipoEntrega, String destino, OffsetDateTime salida, OffsetDateTime entrega,
                      String recibidoPor, String documento, String entregadoPor, String repartidor, String empresa,
                      String nroGuia, String observaciones, int prendas, List<Fila> filas) {
    }

    private static final DateTimeFormatter FECHA_HORA = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");
    private static final ZoneId BOLIVIA = ZoneId.of("America/La_Paz");
    private static final Color GRIS = new Color(0x52, 0x52, 0x5B);
    private static final Color BORDE = new Color(0xA1, 0xA1, 0xAA);
    private static final Color FONDO = new Color(0xF4, 0xF4, 0xF5);

    private static final Font TITULO = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 18, Color.BLACK);
    private static final Font NUMERO = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 14, Color.BLACK);
    private static final Font NORMAL = FontFactory.getFont(FontFactory.HELVETICA, 9, Color.BLACK);
    private static final Font NEGRITA = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 9, Color.BLACK);
    private static final Font PEQUENA = FontFactory.getFont(FontFactory.HELVETICA, 8, GRIS);

    byte[] generar(Constancia c) {
        ByteArrayOutputStream salida = new ByteArrayOutputStream();
        Document doc = new Document(PageSize.A4, 40, 40, 36, 36);
        PdfWriter.getInstance(doc, salida);
        doc.addTitle("Constancia de entrega " + texto(c.nroConstancia()));
        doc.open();

        PdfPTable titulo = new PdfPTable(new float[]{3, 2});
        titulo.setWidthPercentage(100);
        PdfPCell izq = sinBorde();
        izq.addElement(new Paragraph("CONSTANCIA DE ENTREGA", TITULO));
        izq.addElement(new Paragraph("CRECONF · Uniformes deportivos personalizados", PEQUENA));
        titulo.addCell(izq);
        PdfPCell der = sinBorde();
        Paragraph nro = new Paragraph("Nº " + texto(c.nroConstancia()), NUMERO);
        nro.setAlignment(Element.ALIGN_RIGHT);
        der.addElement(nro);
        Paragraph fecha = new Paragraph("Entregado el " + fechaHora(c.entrega()), PEQUENA);
        fecha.setAlignment(Element.ALIGN_RIGHT);
        der.addElement(fecha);
        titulo.addCell(der);
        doc.add(titulo);
        doc.add(espacio(8));

        PdfPTable datos = new PdfPTable(new float[]{1.2f, 2.3f, 1.2f, 2.3f});
        datos.setWidthPercentage(100);
        dato(datos, "Pedido", c.nroHoja() + (c.nroHojaTrabajo() == null ? "" : "  (" + c.nroHojaTrabajo() + ")"));
        dato(datos, "Cliente", c.cliente());
        dato(datos, "Entrega", c.tipoEntrega());
        dato(datos, "Teléfono", c.telefono());
        dato(datos, "Destino", c.destino());
        dato(datos, "Prendas", c.prendas() + " prendas");
        if (c.salida() != null) {
            dato(datos, "Salió", fechaHora(c.salida()));
            dato(datos, c.nroGuia() != null ? "Transporte" : "Repartidor",
                    c.nroGuia() != null ? texto(c.empresa()) + " · Guía " + c.nroGuia() : c.repartidor());
        }
        dato(datos, "Recibió", c.recibidoPor());
        dato(datos, "Documento", c.documento());
        doc.add(datos);
        doc.add(espacio(10));

        doc.add(new Paragraph("Lo entregado", NUMERO));
        doc.add(espacio(4));
        PdfPTable t = new PdfPTable(new float[]{2.2f, 4f, 1f});
        t.setWidthPercentage(100);
        t.setHeaderRows(1);
        cabecera(t, "Prenda");
        cabecera(t, "Tallas");
        cabecera(t, "Cantidad");
        int total = 0;
        for (Fila f : c.filas()) {
            celda(t, f.prenda(), NEGRITA, Element.ALIGN_LEFT, false);
            celda(t, f.detalle(), NORMAL, Element.ALIGN_LEFT, false);
            celda(t, String.valueOf(f.cantidad()), NEGRITA, Element.ALIGN_CENTER, false);
            total += f.cantidad();
        }
        celda(t, "Total", NEGRITA, Element.ALIGN_LEFT, true);
        celda(t, "", NORMAL, Element.ALIGN_LEFT, true);
        celda(t, String.valueOf(total), NEGRITA, Element.ALIGN_CENTER, true);
        doc.add(t);
        doc.add(espacio(10));

        if (c.observaciones() != null) {
            Paragraph obs = new Paragraph();
            obs.add(new Chunk("Observaciones: ", NEGRITA));
            obs.add(new Chunk(texto(c.observaciones()).replace('\n', ' '), NORMAL));
            doc.add(obs);
            doc.add(espacio(10));
        }
        doc.add(new Paragraph("Con mi firma dejo constancia de que recibí el pedido completo y en buen estado.", NORMAL));
        doc.add(espacio(46));

        PdfPTable firmas = new PdfPTable(new float[]{1, 0.3f, 1});
        firmas.setWidthPercentage(90);
        firma(firmas, "Recibí conforme", c.recibidoPor(), c.documento());
        firmas.addCell(sinBorde());
        firma(firmas, "Entregué", c.entregadoPor(), "CRECONF");
        doc.add(firmas);
        doc.close();
        return salida.toByteArray();
    }

    private static void firma(PdfPTable t, String titulo, String nombre, String detalle) {
        PdfPCell c = sinBorde();
        c.setBorder(Rectangle.TOP);
        c.setBorderColor(Color.BLACK);
        c.setPaddingTop(4);
        Paragraph p = new Paragraph(titulo, NEGRITA);
        p.setAlignment(Element.ALIGN_CENTER);
        c.addElement(p);
        Paragraph n = new Paragraph(texto(nombre) + (detalle == null ? "" : "  ·  " + detalle), PEQUENA);
        n.setAlignment(Element.ALIGN_CENTER);
        c.addElement(n);
        t.addCell(c);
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
        PdfPCell c = new PdfPCell(new Phrase(texto(texto), f));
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
