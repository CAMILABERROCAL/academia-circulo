package com.academiacirculo.academia.asistencia;
import java.util.*;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.http.*;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import com.academiacirculo.academia.security.service.UsuarioPrincipal;
@RestController
public class SolicitudesAsistenciaController {
 private final SolicitudesAsistenciaService service;
 public SolicitudesAsistenciaController(SolicitudesAsistenciaService service){this.service=service;}
 @GetMapping("/api/estudiante/justificaciones") @PreAuthorize("hasAuthority('ROLE_ESTUDIANTE')")
 public ResponseEntity<?> propias(@AuthenticationPrincipal UsuarioPrincipal u){return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(service.listar(u.getUsuarioId()));}
 @GetMapping("/api/secretaria/justificaciones") @PreAuthorize("hasAuthority('ROLE_SECRETARIA')")
 public ResponseEntity<?> lista(){return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(service.listar(null));}
 @PostMapping(value="/api/estudiante/justificaciones",consumes=MediaType.MULTIPART_FORM_DATA_VALUE) @PreAuthorize("hasAuthority('ROLE_ESTUDIANTE')")
 public Map<String,UUID> solicitar(@RequestParam UUID asistenciaId,@RequestParam String motivo,@RequestParam(required=false) MultipartFile archivo,@AuthenticationPrincipal UsuarioPrincipal u) throws java.io.IOException {return Map.of("id",service.solicitar(asistenciaId,motivo,u.getUsuarioId(),archivo));}
 public record Revision(boolean aprobar,String observacion){}
 @PutMapping("/api/secretaria/justificaciones/{id}") @PreAuthorize("hasAuthority('ROLE_SECRETARIA')") @ResponseStatus(HttpStatus.NO_CONTENT)
 public void revisar(@PathVariable UUID id,@RequestBody Revision r,@AuthenticationPrincipal UsuarioPrincipal u){service.revisar(id,r.aprobar(),r.observacion(),u.getUsuarioId());}
 @GetMapping("/api/estudiante/justificaciones/{id}/archivo") @PreAuthorize("hasAuthority('ROLE_ESTUDIANTE')")
 public ResponseEntity<byte[]> propio(@PathVariable UUID id,@AuthenticationPrincipal UsuarioPrincipal u){return archivo(service.descargar(id,u.getUsuarioId()));}
 @GetMapping("/api/secretaria/justificaciones/{id}/archivo") @PreAuthorize("hasAuthority('ROLE_SECRETARIA')")
 public ResponseEntity<byte[]> secretaria(@PathVariable UUID id){return archivo(service.descargar(id,null));}
 private ResponseEntity<byte[]> archivo(SolicitudesAsistenciaService.Archivo a){return ResponseEntity.ok().cacheControl(CacheControl.noStore()).contentType(MediaType.parseMediaType(a.mime())).header(HttpHeaders.CONTENT_DISPOSITION,ContentDisposition.attachment().filename(a.nombre()).build().toString()).header("X-Content-Type-Options","nosniff").body(a.contenido());}
}
