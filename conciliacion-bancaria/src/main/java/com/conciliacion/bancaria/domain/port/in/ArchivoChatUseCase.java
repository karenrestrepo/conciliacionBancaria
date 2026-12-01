package com.conciliacion.bancaria.domain.port.in;

import com.conciliacion.bancaria.shared.Rol;
import com.conciliacion.bancaria.shared.Permiso;

/**
 * Carga del extracto o del auxiliar desde cualquiera de los chats. Usa la misma lectura y
 * verificación de las pantallas y responde con el mismo texto en ambos canales.
 */
public interface ArchivoChatUseCase {

    enum Tipo { EXTRACTO, AUXILIAR }

    enum Estado { CARGADO, REQUIERE_CONFIRMACION, RECHAZADO }

    record Persona(Long empresaId, Long idUsuario, Rol rol, java.util.Set<Permiso> permisos) {
        public Persona(Long empresaId, Long idUsuario, Rol rol) {
            this(empresaId, idUsuario, rol, java.util.EnumSet.copyOf(Permiso.defaultsParaRol(rol)));
        }
    }

    /** @param token solo cuando requiere confirmación: identifica la lectura pendiente */
    record Resultado(Estado estado, String texto, String token) {}

    Resultado cargar(Persona persona, Long idConciliacion, Tipo tipo, byte[] contenido);

    /** Carga una lectura que no se pudo verificar sola. No vuelve a llamar a la IA. */
    Resultado confirmar(Persona persona, String token);

    void descartar(Persona persona, String token);
}
