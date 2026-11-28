package com.academiacirculo.academia.matriculas.controller;
import java.util.*;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.*;
import org.springframework.http.*;
import org.springframework.security.access.prepost.PreAuthorize;
import com.academiacirculo.academia.matriculas.service.MovimientoMatriculaService;
@RestController
@RequestMapping("/api/secretaria/estudiantes/{estudianteId}/movimientos-matricula")
@PreAuthorize("hasAuthority('ROLE_SECRETARIA')")
public class MovimientoMatriculaController {
    private final MovimientoMatriculaService service;
    public MovimientoMatriculaController(MovimientoMatriculaService service) { this.service=service; }
    @PostMapping public ResponseEntity<Map<String,Object>> ejecutar(@PathVariable UUID estudianteId,
            @Valid @RequestBody MovimientoMatriculaService.Solicitud solicitud) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(service.ejecutar(estudianteId,solicitud));
    }
    @GetMapping public ResponseEntity<List<Map<String,Object>>> historial(@PathVariable UUID estudianteId) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(service.historial(estudianteId));
    }
}
