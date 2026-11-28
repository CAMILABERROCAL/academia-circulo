package com.academiacirculo.academia.usuarios.repository;

import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import com.academiacirculo.academia.auth.dto.TipoAcceso;

@Repository
public class AccesoCelularRepository {
    private final JdbcTemplate jdbcTemplate;
    public AccesoCelularRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    public List<UUID> buscarCandidatos(TipoAcceso tipoAcceso, String celular, String codigoAlumno) {
        if (tipoAcceso != TipoAcceso.ALUMNO) return List.of();
        if (celular == null || !celular.matches("^(?:\\+51)?9[0-9]{8}$")) {
            throw new IllegalArgumentException("El celular no tiene un formato válido.");
        }
        String numero = celular.startsWith("+51") ? celular.substring(3) : celular;
        // LIMIT 2 permite rechazar duplicados antiguos sin elegir arbitrariamente una cuenta.
        return jdbcTemplate.query("""
                SELECT u.id FROM usuarios u
                WHERE u.telefono IN (?, ?)
                  AND EXISTS (SELECT 1 FROM usuario_roles ur JOIN roles r ON r.id=ur.rol_id
                              WHERE ur.usuario_id=u.id AND r.codigo='ROLE_ESTUDIANTE')
                ORDER BY u.id LIMIT 2
                """, (rs, fila) -> rs.getObject("id", UUID.class), numero, "+51" + numero);
    }
}
