package com.conciliacion.bancaria.domain.port.in;

import com.conciliacion.bancaria.domain.model.PropuestaAgente;

import java.util.List;

public interface PropuestaAgenteUseCase {

    /** Solo las propuestas que pidió ese usuario. */
    List<PropuestaAgente> listar(Long idConciliacion, Long empresaId, Long idUsuario);

    /** Aplica la propuesta. Si los datos cambiaron, la devuelve como OBSOLETA sin aplicar nada. */
    PropuestaAgente confirmar(Long idPropuesta, int version, Long empresaId, Long idUsuario);

    PropuestaAgente rechazar(Long idPropuesta, int version, Long empresaId, Long idUsuario);
}
