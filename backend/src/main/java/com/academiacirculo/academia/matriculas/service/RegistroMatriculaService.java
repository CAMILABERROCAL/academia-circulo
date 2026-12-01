package com.academiacirculo.academia.matriculas.service;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.UUID;

import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import com.academiacirculo.academia.matriculas.dto.MatriculaRegistradaResponse;
import com.academiacirculo.academia.matriculas.dto.RegistrarMatriculaRequest;
import com.academiacirculo.academia.matriculas.repository.RegistroMatriculaRepository;
import com.academiacirculo.academia.security.service.UsuarioPrincipal;
import com.academiacirculo.academia.shared.exception.ConflictoDeDatosException;
import com.academiacirculo.academia.shared.exception.RecursoNoEncontradoException;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;

@Service
@Validated
public class RegistroMatriculaService {

    private static final ZoneId ZONA_ACADEMIA = ZoneId.of("America/Lima");

    private final RegistroMatriculaRepository repository;
    private final com.academiacirculo.academia.pagos.FinanzasService finanzas;
    private final org.springframework.jdbc.core.JdbcTemplate jdbc;

    public RegistroMatriculaService(
            RegistroMatriculaRepository repository, com.academiacirculo.academia.pagos.FinanzasService finanzas, org.springframework.jdbc.core.JdbcTemplate jdbc) {
        this.finanzas=finanzas;this.jdbc=jdbc;
        this.repository = repository;
    }

    @Transactional
    @PreAuthorize("hasAuthority('ROLE_SECRETARIA')")
    public MatriculaRegistradaResponse registrar(
            @NotNull @Valid RegistrarMatriculaRequest solicitud) {

        jdbc.queryForList("SELECT pg_advisory_xact_lock(20261202)");
        UUID responsableId = obtenerResponsableId();

        boolean estudianteHabilitado = repository
                .bloquearEstudiante(solicitud.estudianteId())
                .orElseThrow(() -> new RecursoNoEncontradoException(
                        "No se encontró el estudiante solicitado."));

        if (!estudianteHabilitado) {
            throw new ConflictoDeDatosException(
                    "El estudiante y su cuenta deben estar activos.");
        }

        String estadoCiclo = repository
                .bloquearCiclo(solicitud.cicloId())
                .orElseThrow(() -> new RecursoNoEncontradoException(
                        "No se encontró el ciclo solicitado."));

        if (!"PLANIFICADO".equals(estadoCiclo)
                && !"ACTIVO".equals(estadoCiclo)) {
            throw new ConflictoDeDatosException(
                    "Solo puedes matricular en ciclos planificados o activos.");
        }

        String estadoTurno = repository
                .bloquearTurno(
                        solicitud.turnoId(),
                        solicitud.cicloId())
                .orElseThrow(() -> new RecursoNoEncontradoException(
                        "No se encontró el turno dentro del ciclo seleccionado."));

        if (!"ACTIVO".equals(estadoTurno)) {
            throw new ConflictoDeDatosException(
                    "El turno seleccionado debe estar activo.");
        }

        if (!repository.tieneHorarios(solicitud.turnoId())) {
            throw new ConflictoDeDatosException(
                    "El turno seleccionado todavía no tiene horarios.");
        }

        if (repository.tieneMatriculaActiva(
                solicitud.estudianteId())) {
            throw new ConflictoDeDatosException(
                    "El estudiante ya tiene una matrícula activa.");
        }

        String codigo = "MAT-" + UUID.randomUUID();
        LocalDate fecha = LocalDate.now(ZONA_ACADEMIA);

        UUID matriculaId = repository.registrar(
                codigo,
                solicitud.estudianteId(),
                solicitud.cicloId(),
                solicitud.turnoId(),
                fecha);

        var beca=solicitud.beca();
        if(beca!=null) {
            com.academiacirculo.academia.pagos.FinanzasService.validarBeca(beca.tipo(),beca.porcentaje());
            LocalDate inicioCiclo=jdbc.queryForObject("SELECT fecha_inicio FROM ciclos WHERE id=?",LocalDate.class,solicitud.cicloId());
            LocalDate mesBeca=(inicioCiclo.isAfter(fecha)?inicioCiclo:fecha).withDayOfMonth(1);
            jdbc.update("UPDATE matriculas SET beca_tipo=?,beca_porcentaje=?,beca_mes=? WHERE id=?",
                beca.tipo().name(),beca.porcentaje(),mesBeca,matriculaId);
        } else {
            // Conserva la beca al cambiar o continuar; rendimiento solo conserva el mes de origen.
            jdbc.update("""
                UPDATE matriculas SET (beca_tipo,beca_porcentaje,beca_mes)=(
                    SELECT beca_tipo,beca_porcentaje,beca_mes FROM matriculas
                    WHERE estudiante_id=? AND id<>? ORDER BY creado_en DESC,id LIMIT 1)
                WHERE id=? AND EXISTS(SELECT 1 FROM matriculas WHERE estudiante_id=? AND id<>?)
                """,solicitud.estudianteId(),matriculaId,matriculaId,solicitud.estudianteId(),matriculaId);
        }
        finanzas.generarAlumno(solicitud.estudianteId(),fecha.withDayOfMonth(1),responsableId);

        repository.registrarAuditoria(
                responsableId,
                matriculaId,
                solicitud.estudianteId(),
                solicitud.cicloId(),
                solicitud.turnoId());

        return new MatriculaRegistradaResponse(
                matriculaId,
                codigo,
                solicitud.estudianteId(),
                solicitud.cicloId(),
                solicitud.turnoId(),
                fecha,
                "ACTIVA");
    }

    private UUID obtenerResponsableId() {
        var autenticacion = SecurityContextHolder.getContext()
                .getAuthentication();

        if (autenticacion == null
                || !autenticacion.isAuthenticated()
                || !(autenticacion.getPrincipal() instanceof UsuarioPrincipal principal)) {
            throw new AccessDeniedException(
                    "No se pudo identificar al responsable.");
        }

        return principal.getUsuarioId();
    }
}