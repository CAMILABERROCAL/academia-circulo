package com.academiacirculo.academia.pagos;
import java.util.*;
import org.springframework.http.*;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import com.academiacirculo.academia.security.service.UsuarioPrincipal;
@RestController
public class ConsultaSaldoController {
    private final ControlAccesoAlumno control;
    public ConsultaSaldoController(ControlAccesoAlumno control) {this.control=control;}
    @GetMapping("/api/estudiante/estado-acceso")
    @PreAuthorize("hasAuthority('ROLE_ESTUDIANTE')")
    public ResponseEntity<?> alumno(@AuthenticationPrincipal UsuarioPrincipal usuario) {return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(control.estado(usuario.getUsuarioId()));}
    @GetMapping("/api/apoderado/hijos/{alumno}/saldo")
    @PreAuthorize("hasAuthority('ROLE_APODERADO')")
    public ResponseEntity<?> apoderado(@PathVariable UUID alumno,@AuthenticationPrincipal UsuarioPrincipal usuario) {return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(Map.of("pendiente",control.saldoApoderado(usuario.getUsuarioId(),alumno)));}
}
