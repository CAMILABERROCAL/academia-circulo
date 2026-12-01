package com.academiacirculo.academia.ciclos.controller;
import java.util.UUID;
import org.springframework.web.bind.annotation.*;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import com.academiacirculo.academia.security.service.UsuarioPrincipal;
import com.academiacirculo.academia.ciclos.service.HorarioSemanalService;
@RestController
public class HorarioSemanalController {
 private final HorarioSemanalService service;
 public HorarioSemanalController(HorarioSemanalService service){this.service=service;}
 @GetMapping({"/api/secretaria/ciclos/{id}/horario-semanal","/api/admin/ciclos/{id}/horario-semanal"})
 @PreAuthorize("hasAnyAuthority('ROLE_SECRETARIA','ROLE_ADMIN')")
 public HorarioSemanalService.Horario consultar(@PathVariable UUID id){return service.consultar(id);}
 public record Tipo(String tipo){}
 @PutMapping("/api/secretaria/ciclos/{id}/tipo") @PreAuthorize("hasAuthority('ROLE_SECRETARIA')")
 @ResponseStatus(org.springframework.http.HttpStatus.NO_CONTENT)
 public void tipo(@PathVariable UUID id,@RequestBody Tipo tipo){service.clasificar(id,tipo.tipo());}
 public record Cambio(HorarioSemanalService.Bloque bloque,String motivo){}
 @PutMapping("/api/secretaria/ciclos/{id}/horario-semanal") @PreAuthorize("hasAuthority('ROLE_SECRETARIA')")
 @ResponseStatus(org.springframework.http.HttpStatus.NO_CONTENT)
 public void cambiar(@PathVariable UUID id,@RequestBody Cambio c,@AuthenticationPrincipal UsuarioPrincipal u){service.corregir(id,c.bloque(),c.motivo(),u.getUsuarioId());}
}
