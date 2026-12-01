package com.academiacirculo.academia.reportes;
import java.util.*;
import org.springframework.web.bind.annotation.*;
import org.springframework.http.*;
import org.springframework.security.access.prepost.PreAuthorize;
import com.academiacirculo.academia.asistencia.AsistenciaService;
@RestController @RequestMapping("/api/admin") @PreAuthorize("hasAuthority('ROLE_ADMIN')")
public class ReportesAcademicosController {
 private final ReportesAcademicos reportes;private final AsistenciaService asistencia;
 public ReportesAcademicosController(ReportesAcademicos reportes,AsistenciaService asistencia){this.reportes=reportes;this.asistencia=asistencia;}
 @GetMapping("/resumen-academico") public ResponseEntity<Map<String,Object>> resumen(@RequestParam String mes){return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(reportes.resumen(mes));}
 @GetMapping("/asistencias") public ResponseEntity<List<AsistenciaService.Registro>> asistencia(@RequestParam String mes){return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(asistencia.consultarSecretaria(mes));}
 @GetMapping("/reportes/{tipo}/excel") public ResponseEntity<byte[]> excel(@PathVariable String tipo,@RequestParam String mes) throws java.io.IOException {
  byte[] contenido=reportes.excel(tipo,mes);
  return ResponseEntity.ok().cacheControl(CacheControl.noStore()).contentType(MediaType.parseMediaType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet")).header(HttpHeaders.CONTENT_DISPOSITION,"attachment; filename="+tipo+"-"+mes+".xlsx").body(contenido);
 }
}
