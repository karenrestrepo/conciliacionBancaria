package com.conciliacion.bancaria.adapter.out.reporte;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("PDF de pendientes")
class PdfBoxReporteAdapterTest {

    @Test
    @DisplayName("escribe título y filas, usa varias páginas y no falla con caracteres raros")
    void generaPdf() throws IOException {
        List<List<String>> filas = new ArrayList<>();
        for (int i = 1; i <= 120; i++) {
            filas.add(List.of("03/11/2026", "PAGO FICTICIO " + i + " ✓ con una descripción bastante larga "
                    + "que necesita más de una línea ABCDEFGHIJKLMNOPQRSTUVWXYZABCDEFGHIJKLMNOPQRSTUVWXYZ",
                    "-$1.000", "Bancario"));
        }

        byte[] pdf = new PdfBoxReporteAdapter().generar("Banco Ficticio — Período conciliado: 2026-11", filas);

        try (PDDocument documento = Loader.loadPDF(pdf)) {
            assertThat(documento.getNumberOfPages()).isGreaterThan(1);
            assertThat(new PDFTextStripper().getText(documento))
                    .contains("Banco Ficticio", "Descripción", "PAGO FICTICIO 1 ", "PAGO FICTICIO 120");
        }
    }
}
