package com.conciliacion.bancaria.adapter.in.telegram;

import com.conciliacion.bancaria.adapter.out.persistence.repository.UsuarioJpaRepository;
import com.conciliacion.bancaria.domain.port.in.VinculacionTelegramUseCase;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;

/**
 * La persona detrás de un Telegram. La empresa y el rol se leen de la base en cada mensaje:
 * desactivar el usuario o desvincularlo corta el acceso.
 */
@Component
@RequiredArgsConstructor
public class UsuariosTelegramVinculados implements UsuariosTelegram {

    private final VinculacionTelegramUseCase vinculacion;
    private final UsuarioJpaRepository usuarioRepo;

    @Override
    @Transactional(readOnly = true)
    public Optional<Persona> buscar(long idTelegram) {
        return vinculacion.usuarioDe(idTelegram)
                .flatMap(usuarioRepo::findById)
                .filter(u -> Boolean.TRUE.equals(u.getActivo()) && u.getEmpresa() != null)
                .map(u -> new Persona(u.getEmpresa().getId(), u.getId(), u.getRol(), permisosDe(u)));
    }

    private static java.util.Set<com.conciliacion.bancaria.shared.Permiso> permisosDe(
            com.conciliacion.bancaria.adapter.out.persistence.entity.UsuarioEntity u) {
        var todos = java.util.EnumSet.noneOf(com.conciliacion.bancaria.shared.Permiso.class);
        if (u.getRol() == com.conciliacion.bancaria.shared.Rol.ADMIN) {
            return java.util.EnumSet.allOf(com.conciliacion.bancaria.shared.Permiso.class);
        }
        u.getPermisos().forEach(p -> todos.add(p.getPermiso()));
        return todos;
    }
}
