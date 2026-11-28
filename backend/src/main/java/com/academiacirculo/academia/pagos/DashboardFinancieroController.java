package com.academiacirculo.academia.pagos;

import java.time.*;
import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.http.*;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

@RestController
public class DashboardFinancieroController {
    private final JdbcTemplate jdbc;
    public DashboardFinancieroController(JdbcTemplate jdbc) {this.jdbc=jdbc;}
    @GetMapping("/api/admin/dashboard")
    @PreAuthorize("hasAuthority('ROLE_ADMIN')")
    @Transactional(readOnly=true,isolation=org.springframework.transaction.annotation.Isolation.REPEATABLE_READ)
    public ResponseEntity<?> resumen(@RequestParam int anio) {
        if(anio<2000 || anio>LocalDate.now(FinanzasService.LIMA).getYear())throw new IllegalArgumentException("Selecciona un año entre 2000 y el actual.");
        var inicio=LocalDate.of(anio,1,1).atStartOfDay(FinanzasService.LIMA).toOffsetDateTime();var fin=inicio.plusYears(1);
        var meses=jdbc.queryForList("""
            WITH meses AS (SELECT generate_series(1,12) AS mes), ingresos AS (
              SELECT EXTRACT(MONTH FROM p.pagado_en AT TIME ZONE 'America/Lima')::int AS mes,SUM(p.monto) AS importe
              FROM pagos p JOIN cuotas_pago q ON q.id=p.cuota_pago_id
              WHERE q.mes IS NOT NULL AND p.estado='APROBADO' AND p.pagado_en>=? AND p.pagado_en<? GROUP BY 1
            ), altas AS (
              SELECT EXTRACT(MONTH FROM fecha_matricula)::int AS mes,COUNT(DISTINCT estudiante_id) AS alumnos
              FROM matriculas WHERE fecha_matricula>=? AND fecha_matricula<? GROUP BY 1
            )
            SELECT m.mes,COALESCE(i.importe,0) AS ingresos,COALESCE(a.alumnos,0) AS matriculados
            FROM meses m LEFT JOIN ingresos i USING(mes) LEFT JOIN altas a USING(mes) ORDER BY m.mes
            """,inicio,fin,LocalDate.of(anio,1,1),LocalDate.of(anio+1,1,1));
        var medios=jdbc.queryForList("""
            SELECT p.metodo,SUM(p.monto) AS importe FROM pagos p JOIN cuotas_pago q ON q.id=p.cuota_pago_id
            WHERE q.mes IS NOT NULL AND p.estado='APROBADO' AND p.pagado_en>=? AND p.pagado_en<? GROUP BY p.metodo ORDER BY p.metodo
            """,inicio,fin);
        var actual=jdbc.queryForMap("""
            SELECT (SELECT COUNT(*) FROM estudiantes WHERE estado='ACTIVO') AS alumnos,
            (SELECT COUNT(DISTINCT estudiante_id) FROM matriculas WHERE estado='ACTIVA') AS matriculados,
            (SELECT COALESCE(SUM(monto),0) FROM cuotas_pago WHERE mes IS NOT NULL AND estado IN ('PENDIENTE','VENCIDO')) AS pendiente,
            (SELECT COALESCE(SUM(monto),0) FROM cuotas_pago WHERE mes IS NOT NULL AND estado IN ('PENDIENTE','VENCIDO') AND fecha_vencimiento+5 < (CURRENT_TIMESTAMP AT TIME ZONE 'America/Lima')::date) AS vencido
            """);
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(Map.of("anio",anio,"meses",meses,"medios",medios,"actual",actual));
    }
}
