package com.academiacirculo.academia.pagos;

import java.time.*;
import java.util.*;
import jakarta.validation.Valid;
import org.springframework.http.*;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import com.academiacirculo.academia.security.service.UsuarioPrincipal;

@RestController
public class FinanzasController {
    private final FinanzasService service;
    private final ReportesFinancieros reportes;
    public FinanzasController(FinanzasService service,ReportesFinancieros reportes) {this.service=service;this.reportes=reportes;}
    @GetMapping({"/api/secretaria/finanzas","/api/admin/finanzas"})
    @PreAuthorize("hasAnyAuthority('ROLE_SECRETARIA','ROLE_ADMIN')")
    public ResponseEntity<?> listar(@RequestParam String mes) {
        LocalDate fecha=mes(mes);
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(Map.of("mensualidades",service.listar(fecha),"tarifas",service.tarifas()));
    }
    @PostMapping("/api/secretaria/finanzas/generar")
    @PreAuthorize("hasAuthority('ROLE_SECRETARIA')")
    public Map<String,Object> generar(@RequestParam String mes,@AuthenticationPrincipal UsuarioPrincipal usuario) {
        return Map.of("creadas",service.generar(mes(mes),usuario.getUsuarioId()));
    }
    @PostMapping("/api/secretaria/finanzas/{cuota}/cobrar")
    @PreAuthorize("hasAuthority('ROLE_SECRETARIA')")
    public Map<String,Object> cobrar(@PathVariable UUID cuota,@Valid @RequestBody FinanzasService.Cobro solicitud,@AuthenticationPrincipal UsuarioPrincipal usuario) {
        return service.cobrar(cuota,solicitud,usuario.getUsuarioId());
    }
    @PostMapping("/api/secretaria/finanzas/{cuota}/ajustar")
    @PreAuthorize("hasAuthority('ROLE_SECRETARIA')")
    public Map<String,Boolean> ajustar(@PathVariable UUID cuota,@Valid @RequestBody FinanzasService.Ajuste solicitud,@AuthenticationPrincipal UsuarioPrincipal usuario) {
        service.ajustar(cuota,solicitud,usuario.getUsuarioId()); return Map.of("ok",true);
    }
    @PostMapping("/api/secretaria/finanzas/pagos/{pago}/anular")
    @PreAuthorize("hasAuthority('ROLE_SECRETARIA')")
    public Map<String,Boolean> anular(@PathVariable UUID pago,@Valid @RequestBody FinanzasService.Motivo solicitud,@AuthenticationPrincipal UsuarioPrincipal usuario) {
        service.anular(pago,solicitud.motivo(),usuario.getUsuarioId()); return Map.of("ok",true);
    }
    @PostMapping("/api/secretaria/finanzas/tarifas")
    @PreAuthorize("hasAuthority('ROLE_SECRETARIA')")
    public Map<String,Boolean> tarifa(@Valid @RequestBody FinanzasService.Tarifa solicitud,@AuthenticationPrincipal UsuarioPrincipal usuario) {service.tarifa(solicitud,usuario.getUsuarioId()); return Map.of("ok",true);}
    @GetMapping({"/api/secretaria/finanzas/{cuota}/historial","/api/admin/finanzas/{cuota}/historial"})
    @PreAuthorize("hasAnyAuthority('ROLE_SECRETARIA','ROLE_ADMIN')")
    public ResponseEntity<?> historial(@PathVariable UUID cuota) {return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(service.historial(cuota));}
    @GetMapping({"/api/secretaria/finanzas/{cuota}/pagos","/api/admin/finanzas/{cuota}/pagos"})
    @PreAuthorize("hasAnyAuthority('ROLE_SECRETARIA','ROLE_ADMIN')")
    public ResponseEntity<?> pagosDeCuota(@PathVariable UUID cuota) {return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(service.pagosDeCuota(cuota));}
    @GetMapping("/api/admin/finanzas/excel")
    @PreAuthorize("hasAuthority('ROLE_ADMIN')")
    public ResponseEntity<byte[]> excel(@RequestParam String mes) throws java.io.IOException {
        LocalDate fecha=mes(mes);
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).header(HttpHeaders.CONTENT_DISPOSITION,"attachment; filename=finanzas-"+YearMonth.from(fecha)+".xlsx")
            .contentType(MediaType.parseMediaType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet")).body(reportes.excel(fecha));
    }
    @GetMapping({"/api/secretaria/finanzas/pagos/{pago}/constancia","/api/admin/finanzas/pagos/{pago}/constancia"})
    @PreAuthorize("hasAnyAuthority('ROLE_SECRETARIA','ROLE_ADMIN')")
    public ResponseEntity<byte[]> constancia(@PathVariable UUID pago) throws java.io.IOException {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).header(HttpHeaders.CONTENT_DISPOSITION,"attachment; filename=constancia-"+pago+".pdf")
            .contentType(MediaType.APPLICATION_PDF).body(reportes.constancia(pago));
    }
    private static LocalDate mes(String mes) {
        try {return YearMonth.parse(mes).atDay(1);}catch(java.time.format.DateTimeParseException e){throw new IllegalArgumentException("Usa un mes con formato AAAA-MM.");}
    }
}
