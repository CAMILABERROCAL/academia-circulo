package com.academiacirculo.academia.notas.repository;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class NotasRepository {

    private final JdbcTemplate jdbcTemplate;

    public NotasRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    public boolean existeCiclo(UUID cicloId) {
        Boolean existe = jdbcTemplate.queryForObject(
                "SELECT EXISTS (SELECT 1 FROM ciclos WHERE id = ?)",
                Boolean.class,
                cicloId);
        return Boolean.TRUE.equals(existe);
    }

    public String buscarNombreCiclo(UUID cicloId) {
        return jdbcTemplate.queryForObject(
                "SELECT nombre FROM ciclos WHERE id = ?",
                String.class,
                cicloId);
    }

    public void crearBorradorSiNoExiste(UUID cicloId, int semana, UUID usuarioId) {
        jdbcTemplate.update("""
                INSERT INTO publicaciones_notas (ciclo_id, semana, creado_por)
                VALUES (?, ?, ?)
                ON CONFLICT (ciclo_id, semana) DO NOTHING
                """, cicloId, semana, usuarioId);
    }

    public Optional<PublicacionFila> buscarPublicacion(UUID cicloId, int semana) {
        return jdbcTemplate.query("""
                SELECT id, ciclo_id, semana, estado, publicado_en
                FROM publicaciones_notas
                WHERE ciclo_id = ? AND semana = ?
                """, rs -> rs.next()
                ? Optional.of(new PublicacionFila(
                        rs.getObject("id", UUID.class),
                        rs.getObject("ciclo_id", UUID.class),
                        rs.getInt("semana"),
                        rs.getString("estado"),
                        rs.getObject("publicado_en", OffsetDateTime.class)))
                : Optional.empty(), cicloId, semana);
    }

    public Optional<PublicacionFila> bloquearPublicacion(UUID cicloId, int semana) {
        return jdbcTemplate.query("""
                SELECT id, ciclo_id, semana, estado, publicado_en
                FROM publicaciones_notas
                WHERE ciclo_id = ? AND semana = ?
                FOR UPDATE
                """, rs -> rs.next()
                ? Optional.of(new PublicacionFila(
                        rs.getObject("id", UUID.class),
                        rs.getObject("ciclo_id", UUID.class),
                        rs.getInt("semana"),
                        rs.getString("estado"),
                        rs.getObject("publicado_en", OffsetDateTime.class)))
                : Optional.empty(), cicloId, semana);
    }

    public void bloquearMatriculasActivas(UUID cicloId) {
        jdbcTemplate.query("""
                SELECT id
                FROM matriculas
                WHERE ciclo_id = ? AND estado = 'ACTIVA'
                ORDER BY id
                FOR UPDATE
                """, (rs, fila) -> rs.getObject("id", UUID.class), cicloId);
    }

    public List<AlumnoFila> listarAlumnosActivos(UUID cicloId) {
        return jdbcTemplate.query("""
                SELECT m.id AS matricula_id,
                       e.id AS estudiante_id,
                       e.codigo_estudiante,
                       u.nombres,
                       u.apellidos
                FROM matriculas m
                JOIN estudiantes e ON e.id = m.estudiante_id
                JOIN usuarios u ON u.id = e.usuario_id
                WHERE m.ciclo_id = ?
                  AND m.estado = 'ACTIVA'
                ORDER BY u.apellidos, u.nombres, e.id
                """, (rs, fila) -> new AlumnoFila(
                rs.getObject("matricula_id", UUID.class),
                rs.getObject("estudiante_id", UUID.class),
                rs.getString("codigo_estudiante"),
                rs.getString("nombres"),
                rs.getString("apellidos"),
                null,
                null), cicloId);
    }

    public List<AlumnoFila> listarNotas(UUID publicacionId) {
        return jdbcTemplate.query("""
                SELECT COALESCE(n.matricula_id, m.id) AS matricula_id,
                       COALESCE(n.estudiante_id, m.estudiante_id) AS estudiante_id,
                       e.codigo_estudiante,
                       u.nombres,
                       u.apellidos,
                       n.nota,
                       CASE WHEN p.estado = 'PUBLICADA' AND n.nota IS NOT NULL
                            THEN RANK() OVER (ORDER BY n.nota DESC)
                            ELSE NULL
                       END AS puesto
                FROM publicaciones_notas p
                LEFT JOIN matriculas m
                  ON p.estado = 'BORRADOR'
                 AND m.ciclo_id = p.ciclo_id
                 AND m.estado = 'ACTIVA'
                LEFT JOIN notas_semanales n
                  ON n.publicacion_id = p.id
                 AND (
                     (p.estado = 'BORRADOR'
                      AND n.estudiante_id = m.estudiante_id
                      AND n.matricula_id = m.id)
                     OR p.estado = 'PUBLICADA'
                 )
                JOIN estudiantes e
                  ON e.id = COALESCE(n.estudiante_id, m.estudiante_id)
                JOIN usuarios u ON u.id = e.usuario_id
                WHERE p.id = ?
                ORDER BY u.apellidos, u.nombres, e.id
                """, (rs, fila) -> new AlumnoFila(
                rs.getObject("matricula_id", UUID.class),
                rs.getObject("estudiante_id", UUID.class),
                rs.getString("codigo_estudiante"),
                rs.getString("nombres"),
                rs.getString("apellidos"),
                rs.getObject("nota") == null ? null : rs.getInt("nota"),
                rs.getObject("puesto") == null ? null : rs.getLong("puesto")), publicacionId);
    }

    public void reemplazarNotas(UUID publicacionId, List<NotaGuardada> notas) {
        jdbcTemplate.update(
                "DELETE FROM notas_semanales WHERE publicacion_id = ?",
                publicacionId);
        for (NotaGuardada nota : notas) {
            jdbcTemplate.update("""
                    INSERT INTO notas_semanales
                        (publicacion_id, estudiante_id, matricula_id, nota)
                    VALUES (?, ?, ?, ?)
                    """,
                    publicacionId,
                    nota.estudianteId(),
                    nota.matriculaId(),
                    nota.nota());
        }
    }

    public void eliminarNotasDeMatriculasNoActivas(UUID publicacionId) {
        jdbcTemplate.update("""
                DELETE FROM notas_semanales n
                USING publicaciones_notas p
                WHERE n.publicacion_id = p.id
                  AND p.id = ?
                  AND NOT EXISTS (
                      SELECT 1
                      FROM matriculas m
                      WHERE m.id = n.matricula_id
                        AND m.estudiante_id = n.estudiante_id
                        AND m.ciclo_id = p.ciclo_id
                        AND m.estado = 'ACTIVA'
                  )
                """, publicacionId);
    }

    public int contarNotasFaltantes(UUID publicacionId) {
        Integer faltantes = jdbcTemplate.queryForObject("""
                SELECT COUNT(*)
                FROM publicaciones_notas p
                JOIN matriculas m
                  ON m.ciclo_id = p.ciclo_id
                 AND m.estado = 'ACTIVA'
                LEFT JOIN notas_semanales n
                  ON n.publicacion_id = p.id
                 AND n.estudiante_id = m.estudiante_id
                 AND n.matricula_id = m.id
                WHERE p.id = ?
                  AND n.id IS NULL
                """, Integer.class, publicacionId);
        return faltantes == null ? 0 : faltantes;
    }

    public int contarAlumnosActivos(UUID cicloId) {
        Integer cantidad = jdbcTemplate.queryForObject("""
                SELECT COUNT(*)
                FROM matriculas
                WHERE ciclo_id = ? AND estado = 'ACTIVA'
                """, Integer.class, cicloId);
        return cantidad == null ? 0 : cantidad;
    }

    public boolean publicar(UUID publicacionId, UUID usuarioId) {
        return jdbcTemplate.update("""
                UPDATE publicaciones_notas
                SET estado = 'PUBLICADA',
                    publicado_por = ?,
                    publicado_en = CURRENT_TIMESTAMP
                WHERE id = ? AND estado = 'BORRADOR'
                """, usuarioId, publicacionId) == 1;
    }

    public Optional<NotaPersonalFila> buscarNotaActual(UUID estudianteId) {
        return jdbcTemplate.query("""
                WITH ranking AS (
                    SELECT p.ciclo_id,
                           p.semana,
                           p.publicado_en,
                           n.estudiante_id,
                           n.nota,
                           RANK() OVER (
                               PARTITION BY p.id
                               ORDER BY n.nota DESC
                           ) AS puesto
                    FROM publicaciones_notas p
                    JOIN notas_semanales n ON n.publicacion_id = p.id
                    WHERE p.estado = 'PUBLICADA'
                )
                SELECT r.ciclo_id, c.nombre AS ciclo_nombre, r.semana,
                       r.nota, r.puesto, r.publicado_en
                FROM matriculas m
                JOIN ciclos c ON c.id = m.ciclo_id
                JOIN ranking r ON r.ciclo_id = m.ciclo_id
                WHERE m.estudiante_id = ?
                  AND m.estado = 'ACTIVA'
                  AND r.estudiante_id = m.estudiante_id
                ORDER BY r.semana DESC
                LIMIT 1
                """, rs -> rs.next()
                ? Optional.of(new NotaPersonalFila(
                        rs.getObject("ciclo_id", UUID.class),
                        rs.getString("ciclo_nombre"),
                        rs.getInt("semana"),
                        rs.getInt("nota"),
                        rs.getLong("puesto"),
                        rs.getObject("publicado_en", OffsetDateTime.class)))
                : Optional.empty(), estudianteId);
    }

    public List<PublicacionResumenFila> listarPublicaciones(UUID cicloId) {
        return jdbcTemplate.query("""
                SELECT p.id, p.ciclo_id, c.nombre AS ciclo_nombre,
                       p.semana, p.publicado_en
                FROM publicaciones_notas p
                JOIN ciclos c ON c.id = p.ciclo_id
                WHERE p.ciclo_id = ? AND p.estado = 'PUBLICADA'
                ORDER BY p.semana DESC
                """, (rs, fila) -> new PublicacionResumenFila(
                rs.getObject("id", UUID.class),
                rs.getObject("ciclo_id", UUID.class),
                rs.getString("ciclo_nombre"),
                rs.getInt("semana"),
                rs.getObject("publicado_en", OffsetDateTime.class)), cicloId);
    }

    public Optional<PublicacionResumenFila> buscarPublicacionPublicada(
            UUID cicloId, int semana) {
        return jdbcTemplate.query("""
                SELECT p.id, p.ciclo_id, c.nombre AS ciclo_nombre,
                       p.semana, p.publicado_en
                FROM publicaciones_notas p
                JOIN ciclos c ON c.id = p.ciclo_id
                WHERE p.ciclo_id = ? AND p.semana = ?
                  AND p.estado = 'PUBLICADA'
                """, rs -> rs.next()
                ? Optional.of(new PublicacionResumenFila(
                        rs.getObject("id", UUID.class),
                        rs.getObject("ciclo_id", UUID.class),
                        rs.getString("ciclo_nombre"),
                        rs.getInt("semana"),
                        rs.getObject("publicado_en", OffsetDateTime.class)))
                : Optional.empty(), cicloId, semana);
    }

    public record PublicacionFila(
            UUID id, UUID cicloId, int semana, String estado,
            OffsetDateTime publicadoEn) {}

    public record AlumnoFila(
            UUID matriculaId, UUID estudianteId, String codigoEstudiante,
            String nombres, String apellidos, Integer nota, Long puesto) {}

    public record NotaGuardada(UUID estudianteId, UUID matriculaId, int nota) {}

    public record NotaPersonalFila(
            UUID cicloId, String cicloNombre, int semana, int nota,
            long puesto, OffsetDateTime publicadoEn) {}

    public record PublicacionResumenFila(
            UUID id, UUID cicloId, String cicloNombre, int semana,
            OffsetDateTime publicadoEn) {}
}
