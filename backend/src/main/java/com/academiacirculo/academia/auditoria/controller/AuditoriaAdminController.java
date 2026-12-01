package com.academiacirculo.academia.auditoria.controller;

import java.util.List;

import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.academiacirculo.academia.auditoria.dto.EventoAuditoriaAdminResponse;
import com.academiacirculo.academia.auditoria.service.AuditoriaAdminService;

@RestController
@RequestMapping("/api/admin/auditoria")
@PreAuthorize("hasAuthority('ROLE_ADMIN')")
public class AuditoriaAdminController {

    private final AuditoriaAdminService service;

    public AuditoriaAdminController(AuditoriaAdminService service) {
        this.service = service;
    }

    @GetMapping
    public ResponseEntity<List<EventoAuditoriaAdminResponse>> listar(
            @RequestParam(name = "pagina", defaultValue = "0") int pagina,
            @RequestParam(name = "tamanio", defaultValue = "20") int tamanio,
            @RequestParam(name = "modulo", defaultValue = "") String modulo,
            @RequestParam(name = "resultado", defaultValue = "") String resultado) {
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(service.listar(pagina, tamanio, modulo, resultado));
    }
}
