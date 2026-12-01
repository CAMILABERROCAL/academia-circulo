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
    public record Solicitud(@NotBlank @Pattern(regexp="AC1:[A-Za-z0-9_-]{43}|AC2:[0-9a-fA-F-]{36}", message="QR no válido.") String token,
            @NotBlank @Pattern(regexp="ENTRADA|SALIDA") String tipo) {}
    public record SolicitudManual(@jakarta.validation.constraints.NotNull java.util.UUID estudianteId,
            @NotBlank @Pattern(regexp="ENTRADA|SALIDA") String tipo) {}
    public record SolicitudRevision(@NotBlank @jakarta.validation.constraints.Size(min=5,max=500) String motivo) {}
    public record SolicitudCorreccion(@NotBlank @Pattern(regexp="PUNTUAL|TARDANZA") String estado,
            @NotBlank @jakarta.validation.constraints.Size(min=5,max=500) String motivo) {}

    @GetMapping("/api/secretaria/asistencias")
    @PreAuthorize("hasAuthority('ROLE_SECRETARIA')")
    public ResponseEntity<List<AsistenciaService.Registro>> consultarSecretaria(@RequestParam String mes) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(service.consultarSecretaria(mes));
    }

    @GetMapping("/api/admin/asistencias")
    @PreAuthorize("hasAuthority('ROLE_ADMIN')")
    public ResponseEntity<List<AsistenciaService.Registro>> consultarAdministrador(@RequestParam String mes) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(service.consultarSecretaria(mes));
    }

    @GetMapping("/api/asistencias/{id}/historial")
    @PreAuthorize("hasAnyAuthority('ROLE_SECRETARIA','ROLE_ADMIN')")
    public ResponseEntity<List<AsistenciaService.CambioHistorial>> historial(@PathVariable java.util.UUID id) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(service.consultarHistorial(id));
    }

    @PostMapping("/api/secretaria/asistencias/{id}/justificacion")
    @PreAuthorize("hasAuthority('ROLE_SECRETARIA')")
    public ResponseEntity<AsistenciaService.Registro> justificar(@PathVariable java.util.UUID id,
            @Valid @RequestBody SolicitudRevision solicitud, @AuthenticationPrincipal UsuarioPrincipal usuario) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
            .body(service.justificar(id, solicitud.motivo(), usuario.getUsuarioId()));
    }

    @PutMapping("/api/secretaria/asistencias/{id}/correccion")
    @PreAuthorize("hasAuthority('ROLE_SECRETARIA')")
    public ResponseEntity<AsistenciaService.Registro> corregir(@PathVariable java.util.UUID id,
            @Valid @RequestBody SolicitudCorreccion solicitud, @AuthenticationPrincipal UsuarioPrincipal usuario) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
            .body(service.corregir(id, solicitud.estado(), solicitud.motivo(), usuario.getUsuarioId()));
    }

    @PostMapping("/api/secretaria/estudiantes/{id}/qr")
    @PreAuthorize("hasAuthority('ROLE_SECRETARIA')")
    public ResponseEntity<AsistenciaService.Qr> qrSecretaria(@PathVariable java.util.UUID id) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(service.generarSecretaria(id));
    }
    @PostMapping("/api/estudiante/mi-qr")
    @PreAuthorize("hasAuthority('ROLE_ESTUDIANTE')")
    public ResponseEntity<AsistenciaService.Qr> qr(@AuthenticationPrincipal UsuarioPrincipal usuario) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(service.generar(usuario.getUsuarioId()));
    }
    @PostMapping("/api/portero/marcaciones")
    @PreAuthorize("hasAuthority('ROLE_PORTERO')")
    public ResponseEntity<AsistenciaService.Marcacion> marcar(@Valid @RequestBody Solicitud solicitud,
            @AuthenticationPrincipal UsuarioPrincipal usuario) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
            .body(service.marcar(solicitud.token(), solicitud.tipo(), usuario.getUsuarioId()));
    }
    @GetMapping("/api/portero/buscar-alumno")
    @PreAuthorize("hasAuthority('ROLE_PORTERO')")
    public ResponseEntity<AsistenciaService.AlumnoPortero> buscar(
            @RequestParam String celular) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(service.buscarPorCelular(celular));
    }

    @PostMapping("/api/portero/marcaciones-manuales")
    @PreAuthorize("hasAuthority('ROLE_PORTERO')")
    public ResponseEntity<AsistenciaService.Marcacion> marcarManual(@Valid @RequestBody SolicitudManual solicitud,
            @AuthenticationPrincipal UsuarioPrincipal usuario) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
            .body(service.marcarManual(solicitud.estudianteId(), solicitud.tipo(), usuario.getUsuarioId()));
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
