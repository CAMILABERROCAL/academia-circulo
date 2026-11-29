package com.academiacirculo.academia.asistencia;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import com.academiacirculo.academia.shared.exception.ConflictoDeDatosException;

@Service
public class JustificacionesService {
    private final JdbcTemplate jdbc;
    public JustificacionesService(JdbcTemplate jdbc) { this.jdbc = jdbc; }

    public record Justificacion(UUID id, UUID asistenciaId, String alumno, String codigo,
            LocalDate fecha, String motivo, String estado, Instant solicitadoEn,
            String observacionRevision, long version) {}
    public record Revision(String estado, String observacion, long version) {}

    @Transactional(readOnly = true)
    public List<Justificacion> listar() {
        return jdbc.query("""
            SELECT j.id, j.asistencia_id, u.nombres || ' ' || u.apellidos alumno,
                   e.codigo_estudiante codigo, s.fecha, j.motivo, j.estado,
                   j.solicitado_en, j.observacion_revision, j.version
            FROM justificaciones_asistencia j
            JOIN asistencias a ON a.id=j.asistencia_id
            JOIN sesiones_clase s ON s.id=a.sesion_clase_id
            JOIN matriculas m ON m.id=a.matricula_id
            JOIN estudiantes e ON e.id=m.estudiante_id
            JOIN usuarios u ON u.id=e.usuario_id
            ORDER BY CASE j.estado WHEN 'PENDIENTE' THEN 0 ELSE 1 END,
                     j.solicitado_en DESC
            LIMIT 500
            """, (rs, n) -> new Justificacion(
                rs.getObject("id", UUID.class), rs.getObject("asistencia_id", UUID.class),
                rs.getString("alumno"), rs.getString("codigo"),
                rs.getObject("fecha", LocalDate.class), rs.getString("motivo"),
                rs.getString("estado"), rs.getTimestamp("solicitado_en").toInstant(),
                rs.getString("observacion_revision"), rs.getLong("version")));
    }

    @Transactional
    public void revisar(UUID id, Revision revision, UUID revisor) {
        if (revision == null || !List.of("APROBADA", "RECHAZADA").contains(revision.estado()))
            throw new IllegalArgumentException("Selecciona aprobar o rechazar la justificación.");
        String observacion = revision.observacion() == null ? "" : revision.observacion().trim();
        if (observacion.length() > 500)
            throw new IllegalArgumentException("La observación no puede superar 500 caracteres.");
        int actualizadas = jdbc.update("""
            UPDATE justificaciones_asistencia
            SET estado=?, observacion_revision=?, revisado_por_usuario_id=?,
                revisado_en=CURRENT_TIMESTAMP, actualizado_en=CURRENT_TIMESTAMP, version=version+1
            WHERE id=? AND estado='PENDIENTE' AND version=?
            """, revision.estado(), observacion.isEmpty() ? null : observacion,
            revisor, id, revision.version());
        if (actualizadas != 1)
            throw new ConflictoDeDatosException("La solicitud ya fue revisada o cambió. Actualiza la lista.");
    }
}
