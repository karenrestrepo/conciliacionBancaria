package com.conciliacion.bancaria.domain.port.out;

import com.conciliacion.bancaria.domain.model.PropuestaAgente;

import java.util.List;
import java.util.Optional;

public interface PropuestaAgentePort {

    PropuestaAgente guardar(PropuestaAgente propuesta);

    Optional<PropuestaAgente> buscarPorId(Long id);

    List<PropuestaAgente> buscarPorConciliacion(Long idConciliacion);

    Optional<PropuestaAgente> buscarCreacionPendiente(Long empresaId, Long idUsuario, String huella);

    /** Enlaza la propuesta de creación con la conciliación que resultó. */
    void asignarConciliacion(Long idPropuesta, Long idConciliacion);

    /**
     * Cambia el estado solo si sigue pendiente y en esa versión.
     * Devuelve false si otra decisión llegó antes.
     */
    boolean decidir(Long id, int version, String nuevoEstado, Long idUsuario);
}
