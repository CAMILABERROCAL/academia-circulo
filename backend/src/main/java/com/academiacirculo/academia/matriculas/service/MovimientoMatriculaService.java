package com.academiacirculo.academia.matriculas.service;

import java.util.UUID;
import java.util.Map;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.context.SecurityContextHolder;
import com.academiacirculo.academia.security.service.UsuarioPrincipal;
import com.academiacirculo.academia.matriculas.repository.RegistroMatriculaRepository;
import com.academiacirculo.academia.matriculas.dto.RegistrarMatriculaRequest;
import com.academiacirculo.academia.shared.exception.ConflictoDeDatosException;
import com.academiacirculo.academia.shared.exception.RecursoNoEncontradoException;
import jakarta.validation.constraints.*;

@Service
public class MovimientoMatriculaService {
    public enum Accion { CAMBIO, CONTINUIDAD, RETIRO }
    public record Solicitud(@NotNull UUID matriculaAnteriorId, @NotNull Accion accion,
        UUID cicloId, UUID turnoId, @NotBlank @Size(max=500) String motivo) {}
    private final JdbcTemplate jdbc;
    private final RegistroMatriculaRepository repository;
    private final RegistroMatriculaService registro;
    public MovimientoMatriculaService(JdbcTemplate jdbc, RegistroMatriculaRepository repository, RegistroMatriculaService registro) {
        this.jdbc=jdbc; this.repository=repository; this.registro=registro;
    }
    @Transactional
    @PreAuthorize("hasAuthority('ROLE_SECRETARIA')")
    public Map<String,Object> ejecutar(UUID estudianteId, Solicitud solicitud) {
        jdbc.queryForList("SELECT pg_advisory_xact_lock(20261202)");
        if (!repository.bloquearEstudiante(estudianteId).orElseThrow(() -> new RecursoNoEncontradoException("Alumno no encontrado.")))
            throw new ConflictoDeDatosException("La cuenta del alumno debe estar activa.");
        var anteriores=jdbc.query("SELECT ciclo_id FROM matriculas WHERE id=? AND estudiante_id=? AND estado='ACTIVA' FOR UPDATE",
            (rs,n)->rs.getObject(1,UUID.class),solicitud.matriculaAnteriorId(),estudianteId);
        if (anteriores.isEmpty()) throw new ConflictoDeDatosException("La matrícula cambió. Actualiza la ficha antes de continuar.");
        if (solicitud.accion()!=Accion.RETIRO) {
            if (solicitud.cicloId()==null || solicitud.turnoId()==null) throw new IllegalArgumentException("Selecciona el nuevo ciclo y turno.");
            if (anteriores.getFirst().equals(solicitud.cicloId())) throw new ConflictoDeDatosException("Selecciona un ciclo diferente al actual.");
        }
        var principal=(UsuarioPrincipal)SecurityContextHolder.getContext().getAuthentication().getPrincipal();
        jdbc.update("UPDATE matriculas SET estado=?,cerrada_en=CURRENT_TIMESTAMP,actualizado_en=CURRENT_TIMESTAMP,version=version+1 WHERE id=?",
            solicitud.accion()==Accion.RETIRO ? "RETIRADA" : "FINALIZADA",solicitud.matriculaAnteriorId());
        UUID nueva=null;
        if (solicitud.accion()!=Accion.RETIRO) {
            var creada=registro.registrar(new RegistrarMatriculaRequest(estudianteId,solicitud.cicloId(),solicitud.turnoId()));
            nueva=creada.matriculaId();
            jdbc.update("UPDATE matriculas SET matricula_anterior_id=? WHERE id=?",solicitud.matriculaAnteriorId(),nueva);
        }
        UUID movimiento=jdbc.queryForObject("""
            INSERT INTO movimientos_matricula(estudiante_id,matricula_anterior_id,matricula_nueva_id,accion,motivo,responsable_id)
            VALUES (?,?,?,?,?,?) RETURNING id
            """,UUID.class,estudianteId,solicitud.matriculaAnteriorId(),nueva,solicitud.accion().name(),solicitud.motivo().strip(),principal.getUsuarioId());
        return Map.of("movimientoId",movimiento,"estado",solicitud.accion()==Accion.RETIRO ? "RETIRADA" : "ACTIVA");
    }
    @Transactional(readOnly=true)
    @PreAuthorize("hasAuthority('ROLE_SECRETARIA')")
    public java.util.List<Map<String,Object>> historial(UUID estudianteId) {
        return jdbc.queryForList("""
            SELECT m.accion,m.motivo,m.creado_en AS "creadoEn",u.nombres || ' ' || u.apellidos AS responsable,
                   c.nombre AS "cicloAnterior",cn.nombre AS "cicloNuevo"
            FROM movimientos_matricula m JOIN usuarios u ON u.id=m.responsable_id
            JOIN matriculas a ON a.id=m.matricula_anterior_id JOIN ciclos c ON c.id=a.ciclo_id
            LEFT JOIN matriculas n ON n.id=m.matricula_nueva_id LEFT JOIN ciclos cn ON cn.id=n.ciclo_id
            WHERE m.estudiante_id=? ORDER BY m.creado_en DESC,m.id
            """,estudianteId);
    }
}
