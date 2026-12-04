package com.conciliacion.bancaria.domain.port.in;

import com.conciliacion.bancaria.domain.model.PropuestaAgente;

import com.conciliacion.bancaria.shared.Permiso;

import java.util.EnumSet;
import java.util.List;
import java.util.Set;

public interface PropuestaAgenteUseCase {

    /** Solo las propuestas que pidió ese usuario. */
    List<PropuestaAgente> listar(Long idConciliacion, Long empresaId, Long idUsuario);

    /** Aplica la propuesta. Si los datos cambiaron, la devuelve como OBSOLETA sin aplicar nada. */
    PropuestaAgente confirmar(Long idPropuesta, int version, Long empresaId, Long idUsuario,
                              Set<Permiso> permisos);

    PropuestaAgente rechazar(Long idPropuesta, int version, Long empresaId, Long idUsuario,
                             Set<Permiso> permisos);

    /** Atajo sin restricción de permisos: solo para uso interno y pruebas. */
    default PropuestaAgente confirmar(Long idPropuesta, int version, Long empresaId, Long idUsuario) {
        return confirmar(idPropuesta, version, empresaId, idUsuario, EnumSet.allOf(Permiso.class));
    }

    default PropuestaAgente rechazar(Long idPropuesta, int version, Long empresaId, Long idUsuario) {
        return rechazar(idPropuesta, version, empresaId, idUsuario, EnumSet.allOf(Permiso.class));
    }
}
