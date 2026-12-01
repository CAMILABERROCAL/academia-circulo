package com.academiacirculo.academia.ciclos.controller;

import java.time.LocalTime;
import java.util.UUID;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import com.academiacirculo.academia.ciclos.service.EditarHorarioTurnoService;
import com.academiacirculo.academia.security.service.UsuarioPrincipal;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

@RestController
@RequestMapping("/api/secretaria/turnos")
@PreAuthorize("hasAuthority('ROLE_SECRETARIA')")
public class EditarHorarioTurnoController {
    private final EditarHorarioTurnoService service;
    public EditarHorarioTurnoController(EditarHorarioTurnoService service) { this.service = service; }

    public record Solicitud(
            @Min(1) @Max(7) int diaSemana,
            @NotNull LocalTime horaEntrada,
            @NotNull LocalTime horaSalida,
            @NotBlank @Size(min = 5, max = 500) String motivo) {}

    @PutMapping("/{turnoId}/horarios/{horarioId}")
    public ResponseEntity<Void> actualizar(
            @PathVariable UUID turnoId,
            @PathVariable UUID horarioId,
            @Valid @RequestBody Solicitud solicitud,
            @AuthenticationPrincipal UsuarioPrincipal usuario) {
        service.actualizar(turnoId, horarioId,
                new EditarHorarioTurnoService.Cambio(solicitud.diaSemana(), solicitud.horaEntrada(),
                        solicitud.horaSalida(), solicitud.motivo()),
                usuario.getUsuarioId());
        return ResponseEntity.noContent().cacheControl(CacheControl.noStore()).build();
    }
}
