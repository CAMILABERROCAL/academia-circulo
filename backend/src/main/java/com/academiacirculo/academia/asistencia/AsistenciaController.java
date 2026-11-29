package com.academiacirculo.academia.asistencia;

import java.util.List;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import com.academiacirculo.academia.security.service.UsuarioPrincipal;

@RestController
public class AsistenciaController {
    private final AsistenciaService service;
    public AsistenciaController(AsistenciaService service) { this.service = service; }
    public record Solicitud(@NotBlank @Pattern(regexp="AC1:[A-Za-z0-9_-]{43}", message="QR no válido.") String token,
            @NotBlank @Pattern(regexp="ENTRADA|SALIDA") String tipo) {}

    @PostMapping("/api/estudiante/mi-qr")
    @PreAuthorize("hasAuthority('ROLE_ESTUDIANTE')")
    public ResponseEntity<AsistenciaService.Qr> qr(@AuthenticationPrincipal UsuarioPrincipal usuario) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(service.generar(usuario.getUsuarioId()));
    }
    public record SolicitudCelular(@NotBlank @Pattern(regexp="[+0-9()\\s-]{9,20}", message="Celular no válido.") String celular,
            @NotBlank @Pattern(regexp="ENTRADA|SALIDA") String tipo) {}

    @PostMapping("/api/portero/marcaciones-por-celular")
    @PreAuthorize("hasAuthority('ROLE_PORTERO')")
    public ResponseEntity<AsistenciaService.Marcacion> marcarPorCelular(@Valid @RequestBody SolicitudCelular solicitud,
            @AuthenticationPrincipal UsuarioPrincipal usuario) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
            .body(service.marcarPorCelular(solicitud.celular(), solicitud.tipo(), usuario.getUsuarioId()));
    }
    @PostMapping("/api/portero/marcaciones")
    @PreAuthorize("hasAuthority('ROLE_PORTERO')")
    public ResponseEntity<AsistenciaService.Marcacion> marcar(@Valid @RequestBody Solicitud solicitud,
            @AuthenticationPrincipal UsuarioPrincipal usuario) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
            .body(service.marcar(solicitud.token(), solicitud.tipo(), usuario.getUsuarioId()));
    }
    @GetMapping("/api/portero/asistencias")
    @PreAuthorize("hasAuthority('ROLE_PORTERO')")
    public ResponseEntity<List<AsistenciaService.Registro>> hoy() {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(service.hoy());
    }
    @GetMapping("/api/estudiante/mis-asistencias")
    @PreAuthorize("hasAuthority('ROLE_ESTUDIANTE')")
    public ResponseEntity<List<AsistenciaService.Registro>> propias(@AuthenticationPrincipal UsuarioPrincipal usuario) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(service.propias(usuario.getUsuarioId()));
    }
}
