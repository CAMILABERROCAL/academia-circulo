package com.academiacirculo.academia.ciclos.repository;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import com.academiacirculo.academia.ciclos.dto.CicloResponse;

@Repository
public class CicloRepository {

    private final JdbcTemplate jdbcTemplate;

    public CicloRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    public void asegurarCalendario() {
        jdbcTemplate.execute("SELECT asegurar_ciclos_calendario((CURRENT_TIMESTAMP AT TIME ZONE 'America/Lima')::DATE)");
    }

    public List<CicloResponse> listar(
            int tamanio,
            long desplazamiento) {

        String sql = """
                SELECT id,
                       codigo,
                       nombre,
                       tipo_ciclo,
                       fecha_inicio,
                       fecha_fin,
                       duracion_meses,
                       estado
                FROM ciclos
                ORDER BY CASE estado WHEN 'ACTIVO' THEN 0 WHEN 'PLANIFICADO' THEN 1 ELSE 2 END,
                         CASE WHEN estado IN ('ACTIVO','PLANIFICADO') THEN fecha_inicio END ASC,
                         fecha_inicio DESC, codigo, id
                LIMIT ? OFFSET ?
                """;

        return jdbcTemplate.query(
                sql,
                (rs, fila) -> new CicloResponse(
                        rs.getObject("id", UUID.class),
                        rs.getString("codigo"),
                        rs.getString("nombre"),
                        rs.getString("tipo_ciclo"),
                        rs.getObject("fecha_inicio", LocalDate.class),
                        rs.getObject("fecha_fin", LocalDate.class),
                        rs.getInt("duracion_meses"),
                        rs.getString("estado")),
                tamanio,
                desplazamiento);
    }
}