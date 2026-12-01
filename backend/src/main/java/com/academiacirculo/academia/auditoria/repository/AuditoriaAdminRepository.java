package com.academiacirculo.academia.auditoria.repository;

import java.time.OffsetDateTime;
import java.util.List;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import com.academiacirculo.academia.auditoria.dto.EventoAuditoriaAdminResponse;

@Repository
public class AuditoriaAdminRepository {

    private final JdbcTemplate jdbcTemplate;

    public AuditoriaAdminRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    public List<EventoAuditoriaAdminResponse> listar(
            int tamanio, long desplazamiento, String modulo, String resultado) {
        String sql = """
                SELECT a.id AS evento_id,
                       u.nombre_usuario AS usuario,
                       a.modulo,
                       a.accion,
                       a.entidad_tipo,
                       a.entidad_id,
                       a.resultado,
                       a.descripcion,
                       a.ocurrido_en
                FROM auditoria_eventos a
                LEFT JOIN usuarios u ON u.id = a.usuario_id
                WHERE (? = '' OR a.modulo = ?)
                  AND (? = '' OR a.resultado = ?)
                ORDER BY a.ocurrido_en DESC, a.id DESC
                LIMIT ? OFFSET ?
                """;

        return jdbcTemplate.query(sql, (rs, fila) -> new EventoAuditoriaAdminResponse(
                rs.getObject("evento_id", java.util.UUID.class),
                rs.getString("usuario"),
                rs.getString("modulo"),
                rs.getString("accion"),
                rs.getString("entidad_tipo"),
                rs.getString("entidad_id"),
                rs.getString("resultado"),
                rs.getString("descripcion"),
                rs.getObject("ocurrido_en", OffsetDateTime.class)),
                modulo, modulo, resultado, resultado, tamanio, desplazamiento);
    }
}
