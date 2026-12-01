package com.academiacirculo.academia.estudiantes.controller;

import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.academiacirculo.academia.estudiantes.dto.PaginaEstudiantesResponse;
import com.academiacirculo.academia.estudiantes.service.FichaEstudianteService;

@RestController
@RequestMapping("/api/admin/estudiantes")
@PreAuthorize("hasAuthority('ROLE_ADMIN')")
public class ConsultaEstudiantesAdminController {

    private final FichaEstudianteService fichaEstudianteService;

    public ConsultaEstudiantesAdminController(FichaEstudianteService fichaEstudianteService) {
        this.fichaEstudianteService = fichaEstudianteService;
    }

    @GetMapping
    public ResponseEntity<PaginaEstudiantesResponse> listar(
            @RequestParam(name = "pagina", defaultValue = "0") int pagina,
            @RequestParam(name = "tamanio", defaultValue = "20") int tamanio,
            @RequestParam(name = "busqueda", defaultValue = "") String busqueda) {
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(fichaEstudianteService.listar(pagina, tamanio, busqueda));
    }
}
