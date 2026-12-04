package com.conciliacion.bancaria.domain.port.out;

import com.conciliacion.bancaria.domain.model.InteraccionAgente;

import java.util.Optional;

public interface InteraccionAgentePort {

    /** Reserva el mensaje. Vacío si ese identificador ya estaba registrado. */
    Optional<InteraccionAgente> reservar(InteraccionAgente nueva);

    Optional<InteraccionAgente> buscar(Long empresaId, Long idUsuario, String idMensaje);

    /** Permite reintentar un mensaje que terminó en error. */
    boolean reintentar(Long id);

    void completar(InteraccionAgente interaccion);
}
