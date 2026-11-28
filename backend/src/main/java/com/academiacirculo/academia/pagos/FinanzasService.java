package com.academiacirculo.academia.pagos;

import java.math.*;
import java.time.*;
import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import com.academiacirculo.academia.shared.exception.*;
import jakarta.validation.constraints.*;

@Service
public class FinanzasService {
    public static final ZoneId LIMA=ZoneId.of("America/Lima");
    public enum BecaTipo { NINGUNA, ECONOMICA, RENDIMIENTO }
    public enum Metodo { EFECTIVO, TRANSFERENCIA, YAPE, PLIN }
    public record Beca(@NotNull BecaTipo tipo, @NotNull Integer porcentaje) {}
    public record Cobro(@NotNull Metodo metodo,@NotNull @Positive BigDecimal montoConfirmado,@NotNull @PositiveOrZero Long version) {}
    public record Ajuste(@NotNull BecaTipo tipo,@NotNull Integer porcentaje, BigDecimal montoManual,
                         @NotBlank @Size(min=3,max=500) String motivo,@NotNull @PositiveOrZero Long version) {}
    public record Motivo(@NotBlank @Size(min=3,max=500) String motivo) {}
    public record Tarifa(@NotNull LocalDate desde,@NotNull @DecimalMin("0.01") @DecimalMax("9999999") BigDecimal monto,
                         @NotBlank @Size(min=3,max=500) String motivo) {}
    private final JdbcTemplate jdbc;
    public FinanzasService(JdbcTemplate jdbc) { this.jdbc=jdbc; }
    public static void validarBeca(BecaTipo tipo,int porcentaje) {
        if(tipo==null || (tipo==BecaTipo.NINGUNA ? porcentaje!=0 : porcentaje!=25 && porcentaje!=50))
            throw new IllegalArgumentException("Selecciona sin beca, cuarto de beca (25 %) o media beca (50 %).");
    }
    public static BigDecimal calcular(BigDecimal base,int porcentaje) {
        return base.multiply(BigDecimal.valueOf(100-porcentaje)).divide(BigDecimal.valueOf(100),2,RoundingMode.HALF_UP);
    }
    public static boolean vencida(LocalDate vencimiento,LocalDate hoy) { return hoy.isAfter(vencimiento.plusDays(5)); }
    private void bloquearAlumno(UUID alumno) {
        if(jdbc.query("SELECT id FROM estudiantes WHERE id=? FOR UPDATE",(r,n)->r.getObject(1),alumno).isEmpty())
            throw new RecursoNoEncontradoException("Alumno no encontrado.");
    }
    // Todos los flujos usan el orden alumno -> cuota para serializar emisión, ajuste y cobro.
    @Transactional
    public int generar(LocalDate mes,UUID actor) {
        if(mes.getDayOfMonth()!=1 || mes.isAfter(LocalDate.now(LIMA).withDayOfMonth(1)))
            throw new IllegalArgumentException("Selecciona un mes actual o anterior.");
        LocalDate inicio=jdbc.queryForObject("SELECT mes FROM inicio_finanzas",LocalDate.class);
        if(mes.isBefore(inicio)) throw new IllegalArgumentException("La emisión comienza en "+inicio+". Los meses anteriores requieren conciliación.");
        var alumnos=jdbc.query("""
            SELECT DISTINCT m.estudiante_id FROM matriculas m JOIN ciclos c ON c.id=m.ciclo_id
            WHERE m.fecha_matricula<=? AND c.fecha_inicio<=? AND c.fecha_fin>=?
            AND (m.estado='ACTIVA' OR (m.cerrada_en IS NOT NULL AND (m.cerrada_en AT TIME ZONE 'America/Lima')::date>=?))
            ORDER BY m.estudiante_id
            """,(r,n)->r.getObject(1,UUID.class),mes.withDayOfMonth(mes.lengthOfMonth()),mes.withDayOfMonth(mes.lengthOfMonth()),mes,mes);
        int creadas=0;
        for(UUID alumno:alumnos) creadas+=generarAlumno(alumno,mes,actor);
        return creadas;
    }
    @Transactional
    public int generarAlumno(UUID alumno,LocalDate mes,UUID actor) {
        bloquearAlumno(alumno);
        if(Boolean.TRUE.equals(jdbc.queryForObject("SELECT EXISTS(SELECT 1 FROM cuotas_pago WHERE estudiante_id=? AND mes=?)",Boolean.class,alumno,mes))) return 0;
        var filas=jdbc.queryForList("""
            SELECT m.* FROM matriculas m JOIN ciclos c ON c.id=m.ciclo_id
            WHERE m.estudiante_id=? AND m.fecha_matricula<=? AND c.fecha_inicio<=? AND c.fecha_fin>=?
            AND (m.estado='ACTIVA' OR (m.cerrada_en IS NOT NULL AND (m.cerrada_en AT TIME ZONE 'America/Lima')::date>=?))
            ORDER BY m.fecha_matricula,m.creado_en,m.id LIMIT 1
            """,alumno,mes.withDayOfMonth(mes.lengthOfMonth()),mes.withDayOfMonth(mes.lengthOfMonth()),mes,mes);
        if(filas.isEmpty())return 0;
        var m=filas.getFirst(); UUID matricula=(UUID)m.get("id");
        BigDecimal base=jdbc.queryForObject("SELECT monto FROM tarifas_mensuales WHERE desde<=? ORDER BY desde DESC LIMIT 1",BigDecimal.class,mes);
        String tipo=(String)m.get("beca_tipo");int porcentaje=((Number)m.get("beca_porcentaje")).intValue();
        if(tipo.equals("RENDIMIENTO") && (m.get("beca_mes")==null || !mes.equals(((java.sql.Date)m.get("beca_mes")).toLocalDate()))) {tipo="NINGUNA";porcentaje=0;}
        BigDecimal monto=calcular(base,porcentaje);
        var planes=jdbc.query("SELECT id FROM planes_pago WHERE matricula_id=? AND estado IN ('ACTIVO','BORRADOR')",(r,n)->r.getObject(1,UUID.class),matricula);
        UUID plan;
        if(planes.isEmpty()) {
            plan=UUID.randomUUID();
            jdbc.update("INSERT INTO planes_pago(id,codigo,matricula_id,monto_total,cantidad_cuotas,estado,creado_por_usuario_id) VALUES (?,?,?,?,1,'ACTIVO',?)",plan,"MP-"+plan,matricula,monto,actor);
        } else plan=planes.getFirst();
        int numero=jdbc.queryForObject("SELECT COALESCE(MAX(numero_cuota),0)+1 FROM cuotas_pago WHERE plan_pago_id=?",Integer.class,plan);
        UUID cuota=UUID.randomUUID();
        jdbc.update("""
            INSERT INTO cuotas_pago(id,plan_pago_id,concepto_pago_id,numero_cuota,descripcion,periodo_inicio,periodo_fin,fecha_vencimiento,monto,estudiante_id,mes,tarifa_base,beca_tipo,beca_porcentaje)
            VALUES (?,?,(SELECT id FROM conceptos_pago WHERE codigo='PENSION_MENSUAL'),?,?,?,?,?,?,?,?,?,?,?)
            """,cuota,plan,numero,"Mensualidad "+YearMonth.from(mes),mes,mes.withDayOfMonth(mes.lengthOfMonth()),mes.withDayOfMonth(mes.lengthOfMonth()),monto,alumno,mes,base,tipo,porcentaje);
        actualizarPlan(plan);
        historial(cuota,actor,"EMISION","Emisión de mensualidad",null,monto);
        return 1;
    }
    private void actualizarPlan(UUID plan) {
        jdbc.update("UPDATE planes_pago SET monto_total=(SELECT SUM(monto) FROM cuotas_pago WHERE plan_pago_id=?),cantidad_cuotas=(SELECT COUNT(*) FROM cuotas_pago WHERE plan_pago_id=?),actualizado_en=CURRENT_TIMESTAMP WHERE id=?",plan,plan,plan);
    }
    private Map<String,Object> bloquearCuota(UUID cuota) {
        var alumnos=jdbc.query("SELECT estudiante_id FROM cuotas_pago WHERE id=? AND mes IS NOT NULL",(r,n)->r.getObject(1,UUID.class),cuota);
        if(alumnos.isEmpty())throw new RecursoNoEncontradoException("Mensualidad no encontrada.");
        bloquearAlumno(alumnos.getFirst());
        return jdbc.queryForMap("SELECT q.*,p.matricula_id FROM cuotas_pago q JOIN planes_pago p ON p.id=q.plan_pago_id WHERE q.id=? FOR UPDATE OF q",cuota);
    }
    private void comprobarPendiente(Map<String,Object> q,long version) {
        if(!Set.of("PENDIENTE","VENCIDO").contains(q.get("estado")) || ((Number)q.get("version")).longValue()!=version)
            throw new ConflictoDeDatosException("La mensualidad cambió o ya está pagada. Actualiza la tabla.");
    }
    @Transactional
    public Map<String,Object> cobrar(UUID cuota,Cobro s,UUID actor) {
        var q=bloquearCuota(cuota);comprobarPendiente(q,s.version());
        BigDecimal monto=(BigDecimal)q.get("monto");
        if(monto.compareTo(s.montoConfirmado())!=0)throw new ConflictoDeDatosException("El monto cambió. Revisa la mensualidad antes de cobrar.");
        UUID pago=UUID.randomUUID();String codigo="PAG-"+pago;
        jdbc.update("""
            INSERT INTO pagos(id,codigo,cuota_pago_id,monto,metodo,origen,estado,pagado_en,registrado_por_usuario_id,revisado_por_usuario_id,revisado_en)
            VALUES (?,?,?,?,?,'SECRETARIA','APROBADO',CURRENT_TIMESTAMP,?,?,CURRENT_TIMESTAMP)
            """,pago,codigo,cuota,monto,s.metodo().name(),actor,actor);
        jdbc.update("""
            UPDATE pagos SET datos_constancia=(SELECT jsonb_build_object(
                'alumno',u.nombres || ' ' || u.apellidos,'codigoAlumno',e.codigo_estudiante,
                'mes',q.mes,'responsable',(SELECT nombres || ' ' || apellidos FROM usuarios WHERE id=?))
                FROM cuotas_pago q JOIN estudiantes e ON e.id=q.estudiante_id JOIN usuarios u ON u.id=e.usuario_id WHERE q.id=?)
            WHERE id=?
            """,actor,cuota,pago);
        jdbc.update("UPDATE cuotas_pago SET estado='PAGADO',version=version+1,actualizado_en=CURRENT_TIMESTAMP WHERE id=?",cuota);
        jdbc.update("INSERT INTO pago_historial_estados(pago_id,estado_nuevo,cambiado_por_usuario_id,motivo) VALUES (?,'APROBADO',?,'Cobro completo registrado por secretaría')",pago,actor);
        historial(cuota,actor,"COBRO",s.metodo().name(),monto,monto);
        return Map.of("pagoId",pago,"codigo",codigo,"monto",monto);
    }
    @Transactional
    public void anular(UUID pago,String motivo,UUID actor) {
        var cuotas=jdbc.query("SELECT cuota_pago_id FROM pagos WHERE id=?",(r,n)->r.getObject(1,UUID.class),pago);
        if(cuotas.isEmpty())throw new RecursoNoEncontradoException("Pago no encontrado.");
        UUID cuota=cuotas.getFirst();var q=bloquearCuota(cuota);
        int n=jdbc.update("UPDATE pagos SET estado='ANULADO',motivo_revision=?,revisado_por_usuario_id=?,revisado_en=CURRENT_TIMESTAMP,actualizado_en=CURRENT_TIMESTAMP,version=version+1 WHERE id=? AND estado='APROBADO' AND origen='SECRETARIA'",motivo.strip(),actor,pago);
        if(n!=1)throw new ConflictoDeDatosException("El pago ya fue anulado o no pertenece a este módulo.");
        jdbc.update("UPDATE cuotas_pago SET estado='PENDIENTE',version=version+1,actualizado_en=CURRENT_TIMESTAMP WHERE id=?",cuota);
        jdbc.update("INSERT INTO pago_historial_estados(pago_id,estado_anterior,estado_nuevo,cambiado_por_usuario_id,motivo) VALUES (?,'APROBADO','ANULADO',?,?)",pago,actor,motivo.strip());
        historial(cuota,actor,"ANULACION",motivo.strip(),(BigDecimal)q.get("monto"),(BigDecimal)q.get("monto"));
    }
    @Transactional
    public void ajustar(UUID cuota,Ajuste s,UUID actor) {
        validarBeca(s.tipo(),s.porcentaje());
        var q=bloquearCuota(cuota);comprobarPendiente(q,s.version());
        BigDecimal nuevo=calcular((BigDecimal)q.get("tarifa_base"),s.porcentaje());
        if(s.montoManual()!=null) {
            LocalDate fecha=jdbc.queryForObject("SELECT fecha_matricula FROM matriculas WHERE id=?",LocalDate.class,q.get("matricula_id"));
            if(!fecha.withDayOfMonth(1).equals(((java.sql.Date)q.get("mes")).toLocalDate()))throw new IllegalArgumentException("El ajuste manual solo corresponde al primer mes de matrícula.");
            if(s.montoManual().signum()<=0 || s.montoManual().scale()>2 || s.montoManual().compareTo(nuevo)>0)throw new IllegalArgumentException("El monto proporcional debe ser mayor que cero y no superar la mensualidad con descuento.");
            nuevo=s.montoManual();
        }
        jdbc.update("UPDATE cuotas_pago SET monto=?,beca_tipo=?,beca_porcentaje=?,ajuste_motivo=?,version=version+1,actualizado_en=CURRENT_TIMESTAMP WHERE id=?",nuevo,s.tipo().name(),s.porcentaje(),s.motivo().strip(),cuota);
        // La beca económica se conserva en los meses siguientes del ciclo activo.
        if(s.tipo()==BecaTipo.ECONOMICA)jdbc.update("UPDATE matriculas SET beca_tipo='ECONOMICA',beca_porcentaje=?,beca_mes=NULL WHERE estudiante_id=? AND estado='ACTIVA'",s.porcentaje(),q.get("estudiante_id"));
        actualizarPlan((UUID)q.get("plan_pago_id"));historial(cuota,actor,"AJUSTE",s.motivo().strip(),(BigDecimal)q.get("monto"),nuevo);
    }
    @Transactional
    public void tarifa(Tarifa s,UUID actor) {
        if(s.desde().getDayOfMonth()!=1 || !s.desde().isAfter(LocalDate.now(LIMA).withDayOfMonth(1)) || s.monto().scale()>2)
            throw new IllegalArgumentException("La tarifa debe iniciar el primer día de un mes futuro y tener hasta dos decimales.");
        jdbc.update("INSERT INTO tarifas_mensuales(desde,monto,responsable_id,motivo) VALUES (?,?,?,?)",s.desde(),s.monto(),actor,s.motivo().strip());
    }
    public List<Map<String,Object>> tarifas() { return jdbc.queryForList("SELECT desde,monto,motivo FROM tarifas_mensuales ORDER BY desde DESC"); }
    public List<Map<String,Object>> listar(LocalDate mes) {
        return jdbc.queryForList("""
            SELECT q.id,q.estudiante_id AS "estudianteId",u.nombres || ' ' || u.apellidos AS alumno,u.telefono,
            c.nombre AS ciclo,q.mes,q.monto,q.tarifa_base AS "tarifaBase",q.beca_tipo AS "becaTipo",q.beca_porcentaje AS "becaPorcentaje",q.version,
            q.fecha_vencimiento AS vencimiento,
            CASE WHEN q.estado='PAGADO' THEN 'PAGADO' WHEN q.fecha_vencimiento+5 < (CURRENT_TIMESTAMP AT TIME ZONE 'America/Lima')::date THEN 'VENCIDO' ELSE q.estado END AS estado,
            p.id AS "pagoId",p.metodo,p.codigo AS "codigoPago",q.ajuste_motivo AS "ajusteMotivo"
            FROM cuotas_pago q JOIN estudiantes e ON e.id=q.estudiante_id JOIN usuarios u ON u.id=e.usuario_id
            JOIN planes_pago pl ON pl.id=q.plan_pago_id JOIN matriculas m ON m.id=pl.matricula_id JOIN ciclos c ON c.id=m.ciclo_id
            LEFT JOIN pagos p ON p.cuota_pago_id=q.id AND p.estado='APROBADO'
            WHERE q.mes=? ORDER BY u.apellidos,u.nombres,q.id
            """,mes);
    }
    public List<Map<String,Object>> historial(UUID cuota) {
        return jdbc.queryForList("""
            SELECT h.accion,h.motivo,h.monto_anterior AS "montoAnterior",h.monto_nuevo AS "montoNuevo",h.creado_en AS fecha,
            COALESCE(u.nombres || ' ' || u.apellidos,'Sistema') AS responsable
            FROM mensualidad_historial h LEFT JOIN usuarios u ON u.id=h.responsable_id WHERE h.cuota_id=? ORDER BY h.creado_en,h.id
            """,cuota);
    }
    public List<Map<String,Object>> pagosDeCuota(UUID cuota) {
        return jdbc.queryForList("""
            SELECT p.id,p.codigo,p.monto,p.metodo,p.estado,p.pagado_en AS fecha,p.motivo_revision AS motivo,
                   p.datos_constancia->>'responsable' AS responsable
            FROM pagos p JOIN cuotas_pago q ON q.id=p.cuota_pago_id
            WHERE q.id=? AND q.mes IS NOT NULL ORDER BY p.pagado_en,p.id
            """,cuota);
    }
    private void historial(UUID cuota,UUID actor,String accion,String motivo,BigDecimal antes,BigDecimal despues) {
        jdbc.update("INSERT INTO mensualidad_historial(cuota_id,responsable_id,accion,motivo,monto_anterior,monto_nuevo) VALUES (?,?,?,?,?,?)",cuota,actor,accion,motivo,antes,despues);
    }
}
