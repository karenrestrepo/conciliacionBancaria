package com.conciliacion.bancaria.domain.port.out;

import java.time.LocalDateTime;
import java.util.Optional;

public interface VinculoTelegramPort {

    /** Reemplaza el código pendiente del usuario sin tocar su vinculación actual. */
    void guardarCodigo(Long idUsuario, String huella, LocalDateTime expira);

    /**
     * Usa un código vigente: deja ese Telegram unido solo a su dueño y borra el código.
     * Devuelve el usuario, o vacío si el código no sirve.
     */
    Optional<Long> canjear(String huella, long idTelegram, LocalDateTime ahora);

    Optional<Long> usuarioDe(long idTelegram);

    boolean vinculado(Long idUsuario);

    void eliminar(Long idUsuario);
}
