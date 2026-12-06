package com.creconf.backend.service.impl;

import com.creconf.backend.dto.CotizacionResponse;
import com.lowagie.text.*;
import com.lowagie.text.pdf.PdfPCell;
import com.lowagie.text.pdf.PdfPTable;
import com.lowagie.text.pdf.PdfWriter;
import org.springframework.stereotype.Component;

import java.awt.Color;
import java.io.ByteArrayOutputStream;
import java.math.BigDecimal;
import java.text.NumberFormat;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

/**
 * PDF de una proforma (A4, Fase 3.3b) con OpenPDF: encabezado de la marca, datos del cliente,
 * lineas con su ajuste por talla, promociones, descuento de alianza y total. Diseño sobrio en
 * grises; el morado de CRECONF solo en el titulo.
 */
@Component
class ProformaPdf {

    private static final Locale BOLIVIA = Locale.forLanguageTag("es-BO");
    private static final DateTimeFormatter FECHA = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");
    private static final Color MORADO = new Color(0x6C, 0x00, 0x87);
    private static final Color GRIS = new Color(0x52, 0x52, 0x5B);
    private static final Color BORDE = new Color(0xE4, 0xE4, 0xE7);
    private static final Color FONDO = new Color(0xF4, 0xF4, 0xF5);

    private static final Font TITULO = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 20, MORADO);
    private static final Font MARCA = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 16, Color.BLACK);
    private static final Font NORMAL = FontFactory.getFont(FontFactory.HELVETICA, 9, Color.BLACK);
    private static final Font NEGRITA = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 9, Color.BLACK);
    private static final Font PEQUENA = FontFactory.getFont(FontFactory.HELVETICA, 8, GRIS);
    private static final Font TOTAL = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 12, Color.BLACK);

    byte[] generar(CotizacionResponse c) {
        ByteArrayOutputStream salida = new ByteArrayOutputStream();
        Document doc = new Document(PageSize.A4, 36, 36, 36, 36);
        PdfWriter.getInstance(doc, salida);
        doc.addTitle("Proforma " + c.nroProforma());
        doc.open();
        boolean strivo = "STRIVO".equals(c.tipo());

        // encabezado: marca a la izquierda, numero y fecha a la derecha
        PdfPTable encabezado = new PdfPTable(new float[]{3, 2});
        encabezado.setWidthPercentage(100);
        PdfPCell marca = celda(null);
        marca.addElement(new Paragraph(strivo ? "STRIVO" : "CRECONF", MARCA));
        marca.addElement(new Paragraph(strivo ? "Prendas exclusivas · una marca de CRECONF"
                : "Uniformes deportivos personalizados", PEQUENA));
        marca.addElement(new Paragraph("Santa Cruz de la Sierra, Bolivia", PEQUENA));
        encabezado.addCell(marca);
        PdfPCell numero = celda(null);
        Paragraph titulo = new Paragraph("PROFORMA", TITULO);
        titulo.setAlignment(Element.ALIGN_RIGHT);
        numero.addElement(titulo);
        Paragraph nro = new Paragraph(c.nroProforma(), NEGRITA);
        nro.setAlignment(Element.ALIGN_RIGHT);
        numero.addElement(nro);
        Paragraph fecha = new Paragraph(c.fechaEmision() == null ? "" : FECHA.format(
                c.fechaEmision().atZoneSameInstant(ZoneId.of("America/La_Paz"))), PEQUENA);
        fecha.setAlignment(Element.ALIGN_RIGHT);
        numero.addElement(fecha);
        encabezado.addCell(numero);
        doc.add(encabezado);
        doc.add(espacio(10));

        // datos
        PdfPTable datos = new PdfPTable(new float[]{1, 3, 1, 2});
        datos.setWidthPercentage(100);
        dato(datos, "Cliente", c.nombreCliente());
        dato(datos, "Proforma", c.tipo() == null ? "Personalizado" : c.tipo());
        dato(datos, "Asesor", c.nombreAsesor());
        dato(datos, "Moneda", "Bolivianos (Bs)");
        doc.add(datos);
        doc.add(espacio(10));

        if (c.lineas().isEmpty()) {
            // proformas anteriores a V20: solo el resumen en texto
            doc.add(new Paragraph(c.detalle() == null ? "" : c.detalle(), NORMAL));
        } else {
            PdfPTable t = new PdfPTable(new float[]{1.45f, 3.0f, 1.15f, 1.7f, 0.9f, 1.15f, 1.15f, 1.15f, 1.35f});
            t.setWidthPercentage(100);
            t.setHeaderRows(1);
            for (String h : new String[]{"Código", "Producto", "Talla", "Color", "Cant.", "Precio base", "Ajuste talla",
                    "P. unitario", "Subtotal"}) {
                PdfPCell cel = new PdfPCell(new Phrase(h, NEGRITA));
                cel.setBackgroundColor(FONDO);
                cel.setBorderColor(BORDE);
                cel.setPadding(5);
                t.addCell(cel);
            }
            for (CotizacionResponse.Linea l : c.lineas()) {
                texto(t, l.codigo() == null ? "" : l.codigo(), Element.ALIGN_LEFT);
                texto(t, l.producto() + ("STRIVO".equals(l.marca()) && !strivo ? " (STRIVO)" : ""), Element.ALIGN_LEFT);
                texto(t, l.talla(), Element.ALIGN_LEFT);
                texto(t, l.color(), Element.ALIGN_LEFT);
                texto(t, String.valueOf(l.cantidad()), Element.ALIGN_RIGHT);
                texto(t, bs(l.precioBase()), Element.ALIGN_RIGHT);
                texto(t, l.ajusteTalla().signum() == 0 ? "—" : (l.ajusteTalla().signum() > 0 ? "+" : "") + bs(l.ajusteTalla()),
                        Element.ALIGN_RIGHT);
                texto(t, bs(l.precioUnitario()) + (l.negociado() ? " *" : ""), Element.ALIGN_RIGHT);
                texto(t, bs(l.subtotal()), Element.ALIGN_RIGHT);
            }
            doc.add(t);
            if (c.lineas().stream().anyMatch(CotizacionResponse.Linea::negociado)) {
                doc.add(new Paragraph("* Precio acordado con el cliente.", PEQUENA));
            }
        }
        doc.add(espacio(8));

        // totales
        PdfPTable totales = new PdfPTable(new float[]{4, 1.6f});
        totales.setWidthPercentage(55);
        totales.setHorizontalAlignment(Element.ALIGN_RIGHT);
        fila(totales, "Subtotal (" + c.prendas() + " prendas)", bs(c.subtotal()), NORMAL);
        for (CotizacionResponse.PromocionAplicada p : c.promociones()) {
            fila(totales, "Promoción " + p.nombre() + " (" + ascii(p.resumen()) + ")", bs(p.monto()), NORMAL);
        }
        if (c.descuentoAlianza() != null && c.descuentoAlianza().signum() > 0) {
            fila(totales, "Alianza " + c.alianza() + " (-" + c.porcentajeAlianza().stripTrailingZeros().toPlainString() + "%)",
                    "-" + bs(c.descuentoAlianza()), NORMAL);
        }
        fila(totales, "TOTAL", "Bs " + bs(c.total()), TOTAL);
        doc.add(totales);

        doc.add(espacio(18));
        doc.add(new Paragraph("Precios en bolivianos (Bs). Los ajustes por talla ya están incluidos en el precio unitario.", PEQUENA));
        doc.close();
        return salida.toByteArray();
    }

    /** La letra base del PDF (Helvetica, WinAnsi) no tiene el signo menos "−" (U+2212): se usa el guion. */
    private static String ascii(String texto) {
        return texto == null ? "" : texto.replace('−', '-');
    }

    private static String bs(BigDecimal monto) {
        NumberFormat f = NumberFormat.getNumberInstance(BOLIVIA);
        f.setMinimumFractionDigits(2);
        f.setMaximumFractionDigits(2);
        return f.format(monto == null ? BigDecimal.ZERO : monto);
    }

    private static PdfPCell celda(Phrase frase) {
        PdfPCell c = frase == null ? new PdfPCell() : new PdfPCell(frase);
        c.setBorder(Rectangle.NO_BORDER);
        c.setPadding(2);
        return c;
    }

    private static void dato(PdfPTable t, String etiqueta, String valor) {
        t.addCell(celda(new Phrase(etiqueta, PEQUENA)));
        t.addCell(celda(new Phrase(valor == null ? "" : valor, NEGRITA)));
    }

    private static void texto(PdfPTable t, String valor, int alineacion) {
        PdfPCell c = new PdfPCell(new Phrase(valor, NORMAL));
        c.setHorizontalAlignment(alineacion);
        c.setBorderColor(BORDE);
        c.setPadding(4);
        t.addCell(c);
    }

    private static void fila(PdfPTable t, String etiqueta, String valor, Font fuente) {
        PdfPCell e = celda(new Phrase(etiqueta, fuente));
        e.setPaddingTop(3);
        t.addCell(e);
        PdfPCell v = celda(new Phrase(valor, fuente));
        v.setHorizontalAlignment(Element.ALIGN_RIGHT);
        v.setPaddingTop(3);
        t.addCell(v);
    }

    private static Paragraph espacio(float alto) {
        Paragraph p = new Paragraph(" ");
        p.setSpacingAfter(alto);
        return p;
    }
}
