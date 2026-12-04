package com.conciliacion.bancaria.adapter.out.reporte;

import com.conciliacion.bancaria.domain.port.out.ReportePdfPort;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.font.PDFont;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;
import org.springframework.stereotype.Component;

import java.awt.Color;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.List;

@Component
public class PdfBoxReporteAdapter implements ReportePdfPort {

    private static final Color MORADO = new Color(91, 33, 182);
    private static final Color FRANJA = new Color(245, 245, 245);
    private static final List<String> ENCABEZADO = List.of("Fecha", "Descripción", "Valor", "Origen");
    private static final float[] ANCHOS = {70, 270, 105, 70};
    private static final float MARGEN = 40;
    private static final float LETRA = 9;
    private static final float LINEA = 12;

    @Override
    public byte[] generar(String titulo, List<List<String>> filas) {
        PDFont normal = new PDType1Font(Standard14Fonts.FontName.HELVETICA);
        PDFont negrita = new PDType1Font(Standard14Fonts.FontName.HELVETICA_BOLD);
        try (PDDocument documento = new PDDocument(); var salida = new ByteArrayOutputStream()) {
            int siguiente = 0;
            do {
                PDPage pagina = new PDPage(PDRectangle.A4);
                documento.addPage(pagina);
                try (var lienzo = new PDPageContentStream(documento, pagina)) {
                    float y = pagina.getMediaBox().getHeight() - MARGEN;
                    if (siguiente == 0) {
                        escribir(lienzo, negrita, 14, MARGEN, y - 12, limpiar(normal, titulo), Color.BLACK);
                        y -= 32;
                    }
                    y = renglon(lienzo, negrita, y, ENCABEZADO.stream().map(List::of).toList(), MORADO, Color.WHITE);
                    while (siguiente < filas.size()) {
                        List<List<String>> celdas = new ArrayList<>();
                        for (int i = 0; i < ANCHOS.length; i++) {
                            celdas.add(partir(normal, limpiar(normal, filas.get(siguiente).get(i)), ANCHOS[i] - 8));
                        }
                        int lineas = celdas.stream().mapToInt(List::size).max().orElse(1);
                        if (y - (lineas * LINEA + 6) < MARGEN) break;
                        y = renglon(lienzo, normal, y, celdas, siguiente % 2 == 1 ? FRANJA : null, Color.BLACK);
                        siguiente++;
                    }
                }
            } while (siguiente < filas.size());
            documento.save(salida);
            return salida.toByteArray();
        } catch (IOException e) {
            throw new UncheckedIOException("No se pudo generar el PDF", e);
        }
    }

    private float renglon(PDPageContentStream lienzo, PDFont fuente, float y, List<List<String>> celdas,
                          Color fondo, Color tinta) throws IOException {
        int lineas = celdas.stream().mapToInt(List::size).max().orElse(1);
        float alto = lineas * LINEA + 6;
        if (fondo != null) {
            float total = 0;
            for (float ancho : ANCHOS) total += ancho;
            lienzo.setNonStrokingColor(fondo);
            lienzo.addRect(MARGEN, y - alto, total, alto);
            lienzo.fill();
        }
        float x = MARGEN;
        for (int i = 0; i < celdas.size(); i++) {
            for (int j = 0; j < celdas.get(i).size(); j++) {
                escribir(lienzo, fuente, LETRA, x + 4, y - 3 - LETRA - j * LINEA, celdas.get(i).get(j), tinta);
            }
            x += ANCHOS[i];
        }
        return y - alto;
    }

    private void escribir(PDPageContentStream lienzo, PDFont fuente, float tamano, float x, float y,
                          String texto, Color color) throws IOException {
        lienzo.beginText();
        lienzo.setNonStrokingColor(color);
        lienzo.setFont(fuente, tamano);
        lienzo.newLineAtOffset(x, y);
        lienzo.showText(texto);
        lienzo.endText();
    }

    /** Reparte el texto en líneas que caben en la columna; las palabras muy largas se cortan. */
    private List<String> partir(PDFont fuente, String texto, float ancho) throws IOException {
        List<String> lineas = new ArrayList<>();
        StringBuilder actual = new StringBuilder();
        for (String palabra : texto.split(" ")) {
            String prueba = actual.isEmpty() ? palabra : actual + " " + palabra;
            if (cabe(fuente, prueba, ancho)) {
                actual = new StringBuilder(prueba);
                continue;
            }
            if (!actual.isEmpty()) lineas.add(actual.toString());
            actual = new StringBuilder();
            for (char letra : palabra.toCharArray()) {
                if (!actual.isEmpty() && !cabe(fuente, actual.toString() + letra, ancho)) {
                    lineas.add(actual.toString());
                    actual = new StringBuilder();
                }
                actual.append(letra);
            }
        }
        lineas.add(actual.toString());
        return lineas;
    }

    private boolean cabe(PDFont fuente, String texto, float ancho) throws IOException {
        return fuente.getStringWidth(texto) / 1000 * LETRA <= ancho;
    }

    /** La fuente estándar no tiene todos los caracteres: los desconocidos se reemplazan. */
    private String limpiar(PDFont fuente, String texto) {
        StringBuilder limpio = new StringBuilder();
        texto.codePoints().forEach(c -> {
            String letra = Character.isWhitespace(c) ? " " : new String(Character.toChars(c));
            try {
                fuente.encode(letra);
                limpio.append(letra);
            } catch (IOException | IllegalArgumentException e) {
                limpio.append('?');
            }
        });
        return limpio.toString();
    }
}
