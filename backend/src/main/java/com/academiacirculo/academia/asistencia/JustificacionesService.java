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
            String observacionRevision, long version, boolean tieneArchivo) {}
    public record Revision(String estado, String observacion, long version) {}

    @Transactional(readOnly = true)
    public List<Justificacion> listar() {
        return jdbc.query("""
            SELECT j.id, j.asistencia_id, u.nombres || ' ' || u.apellidos alumno,
                   e.codigo_estudiante codigo, s.fecha, j.motivo, j.estado,
                   j.solicitado_en, j.observacion_revision, j.version, (j.archivo_clave IS NOT NULL) tiene_archivo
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
                rs.getString("observacion_revision"), rs.getLong("version"), rs.getBoolean("tiene_archivo")));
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


    public record Inasistencia(UUID asistenciaId, UUID id, LocalDate fecha, String motivo,
            String estado, Instant solicitadoEn, String observacionRevision, boolean tieneArchivo) {}

    @Transactional(readOnly = true)
    public List<Inasistencia> listarPropias(UUID usuario) {
        return jdbc.query("""
            SELECT a.id asistencia_id, j.id, s.fecha, j.motivo, j.estado,
                   j.solicitado_en, j.observacion_revision, (j.archivo_clave IS NOT NULL) tiene_archivo
            FROM asistencias a
            JOIN sesiones_clase s ON s.id=a.sesion_clase_id
            JOIN matriculas m ON m.id=a.matricula_id
            JOIN estudiantes e ON e.id=m.estudiante_id
            LEFT JOIN justificaciones_asistencia j ON j.asistencia_id=a.id
            WHERE e.usuario_id=? AND a.estado='AUSENTE'
            ORDER BY s.fecha DESC
            LIMIT 200
            """, (rs, n) -> new Inasistencia(
                rs.getObject("asistencia_id", UUID.class), rs.getObject("id", UUID.class),
                rs.getObject("fecha", LocalDate.class), rs.getString("motivo"),
                rs.getString("estado"),
                rs.getTimestamp("solicitado_en") == null ? null : rs.getTimestamp("solicitado_en").toInstant(),
                rs.getString("observacion_revision"), rs.getBoolean("tiene_archivo")), usuario);
    }

    @Transactional
    public void solicitar(UUID asistenciaId, String motivo, UUID usuario) {
        if (motivo == null || motivo.isBlank() || motivo.trim().length() > 1000)
            throw new IllegalArgumentException("Explica el motivo en un máximo de 1000 caracteres.");
        int propias = jdbc.queryForObject("""
            SELECT COUNT(*) FROM asistencias a
            JOIN matriculas m ON m.id=a.matricula_id
            JOIN estudiantes e ON e.id=m.estudiante_id
            WHERE a.id=? AND e.usuario_id=? AND a.estado='AUSENTE'
            """, Integer.class, asistenciaId, usuario);
        if (propias == 0)
            throw new IllegalArgumentException("La inasistencia no existe, no te pertenece o no está registrada como ausente.");
        try {
            jdbc.update("""
                INSERT INTO justificaciones_asistencia
                    (asistencia_id, motivo, estado, solicitado_por_usuario_id, version)
                VALUES (?, ?, 'PENDIENTE', ?, 0)
                """, asistenciaId, motivo.trim(), usuario);
        } catch (org.springframework.dao.DuplicateKeyException ex) {
            throw new ConflictoDeDatosException("Ya existe una solicitud activa para esta inasistencia.");
        }
    }

}
