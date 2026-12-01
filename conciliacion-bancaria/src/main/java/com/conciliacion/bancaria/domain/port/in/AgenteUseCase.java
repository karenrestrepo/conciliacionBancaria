package com.conciliacion.bancaria.domain.port.in;

import com.conciliacion.bancaria.domain.model.AdjuntoAgente;
import com.conciliacion.bancaria.domain.model.PropuestaAgente;
import com.conciliacion.bancaria.shared.Rol;
import com.conciliacion.bancaria.shared.Permiso;

import java.util.EnumSet;
import java.util.List;
import java.util.Set;

public interface AgenteUseCase {

    /** Un mensaje anterior de la conversación; {@code rol} es "usuario" o "asistente". */
    record Turno(String rol, String texto) {
    }

    record Solicitud(Long empresaId, Long idUsuario, Rol rol, String idMensaje, String mensaje,
                     Long idConciliacion, List<Turno> historial, Set<Permiso> permisos) {
        /** Sin permisos explícitos se usan los que trae el rol por defecto. */
        public Solicitud(Long empresaId, Long idUsuario, Rol rol, String idMensaje, String mensaje,
                         Long idConciliacion, List<Turno> historial) {
            this(empresaId, idUsuario, rol, idMensaje, mensaje, idConciliacion, historial,
                    EnumSet.copyOf(Permiso.defaultsParaRol(rol)));
        }
    }

    record Respuesta(String texto, boolean error, boolean repetido,
                     List<PropuestaAgente> propuestas, List<String> herramientas,
                     List<AdjuntoAgente> adjuntos) {
    }

    Respuesta conversar(Solicitud solicitud);
}
