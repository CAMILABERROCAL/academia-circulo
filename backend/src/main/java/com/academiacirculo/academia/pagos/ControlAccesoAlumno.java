package com.academiacirculo.academia.pagos;

import java.math.BigDecimal;
import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import com.academiacirculo.academia.shared.exception.*;

@Service
public class ControlAccesoAlumno {
    public record Estado(boolean habilitado,String motivo,boolean mostrarSaldo,BigDecimal pendiente,boolean deudaVencida) {}
    private final JdbcTemplate jdbc;
    public ControlAccesoAlumno(JdbcTemplate jdbc) {this.jdbc=jdbc;}
    @Transactional(readOnly=true)
    public Estado estado(UUID usuario) {
        var ids=jdbc.query("SELECT id FROM estudiantes WHERE usuario_id=?",(r,n)->r.getObject(1,UUID.class),usuario);
        if(ids.isEmpty())return new Estado(false,"Alumno no encontrado. Comunícate con secretaría.",false,null,false);
        UUID alumno=ids.getFirst();
        boolean activo=Boolean.TRUE.equals(jdbc.queryForObject("""
            SELECT EXISTS(SELECT 1 FROM matriculas m JOIN estudiantes e ON e.id=m.estudiante_id JOIN usuarios u ON u.id=e.usuario_id
            WHERE e.id=? AND e.estado='ACTIVO' AND u.estado='ACTIVO' AND m.estado='ACTIVA')
            """,Boolean.class,alumno));
        boolean tieneApoderado=Boolean.TRUE.equals(jdbc.queryForObject("SELECT EXISTS(SELECT 1 FROM estudiante_apoderados WHERE estudiante_id=?)",Boolean.class,alumno));
        boolean vencida=Boolean.TRUE.equals(jdbc.queryForObject("SELECT EXISTS(SELECT 1 FROM cuotas_pago WHERE estudiante_id=? AND estado IN ('PENDIENTE','VENCIDO') AND fecha_vencimiento+5 < (CURRENT_TIMESTAMP AT TIME ZONE 'America/Lima')::date)",Boolean.class,alumno));
        return new Estado(activo&&!vencida,!activo?"Alumno no encontrado o sin matrícula activa. Comunícate con secretaría.":vencida?"Tienes un pago fuera del plazo de tolerancia. Acércate a secretaría para regularizarlo.":"Acceso habilitado",!tieneApoderado,tieneApoderado?null:saldo(alumno),vencida);
    }
    private BigDecimal saldo(UUID alumno) {return jdbc.queryForObject("SELECT COALESCE(SUM(monto),0) FROM cuotas_pago WHERE estudiante_id=? AND estado IN ('PENDIENTE','VENCIDO')",BigDecimal.class,alumno);}
    @Transactional(readOnly=true)
    public BigDecimal saldoApoderado(UUID usuario,UUID alumno) {
        boolean vinculado=Boolean.TRUE.equals(jdbc.queryForObject("SELECT EXISTS(SELECT 1 FROM estudiante_apoderados ea JOIN apoderados a ON a.id=ea.apoderado_id WHERE a.usuario_id=? AND ea.estudiante_id=?)",Boolean.class,usuario,alumno));
        if(!vinculado)throw new RecursoNoEncontradoException("Alumno vinculado no encontrado.");
        return saldo(alumno);
    }
    public void validarEntrada(UUID alumno) {
        UUID usuario=jdbc.queryForObject("SELECT usuario_id FROM estudiantes WHERE id=?",UUID.class,alumno);
        var estado=estado(usuario);
        if(!estado.habilitado())throw new ConflictoDeDatosException(estado.motivo());
    }
}
