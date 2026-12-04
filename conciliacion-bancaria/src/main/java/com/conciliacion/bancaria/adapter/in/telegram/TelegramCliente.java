package com.conciliacion.bancaria.adapter.in.telegram;

import com.fasterxml.jackson.databind.JsonNode;

import java.util.List;

/** Lo único que el bot necesita de la API de Telegram. */
public interface TelegramCliente {

    record Boton(String texto, String dato) {}

    /** Espera hasta que haya mensajes nuevos a partir de {@code desde}. */
    JsonNode novedades(long desde);

    /** @param botones filas de botones bajo el mensaje; vacía si no lleva */
    void enviar(long chat, String texto, List<List<Boton>> botones);

    void responderBoton(String idPulsacion);

    void quitarBotones(long chat, long idMensaje);

    void enviarDocumento(long chat, String nombre, byte[] contenido);

    byte[] descargar(String idArchivo);

    /** Nombre de usuario del bot, para armar su enlace. */
    String nombreUsuario();
}
