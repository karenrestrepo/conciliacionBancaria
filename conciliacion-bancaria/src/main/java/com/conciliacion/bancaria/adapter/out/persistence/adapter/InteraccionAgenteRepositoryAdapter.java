package com.conciliacion.bancaria.adapter.out.persistence.adapter;

import com.conciliacion.bancaria.domain.model.InteraccionAgente;
import com.conciliacion.bancaria.domain.port.out.InteraccionAgentePort;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Component;

import java.util.Optional;

@Component
@RequiredArgsConstructor
public class InteraccionAgenteRepositoryAdapter implements InteraccionAgentePort {

    private static final RowMapper<InteraccionAgente> FILA = (rs, n) -> InteraccionAgente.builder()
            .id(rs.getLong("id"))
            .empresaId(rs.getLong("empresa_id"))
            .idUsuario(rs.getLong("id_usuario"))
            .idMensaje(rs.getString("id_mensaje"))
            .idConciliacion(rs.getObject("id_conciliacion") == null ? null : rs.getLong("id_conciliacion"))
            .mensaje(rs.getString("mensaje"))
            .respuesta(rs.getString("respuesta"))
            .estado(rs.getString("estado"))
            .proveedor(rs.getString("proveedor"))
            .modelo(rs.getString("modelo"))
            .tokensEntrada(rs.getLong("tokens_entrada"))
            .tokensSalida(rs.getLong("tokens_salida"))
            .herramientas(Listas.textos(rs.getString("herramientas")))
            .propuestas(Listas.numeros(rs.getString("propuestas")))
            .duracionMs(rs.getLong("duracion_ms"))
            .build();

    private final JdbcTemplate jdbc;

    @Override
    public Optional<InteraccionAgente> reservar(InteraccionAgente nueva) {
        try {
            jdbc.update("""
                    INSERT INTO agente_interacciones
                        (empresa_id, id_usuario, id_mensaje, id_conciliacion, mensaje, estado, proveedor)
                    VALUES (?, ?, ?, ?, ?, ?, ?)""",
                    nueva.getEmpresaId(), nueva.getIdUsuario(), nueva.getIdMensaje(), nueva.getIdConciliacion(),
                    nueva.getMensaje(), nueva.getEstado(), nueva.getProveedor());
        } catch (DuplicateKeyException e) {
            return Optional.empty();
        }
        return buscar(nueva.getEmpresaId(), nueva.getIdUsuario(), nueva.getIdMensaje());
    }

    @Override
    public Optional<InteraccionAgente> buscar(Long empresaId, Long idUsuario, String idMensaje) {
        return jdbc.query("""
                SELECT * FROM agente_interacciones
                WHERE empresa_id = ? AND id_usuario = ? AND id_mensaje = ?""",
                FILA, empresaId, idUsuario, idMensaje).stream().findFirst();
    }

    @Override
    public boolean reintentar(Long id) {
        return jdbc.update("UPDATE agente_interacciones SET estado = 'EN_PROCESO', respuesta = NULL "
                + "WHERE id = ? AND estado = 'ERROR'", id) == 1;
    }

    @Override
    public void completar(InteraccionAgente i) {
        jdbc.update("""
                UPDATE agente_interacciones
                SET respuesta = ?, estado = ?, modelo = ?, tokens_entrada = ?, tokens_salida = ?,
                    herramientas = ?, propuestas = ?, duracion_ms = ?
                WHERE id = ?""",
                i.getRespuesta(), i.getEstado(), i.getModelo(), i.getTokensEntrada(), i.getTokensSalida(),
                Listas.unir(i.getHerramientas()), Listas.unir(i.getPropuestas()), i.getDuracionMs(), i.getId());
    }
}
