package com.conciliacion.bancaria.domain.port.in;

import com.conciliacion.bancaria.domain.model.Conciliacion;

import java.util.List;

public interface ConciliacionUseCase {

    Conciliacion iniciar(String periodo, Long idUsuario, Long idCuenta, Long empresaId);

    Conciliacion obtenerPorId(Long id);

    List<Conciliacion> listarPorUsuario(Long idUsuario);

    List<Conciliacion> listarPorEmpresa(Long empresaId);

    Conciliacion pasarARevision(Long idConciliacion);

    /** Anula una conciliación en cualquier estado y libera su período. */
    Conciliacion anular(Long idConciliacion, Long empresaId, Long idUsuario, String motivo);
}