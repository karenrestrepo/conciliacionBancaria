package com.conciliacion.bancaria.adapter.in.telegram;

import com.conciliacion.bancaria.shared.Rol;

import java.util.Optional;

public interface UsuariosTelegram {

    record Persona(Long empresaId, Long idUsuario, Rol rol) {}

    /** Vacío si ese identificador no está vinculado a un usuario activo. */
    Optional<Persona> buscar(long idTelegram);
}
