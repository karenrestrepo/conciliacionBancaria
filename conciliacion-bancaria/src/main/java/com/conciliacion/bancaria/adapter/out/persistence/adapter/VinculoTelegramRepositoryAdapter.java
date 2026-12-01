package com.conciliacion.bancaria.adapter.out.persistence.adapter;

import com.conciliacion.bancaria.domain.port.out.VinculoTelegramPort;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.Optional;

@Component
@RequiredArgsConstructor
public class VinculoTelegramRepositoryAdapter implements VinculoTelegramPort {

    private final JdbcTemplate jdbc;

    @Override
    public void guardarCodigo(Long idUsuario, String huella, LocalDateTime expira) {
        jdbc.update("""
                INSERT INTO telegram_vinculos (id_usuario, codigo, codigo_expira) VALUES (?, ?, ?)
                ON DUPLICATE KEY UPDATE codigo = VALUES(codigo), codigo_expira = VALUES(codigo_expira)""",
                idUsuario, huella, Timestamp.valueOf(expira));
    }

    @Override
    public Optional<Long> canjear(String huella, long idTelegram, LocalDateTime ahora) {
        Optional<Long> usuario = jdbc.queryForList(
                "SELECT id_usuario FROM telegram_vinculos WHERE codigo = ? AND codigo_expira > ? FOR UPDATE",
                Long.class, huella, Timestamp.valueOf(ahora)).stream().findFirst();
        usuario.ifPresent(id -> {
            jdbc.update("UPDATE telegram_vinculos SET id_telegram = NULL WHERE id_telegram = ?", idTelegram);
            jdbc.update("""
                    UPDATE telegram_vinculos
                    SET id_telegram = ?, codigo = NULL, codigo_expira = NULL, ts_vinculacion = ?
                    WHERE id_usuario = ?""", idTelegram, Timestamp.valueOf(ahora), id);
        });
        return usuario;
    }

    @Override
    public Optional<Long> usuarioDe(long idTelegram) {
        return jdbc.queryForList("SELECT id_usuario FROM telegram_vinculos WHERE id_telegram = ?",
                Long.class, idTelegram).stream().findFirst();
    }

    @Override
    public boolean vinculado(Long idUsuario) {
        return !jdbc.queryForList(
                "SELECT id_usuario FROM telegram_vinculos WHERE id_usuario = ? AND id_telegram IS NOT NULL",
                Long.class, idUsuario).isEmpty();
    }

    @Override
    public void eliminar(Long idUsuario) {
        jdbc.update("DELETE FROM telegram_vinculos WHERE id_usuario = ?", idUsuario);
    }
}
