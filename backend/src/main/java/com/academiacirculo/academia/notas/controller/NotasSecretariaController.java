package com.academiacirculo.academia.notas.controller;

import java.util.UUID;

import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.academiacirculo.academia.notas.service.NotasService;
import com.academiacirculo.academia.notas.service.NotasExcelService;
import com.academiacirculo.academia.notas.service.NotasService.NotaEntrada;
import com.academiacirculo.academia.security.service.UsuarioPrincipal;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;

@RestController
@RequestMapping("/api/secretaria/notas")
@PreAuthorize("hasAuthority('ROLE_SECRETARIA') and hasAuthority('NOTAS_EDITAR')")
public class NotasSecretariaController {

    private final NotasService notasService;
    private final NotasExcelService excelService;

    public NotasSecretariaController(
            NotasService notasService,
            NotasExcelService excelService) {
        this.notasService = notasService;
        this.excelService = excelService;
    }

    @GetMapping("/{cicloId}/{semana}")
    public ResponseEntity<NotasService.PublicacionResponse> obtenerBorrador(
            @PathVariable UUID cicloId,
            @PathVariable int semana,
            @AuthenticationPrincipal UsuarioPrincipal principal) {
        UUID usuarioId = obtenerUsuarioId(principal);
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(notasService.obtenerBorrador(cicloId, semana, usuarioId));
    }

    @PutMapping("/{cicloId}/{semana}")
    public ResponseEntity<NotasService.PublicacionResponse> guardarBorrador(
            @PathVariable UUID cicloId,
            @PathVariable int semana,
            @RequestBody @Valid GuardarNotasRequest solicitud,
            @AuthenticationPrincipal UsuarioPrincipal principal) {
        UUID usuarioId = obtenerUsuarioId(principal);
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(notasService.guardarBorrador(
                        cicloId, semana, usuarioId, solicitud.notas()));
    }

    @PostMapping("/{cicloId}/{semana}/publicar")
    public ResponseEntity<NotasService.PublicacionResponse> publicar(
            @PathVariable UUID cicloId,
            @PathVariable int semana,
            @AuthenticationPrincipal UsuarioPrincipal principal) {
        UUID usuarioId = obtenerUsuarioId(principal);
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(notasService.publicar(cicloId, semana, usuarioId));
    }

    @GetMapping("/{cicloId}/{semana}/excel")
    public ResponseEntity<byte[]> exportarExcel(
            @PathVariable UUID cicloId,
            @PathVariable int semana,
            @AuthenticationPrincipal UsuarioPrincipal principal) {
        UUID usuarioId = obtenerUsuarioId(principal);
        var publicacion = notasService.obtenerBorrador(cicloId, semana, usuarioId);
        byte[] archivo = excelService.generar(publicacion, false);
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(
                        "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"))
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        "attachment; filename=notas-semana-" + semana + ".xlsx")
                .cacheControl(CacheControl.noStore())
                .body(archivo);
    }

    private UUID obtenerUsuarioId(UsuarioPrincipal principal) {
        if (principal == null) {
            throw new AccessDeniedException("Debes iniciar sesión como secretaría.");
        }
        return principal.getUsuarioId();
    }

    public record GuardarNotasRequest(
            @NotNull java.util.List<@Valid NotaEntrada> notas) {}
}
