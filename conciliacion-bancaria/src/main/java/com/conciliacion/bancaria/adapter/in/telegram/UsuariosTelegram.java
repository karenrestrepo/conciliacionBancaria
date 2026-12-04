package com.conciliacion.bancaria.adapter.in.telegram;

import com.conciliacion.bancaria.shared.Rol;
import com.conciliacion.bancaria.shared.Permiso;

import java.util.Optional;

public interface UsuariosTelegram {

    record Persona(Long empresaId, Long idUsuario, Rol rol, java.util.Set<Permiso> permisos) {
        public Persona(Long empresaId, Long idUsuario, Rol rol) {
            this(empresaId, idUsuario, rol, java.util.EnumSet.copyOf(Permiso.defaultsParaRol(rol)));
        }
    }

    /** Vacío si ese identificador no está vinculado a un usuario activo. */
    Optional<Persona> buscar(long idTelegram);
}
