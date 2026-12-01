package com.conciliacion.bancaria.domain.port.in;

import com.conciliacion.bancaria.domain.model.AdjuntoAgente;
import com.conciliacion.bancaria.domain.model.PropuestaAgente;
import com.conciliacion.bancaria.shared.Rol;

import java.util.List;

public interface AgenteUseCase {

    /** Un mensaje anterior de la conversación; {@code rol} es "usuario" o "asistente". */
    record Turno(String rol, String texto) {
    }

    record Solicitud(Long empresaId, Long idUsuario, Rol rol, String idMensaje, String mensaje,
                     Long idConciliacion, List<Turno> historial) {
    }

    record Respuesta(String texto, boolean error, boolean repetido,
                     List<PropuestaAgente> propuestas, List<String> herramientas,
                     List<AdjuntoAgente> adjuntos) {
    }

    Respuesta conversar(Solicitud solicitud);
}
