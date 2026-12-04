package com.conciliacion.bancaria.domain.port.out;

import com.conciliacion.bancaria.domain.model.Conciliacion;
import com.conciliacion.bancaria.shared.EstadoConciliacion;
import java.util.List;
import java.util.Optional;

public interface ConciliacionRepositoryPort {

    Conciliacion guardar(Conciliacion conciliacion);

    Optional<Conciliacion> buscarPorId(Long id);

    /** La conciliación no anulada de ese período y cuenta, si existe. */
    Optional<Conciliacion> buscarActivaPorPeriodoYCuenta(String periodo, Long idCuenta);

    List<Conciliacion> buscarPorUsuarioCreador(Long idUsuario);

    List<Conciliacion> buscarPorEmpresa(Long empresaId);

    /** Las anuladas no cuentan: su período queda libre. */
    boolean existePorPeriodoYCuenta(String periodo, Long idCuenta);

    EstadoConciliacion obtenerEstado(Long id);

    Long obtenerIdCuentaPorConciliacion(Long idConciliacion);

    /** Indica si la cuenta de esta conciliación tiene auxiliar_conjunto = true. */
    boolean esAuxiliarConjunto(Long idConciliacion);
}