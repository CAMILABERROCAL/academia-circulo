package com.academiacirculo.academia.asistencia;

import java.util.List;
import java.util.UUID;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import com.academiacirculo.academia.security.service.UsuarioPrincipal;

@RestController
@RequestMapping("/api/secretaria/justificaciones")
@PreAuthorize("hasAuthority('ROLE_SECRETARIA')")
public class JustificacionesController {
    private final JustificacionesService service;
    public JustificacionesController(JustificacionesService service) { this.service = service; }

    public record SolicitudRevision(
        @NotNull @Pattern(regexp="APROBADA|RECHAZADA") String estado,
        @Size(max=500) String observacion,
        @NotNull Long version) {}

    @GetMapping
    public ResponseEntity<List<JustificacionesService.Justificacion>> listar() {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(service.listar());
    }

    @PostMapping("/{id}/revision")
    public ResponseEntity<Void> revisar(@PathVariable UUID id, @Valid @RequestBody SolicitudRevision solicitud,
            @AuthenticationPrincipal UsuarioPrincipal usuario) {
        service.revisar(id, new JustificacionesService.Revision(
            solicitud.estado(), solicitud.observacion(), solicitud.version()), usuario.getUsuarioId());
        return ResponseEntity.noContent().cacheControl(CacheControl.noStore()).build();
    }


}
