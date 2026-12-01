package com.conciliacion.bancaria.domain.port.in;

import com.conciliacion.bancaria.domain.model.ArchivoGenerado;
import com.conciliacion.bancaria.domain.model.FiltrosReporte;

public interface ReportePendientesUseCase {

    /** El mismo nombre que usa la pantalla; falla si la conciliación no es de la empresa. */
    String nombreArchivo(Long idConciliacion, Long empresaId);

    ArchivoGenerado generar(Long idConciliacion, Long empresaId, FiltrosReporte filtros);
}
