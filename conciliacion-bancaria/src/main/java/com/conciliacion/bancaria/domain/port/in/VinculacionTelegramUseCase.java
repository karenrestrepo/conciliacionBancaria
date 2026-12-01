package com.conciliacion.bancaria.domain.port.in;

import java.util.Optional;

/** Une una cuenta de la aplicación con un Telegram mediante un código de un solo uso. */
public interface VinculacionTelegramUseCase {

    int MINUTOS_VIGENCIA = 10;

    /** Código nuevo para ese usuario; anula el anterior. */
    String generarCodigo(Long idUsuario);

    /**
     * @return false si el código no sirve o venció
     * @throws IllegalStateException tras demasiados intentos fallidos
     */
    boolean vincular(long idTelegram, String codigo);

    Optional<Long> usuarioDe(long idTelegram);

    boolean vinculado(Long idUsuario);

    void desvincular(Long idUsuario);
}
