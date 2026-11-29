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
import org.springframework.web.multipart.MultipartFile;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.core.io.Resource;
import java.io.IOException;
import com.academiacirculo.academia.security.service.UsuarioPrincipal;

@RestController
@RequestMapping("/api/estudiante/justificaciones")
@PreAuthorize("hasAuthority('ROLE_ESTUDIANTE')")
public class JustificacionesAlumnoController {
    private final JustificacionesService service;
    private final ArchivoJustificacionService archivos;
    public JustificacionesAlumnoController(JustificacionesService service, ArchivoJustificacionService archivos) { this.service = service; this.archivos = archivos; }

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

    @PostMapping(value="/{asistenciaId}/archivo", consumes=MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<Void> adjuntar(@PathVariable UUID asistenciaId,
            @RequestPart("archivo") MultipartFile archivo,
            @AuthenticationPrincipal UsuarioPrincipal usuario) throws IOException {
        archivos.guardar(asistenciaId, usuario.getUsuarioId(), archivo);
        return ResponseEntity.noContent().cacheControl(CacheControl.noStore()).build();
    }

    @GetMapping("/{id}/archivo")
    public ResponseEntity<Resource> descargar(@PathVariable UUID id,
            @AuthenticationPrincipal UsuarioPrincipal usuario) {
        var archivo=archivos.descargar(id,false,usuario.getUsuarioId());
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
            .contentType(MediaType.parseMediaType(archivo.mime()))
            .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + archivo.nombre().replace("\"", "") + "\"")
            .body(archivo.recurso());
    }
}
