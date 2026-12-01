package com.conciliacion.bancaria.config;

import com.conciliacion.bancaria.adapter.in.telegram.TelegramBot;
import com.conciliacion.bancaria.adapter.in.telegram.TelegramCliente;
import com.conciliacion.bancaria.adapter.in.telegram.TelegramClienteHttp;
import com.conciliacion.bancaria.adapter.in.telegram.TelegramEscucha;
import com.conciliacion.bancaria.adapter.in.telegram.UsuariosTelegram;
import com.conciliacion.bancaria.domain.port.in.AgenteUseCase;
import com.conciliacion.bancaria.domain.port.in.ArchivoChatUseCase;
import com.conciliacion.bancaria.domain.port.in.ConciliacionUseCase;
import com.conciliacion.bancaria.domain.port.in.PropuestaAgenteUseCase;
import com.conciliacion.bancaria.domain.port.in.ReportePendientesUseCase;
import com.conciliacion.bancaria.domain.port.in.VinculacionTelegramUseCase;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnExpression;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** El bot solo existe si hay token. */
@Configuration
@ConditionalOnExpression("!'${app.telegram.token:}'.isBlank()")
public class TelegramConfig {

    @Bean
    TelegramCliente telegramCliente(@Value("${app.telegram.token}") String token) {
        return new TelegramClienteHttp("https://api.telegram.org", token.trim());
    }

    @Bean
    TelegramEscucha telegramEscucha(TelegramCliente cliente, UsuariosTelegram usuarios,
                                    AgenteUseCase agente, PropuestaAgenteUseCase propuestas,
                                    ArchivoChatUseCase archivos, ReportePendientesUseCase reportes,
                                    ConciliacionUseCase conciliaciones,
                                    VinculacionTelegramUseCase vinculacion) {
        return new TelegramEscucha(cliente, new TelegramBot(cliente, usuarios, agente, propuestas,
                archivos, reportes, conciliaciones, vinculacion));
    }
}
