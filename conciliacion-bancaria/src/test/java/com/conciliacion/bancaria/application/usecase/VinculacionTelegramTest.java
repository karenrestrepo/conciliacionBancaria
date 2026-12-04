package com.conciliacion.bancaria.application.usecase;

import com.conciliacion.bancaria.domain.port.out.VinculoTelegramPort;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DisplayName("Vinculación de Telegram")
class VinculacionTelegramTest {

    private final EnMemoria vinculos = new EnMemoria();
    private final Reloj reloj = new Reloj();
    private final VinculacionTelegramUseCaseImpl caso = new VinculacionTelegramUseCaseImpl(vinculos, reloj);

    @Test
    @DisplayName("el código une el Telegram con su dueño y sirve una sola vez")
    void unSoloUso() {
        String codigo = caso.generarCodigo(3L);

        assertThat(vinculos.codigos).doesNotContainKey(codigo);
        assertThat(caso.vincular(500L, codigo.toLowerCase(Locale.ROOT))).isTrue();
        assertThat(caso.usuarioDe(500L)).contains(3L);
        assertThat(caso.vincular(600L, codigo)).isFalse();
    }

    @Test
    @DisplayName("un código vencido no sirve")
    void vencido() {
        String codigo = caso.generarCodigo(3L);
        reloj.avanzar(11);

        assertThat(caso.vincular(500L, codigo)).isFalse();
    }

    @Test
    @DisplayName("tras varios fallos se bloquea por un tiempo")
    void intentos() {
        for (int i = 0; i < VinculacionTelegramUseCaseImpl.MAXIMO_INTENTOS; i++) {
            assertThat(caso.vincular(500L, "NOEXISTE22")).isFalse();
        }
        String codigo = caso.generarCodigo(3L);
        assertThatThrownBy(() -> caso.vincular(500L, codigo)).isInstanceOf(IllegalStateException.class);

        reloj.avanzar(11);
        assertThat(caso.vincular(500L, caso.generarCodigo(3L))).isTrue();
    }

    @Test
    @DisplayName("al desvincular se pierde el acceso")
    void desvincular() {
        caso.vincular(500L, caso.generarCodigo(3L));
        caso.desvincular(3L);

        assertThat(caso.usuarioDe(500L)).isEmpty();
        assertThat(caso.vinculado(3L)).isFalse();
    }

    private static final class Reloj extends Clock {
        private Instant ahora = Instant.parse("2026-12-01T12:00:00Z");

        void avanzar(int minutos) {
            ahora = ahora.plusSeconds(minutos * 60L);
        }

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zona) {
            return this;
        }

        @Override
        public Instant instant() {
            return ahora;
        }
    }

    private static final class EnMemoria implements VinculoTelegramPort {
        private record Pendiente(Long idUsuario, LocalDateTime expira) {}

        private final Map<String, Pendiente> codigos = new HashMap<>();
        private final Map<Long, Long> usuarios = new HashMap<>();

        @Override
        public void guardarCodigo(Long idUsuario, String huella, LocalDateTime expira) {
            codigos.values().removeIf(p -> p.idUsuario().equals(idUsuario));
            codigos.put(huella, new Pendiente(idUsuario, expira));
        }

        @Override
        public Optional<Long> canjear(String huella, long idTelegram, LocalDateTime ahora) {
            Pendiente p = codigos.get(huella);
            if (p == null || !p.expira().isAfter(ahora)) return Optional.empty();
            codigos.remove(huella);
            usuarios.values().removeIf(p.idUsuario()::equals);
            usuarios.put(idTelegram, p.idUsuario());
            return Optional.of(p.idUsuario());
        }

        @Override
        public Optional<Long> usuarioDe(long idTelegram) {
            return Optional.ofNullable(usuarios.get(idTelegram));
        }

        @Override
        public boolean vinculado(Long idUsuario) {
            return usuarios.containsValue(idUsuario);
        }

        @Override
        public void eliminar(Long idUsuario) {
            usuarios.values().removeIf(idUsuario::equals);
            codigos.values().removeIf(p -> p.idUsuario().equals(idUsuario));
        }
    }
}
