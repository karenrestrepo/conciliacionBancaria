package com.conciliacion.bancaria.domain.port.out;

import java.util.List;

public interface ReportePdfPort {

    /** Documento con un título y una tabla de cuatro columnas: fecha, descripción, valor y origen. */
    byte[] generar(String titulo, List<List<String>> filas);
}
