package com.academiacirculo.academia.notas.controller;

import java.util.List;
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
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.academiacirculo.academia.apoderados.repository.AlumnoVinculadoRepository;
import com.academiacirculo.academia.estudiantes.repository.MiPerfilEstudianteRepository;
import com.academiacirculo.academia.notas.service.NotasService;
import com.academiacirculo.academia.notas.service.NotasExcelService;
import com.academiacirculo.academia.security.service.UsuarioPrincipal;
import com.academiacirculo.academia.shared.exception.RecursoNoEncontradoException;

@RestController
@RequestMapping("/api")
public class NotasConsultaController {

    private final NotasService notasService;
    private final NotasExcelService excelService;
    private final MiPerfilEstudianteRepository estudianteRepository;
    private final AlumnoVinculadoRepository alumnoVinculadoRepository;

    public NotasConsultaController(
            NotasService notasService,
            NotasExcelService excelService,
            MiPerfilEstudianteRepository estudianteRepository,
            AlumnoVinculadoRepository alumnoVinculadoRepository) {
        this.notasService = notasService;
        this.excelService = excelService;
        this.estudianteRepository = estudianteRepository;
        this.alumnoVinculadoRepository = alumnoVinculadoRepository;
    }

    @GetMapping("/estudiante/mi-nota")
    @PreAuthorize("hasAuthority('ROLE_ESTUDIANTE')")
    public ResponseEntity<NotasService.NotaPersonalResponse> consultarNotaPropia(
            @AuthenticationPrincipal UsuarioPrincipal principal) {
        UUID usuarioId = obtenerUsuarioId(principal);
        UUID estudianteId = estudianteRepository.buscarPorUsuarioId(usuarioId)
                .orElseThrow(() -> new RecursoNoEncontradoException(
                        "No se encontró tu perfil de estudiante."))
                .estudianteId();
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(notasService.consultarNotaActual(estudianteId));
    }

    @GetMapping("/apoderado/hijos/{estudianteId}/nota")
    @PreAuthorize("hasAuthority('ROLE_APODERADO')")
    public ResponseEntity<NotasService.NotaPersonalResponse> consultarNotaDeHijo(
            @PathVariable UUID estudianteId,
            @AuthenticationPrincipal UsuarioPrincipal principal) {
        UUID usuarioId = obtenerUsuarioId(principal);
        alumnoVinculadoRepository.buscarHijoPorId(usuarioId, estudianteId)
                .orElseThrow(() -> new RecursoNoEncontradoException(
                        "No se encontró el alumno solicitado."));
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(notasService.consultarNotaActual(estudianteId));
    }

    @GetMapping("/admin/notas/ciclos/{cicloId}")
    @PreAuthorize("hasAuthority('ROLE_ADMIN')")
    public ResponseEntity<List<NotasService.PublicacionResumen>> historial(
            @PathVariable UUID cicloId) {
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(notasService.historial(cicloId));
    }

    @GetMapping("/admin/notas/ciclos/{cicloId}/semanas/{semana}/ranking")
    @PreAuthorize("hasAuthority('ROLE_ADMIN')")
    public ResponseEntity<NotasService.PublicacionResponse> ranking(
            @PathVariable UUID cicloId,
            @PathVariable int semana) {
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(notasService.rankingPublicado(cicloId, semana));
    }

    @GetMapping("/admin/notas/ciclos/{cicloId}/semanas/{semana}/excel")
    @PreAuthorize("hasAuthority('ROLE_ADMIN')")
    public ResponseEntity<byte[]> exportarRankingExcel(
            @PathVariable UUID cicloId,
            @PathVariable int semana) {
        var publicacion = notasService.rankingPublicado(cicloId, semana);
        byte[] archivo = excelService.generar(publicacion, true);
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(
                        "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"))
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        "attachment; filename=ranking-semana-" + semana + ".xlsx")
                .cacheControl(CacheControl.noStore())
                .body(archivo);
    }

    private UUID obtenerUsuarioId(UsuarioPrincipal principal) {
        if (principal == null) {
            throw new AccessDeniedException("Debes iniciar sesión para consultar tus notas.");
        }
        return principal.getUsuarioId();
    }
}
