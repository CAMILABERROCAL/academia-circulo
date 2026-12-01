package com.academiacirculo.academia.ciclos.service;

import java.time.LocalTime;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import com.academiacirculo.academia.shared.exception.RecursoNoEncontradoException;

@Service
public class EditarHorarioTurnoService {
    private final JdbcTemplate jdbc;
    public EditarHorarioTurnoService(JdbcTemplate jdbc) { this.jdbc = jdbc; }

    public record Cambio(int diaSemana, LocalTime horaEntrada, LocalTime horaSalida, String motivo) {}
    private record Anterior(int dia, LocalTime entrada, LocalTime salida, UUID cicloId) {}

    @Transactional
    @PreAuthorize("hasAuthority('ROLE_SECRETARIA')")
    public void actualizar(UUID turnoId, UUID horarioId, Cambio cambio, UUID responsableId) {
        if (cambio == null || cambio.diaSemana() < 1 || cambio.diaSemana() > 7
                || cambio.horaEntrada() == null || cambio.horaSalida() == null
                || !cambio.horaSalida().isAfter(cambio.horaEntrada())
                || cambio.horaEntrada().getSecond() != 0 || cambio.horaEntrada().getNano() != 0
                || cambio.horaSalida().getSecond() != 0 || cambio.horaSalida().getNano() != 0
                || cambio.motivo() == null || cambio.motivo().trim().length() < 5
                || cambio.motivo().trim().length() > 500) {
            throw new IllegalArgumentException("Revisa el día, las horas y el motivo (5 a 500 caracteres).");
        }
        var anteriores = jdbc.query("""
                SELECT h.dia_semana, h.hora_entrada, h.hora_salida, t.ciclo_id
                FROM horarios_turno h JOIN turnos_ciclo t ON t.id = h.turno_id
                WHERE h.id = ? AND h.turno_id = ? FOR UPDATE
                """, (rs, n) -> new Anterior(rs.getInt("dia_semana"),
                rs.getObject("hora_entrada", LocalTime.class),
                rs.getObject("hora_salida", LocalTime.class),
                rs.getObject("ciclo_id", UUID.class)), horarioId, turnoId);
        if (anteriores.isEmpty()) throw new RecursoNoEncontradoException("No se encontró el horario del turno.");
        Anterior anterior = anteriores.getFirst();
        Integer duplicados = jdbc.queryForObject("""
                SELECT COUNT(*) FROM horarios_turno
                WHERE turno_id = ? AND dia_semana = ? AND id <> ?
                """, Integer.class, turnoId, cambio.diaSemana(), horarioId);
        if (duplicados != null && duplicados > 0)
            throw new IllegalArgumentException("Este turno ya tiene un horario para el día seleccionado.");
        jdbc.update("""
                UPDATE horarios_turno SET dia_semana = ?, hora_entrada = ?, hora_salida = ?,
                    actualizado_en = CURRENT_TIMESTAMP, version = version + 1
                WHERE id = ? AND turno_id = ?
                """, cambio.diaSemana(), cambio.horaEntrada(), cambio.horaSalida(), horarioId, turnoId);
        jdbc.update("""
                INSERT INTO auditoria_eventos (
                    usuario_id, modulo, accion, entidad_tipo, entidad_id, resultado, descripcion, metadata
                ) VALUES (?, 'CICLOS', 'EDITAR_HORARIO_TURNO', 'HORARIO_TURNO', ?, 'EXITOSO',
                    'Actualización del día y horas de entrada y salida del turno.',
                    jsonb_build_object(
                        'cicloId', CAST(? AS text), 'turnoId', CAST(? AS text), 'motivo', CAST(? AS text),
                        'anterior', jsonb_build_object('diaSemana', ?, 'horaEntrada', ?, 'horaSalida', ?),
                        'nuevo', jsonb_build_object('diaSemana', ?, 'horaEntrada', ?, 'horaSalida', ?)
                    ))
                """, responsableId, horarioId.toString(), anterior.cicloId().toString(), turnoId.toString(),
                cambio.motivo().trim(), anterior.dia(), anterior.entrada().toString(), anterior.salida().toString(),
                cambio.diaSemana(), cambio.horaEntrada().toString(), cambio.horaSalida().toString());
    }
}
