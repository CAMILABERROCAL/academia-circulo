package com.academiacirculo.academia.asistencia;

import java.util.List;
import java.util.UUID;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import com.academiacirculo.academia.security.service.UsuarioPrincipal;

@RestController
@RequestMapping("/api/estudiante/justificaciones")
@PreAuthorize("hasAuthority('ROLE_ESTUDIANTE')")
public class JustificacionesAlumnoController {
    private final JustificacionesService service;
    public JustificacionesAlumnoController(JustificacionesService service) { this.service = service; }

    public record SolicitudAlumno(@NotNull UUID asistenciaId,
            @NotBlank @Size(min=5, max=1000) String motivo) {}

    @GetMapping
    public ResponseEntity<List<JustificacionesService.Inasistencia>> propias(
            @AuthenticationPrincipal UsuarioPrincipal usuario) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
            .body(service.listarPropias(usuario.getUsuarioId()));
    }

    @PostMapping
    public ResponseEntity<Void> solicitar(@Valid @RequestBody SolicitudAlumno solicitud,
            @AuthenticationPrincipal UsuarioPrincipal usuario) {
        service.solicitar(solicitud.asistenciaId(), solicitud.motivo(), usuario.getUsuarioId());
        return ResponseEntity.noContent().cacheControl(CacheControl.noStore()).build();
    }
}
