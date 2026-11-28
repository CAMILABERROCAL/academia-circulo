package com.academiacirculo.academia.usuarios.controller;
import java.util.*;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import org.springframework.web.bind.annotation.*;
import org.springframework.http.*;
import org.springframework.security.access.prepost.PreAuthorize;
import com.academiacirculo.academia.usuarios.service.GestionCuentaService;
import com.academiacirculo.academia.auth.service.SesionesUsuarioService;
@RestController
public class GestionCuentaController {
    private final GestionCuentaService service;
    private final SesionesUsuarioService sesiones;
    public GestionCuentaController(GestionCuentaService service,SesionesUsuarioService sesiones) {this.service=service;this.sesiones=sesiones;}
    public record Estado(@NotNull Boolean activo) {}
    @GetMapping("/api/admin/personal")
    @PreAuthorize("hasAuthority('ROLE_ADMIN')")
    public ResponseEntity<List<Map<String,Object>>> listar(@RequestParam(defaultValue="") String busqueda) {
        if(busqueda.length()>120) throw new IllegalArgumentException("La búsqueda es demasiado larga.");
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(service.personal(busqueda));
    }
    @PostMapping("/api/admin/personal/{id}/estado")
    @PreAuthorize("hasAuthority('ROLE_ADMIN')")
    public ResponseEntity<Void> estado(@PathVariable UUID id,@Valid @RequestBody Estado solicitud) {
        var cambio=service.estado(id,solicitud.activo());
        sesiones.cerrarTodasLasSesiones(cambio.nombreUsuario());
        return ResponseEntity.noContent().cacheControl(CacheControl.noStore()).build();
    }
    @PostMapping("/api/secretaria/estudiantes/{id}/restablecer-password")
    @PreAuthorize("hasAuthority('ROLE_SECRETARIA')")
    public ResponseEntity<Map<String,String>> alumno(@PathVariable UUID id) { return clave(service.restablecer(id,true)); }
    @PostMapping("/api/secretaria/apoderados/{id}/restablecer-password")
    @PreAuthorize("hasAuthority('ROLE_SECRETARIA')")
    public ResponseEntity<Map<String,String>> apoderado(@PathVariable UUID id) {return clave(service.restablecer(id,false));}
    private ResponseEntity<Map<String,String>> clave(GestionCuentaService.Cambio cambio) {
        sesiones.cerrarTodasLasSesiones(cambio.nombreUsuario());
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(Map.of("passwordTemporal",cambio.passwordTemporal()));
    }
}
