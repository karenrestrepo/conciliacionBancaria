package com.conciliacion.bancaria.adapter.in.telegram;

import com.fasterxml.jackson.databind.JsonNode;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.SmartLifecycle;

/**
 * Pregunta a Telegram si hay mensajes (consulta larga): la aplicación no necesita una dirección
 * pública. Atiende de uno en uno y solo mientras la aplicación está encendida.
 */
@Slf4j
public class TelegramEscucha implements SmartLifecycle {

    private static final long PAUSA_TRAS_ERROR_MS = 5_000;

    private final TelegramCliente telegram;
    private final TelegramBot bot;
    private volatile boolean activa;
    private Thread hilo;
    private long siguiente;

    public TelegramEscucha(TelegramCliente telegram, TelegramBot bot) {
        this.telegram = telegram;
        this.bot = bot;
    }

    @Override
    public void start() {
        activa = true;
        hilo = new Thread(this::escuchar, "telegram");
        hilo.setDaemon(true);
        hilo.start();
        log.info("Chat de Telegram encendido");
    }

    private void escuchar() {
        while (activa) {
            try {
                ciclo();
            } catch (RuntimeException e) {
                log.warn("Telegram no respondió: {}", e.getMessage());
                try {
                    Thread.sleep(PAUSA_TRAS_ERROR_MS);
                } catch (InterruptedException fin) {
                    return;
                }
            }
        }
    }

    /** Un mensaje que falla no se vuelve a pedir ni detiene los siguientes. */
    void ciclo() {
        for (JsonNode novedad : telegram.novedades(siguiente)) {
            siguiente = novedad.path("update_id").asLong() + 1;
            try {
                bot.atender(novedad);
            } catch (RuntimeException e) {
                log.warn("No se pudo atender un mensaje de Telegram: {}", e.getMessage());
            }
        }
    }

    @Override
    public void stop() {
        activa = false;
        if (hilo != null) hilo.interrupt();
    }

    @Override
    public boolean isRunning() {
        return activa;
    }
}
