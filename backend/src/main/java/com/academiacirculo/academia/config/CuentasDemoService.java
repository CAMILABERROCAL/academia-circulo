package com.academiacirculo.academia.config;

import java.net.URI;
import java.time.*;
import java.util.*;
import org.springframework.stereotype.Service;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import com.academiacirculo.academia.usuarios.service.UsuarioService;
import com.academiacirculo.academia.usuarios.dto.CrearUsuarioRequest;
import com.academiacirculo.academia.usuarios.model.CodigoRol;
import com.academiacirculo.academia.pagos.FinanzasService;

@Service
public class CuentasDemoService {
    private final JdbcTemplate jdbc;private final UsuarioService usuarios;private final FinanzasService finanzas;
    public CuentasDemoService(JdbcTemplate jdbc,UsuarioService usuarios,FinanzasService finanzas) {this.jdbc=jdbc;this.usuarios=usuarios;this.finanzas=finanzas;}
    public static void validarLocal(String url) {
        try {
            if(!url.startsWith("jdbc:postgresql://"))throw new IllegalArgumentException();
            String host=URI.create(url.substring(5)).getHost();
            if(!Set.of("localhost","127.0.0.1","[::1]","::1").contains(host))throw new IllegalArgumentException();
        } catch(Exception e) {throw new IllegalArgumentException("Las cuentas demo solo pueden crearse con PostgreSQL local (localhost o 127.0.0.1).");}
    }
    @Transactional
    public boolean crear(String url,String adminClave,String secretariaClave,String alumnoClave) {
        validarLocal(url);
        // Evita inicializadores concurrentes y no cambia claves de cuentas existentes.
        jdbc.execute("SELECT pg_advisory_xact_lock(73120261128)");
        int existentes=jdbc.queryForObject("SELECT count(*) FROM cuentas_demo_local",Integer.class);
        if(existentes==3)return false;
        if(existentes!=0)throw new IllegalStateException("La configuración demo está incompleta; requiere revisión sin sobrescribir usuarios.");
        for(String clave:List.of(adminClave,secretariaClave,alumnoClave)) {
            if(clave.length()<12 || clave.length()>64 || clave.getBytes(java.nio.charset.StandardCharsets.UTF_8).length>72)
                throw new IllegalArgumentException("Configura las tres contraseñas demo con 12 a 64 caracteres y máximo 72 bytes.");
        }
        UUID admin=cuenta("admin","admin.demo@example.test",null,"Administrador",CodigoRol.ROLE_ADMIN,adminClave);
        UUID secretaria=cuenta("secretaria","secretaria.demo@example.test",null,"Secretaría",CodigoRol.ROLE_SECRETARIA,secretariaClave);
        UUID alumno=cuenta("alumno","alumno.demo@example.test","900112233","Alumno",CodigoRol.ROLE_ESTUDIANTE,alumnoClave);
        UUID estudiante=UUID.randomUUID(),ciclo=UUID.randomUUID(),turno=UUID.randomUUID(),matricula=UUID.randomUUID();
        LocalDate hoy=LocalDate.now(FinanzasService.LIMA);
        jdbc.update("INSERT INTO estudiantes(id,usuario_id,codigo_estudiante) VALUES (?,?,'DEMO-LOCAL-001')",estudiante,alumno);
        jdbc.update("INSERT INTO ciclos(id,codigo,nombre,fecha_inicio,fecha_fin,duracion_meses,estado) VALUES (?,'DEMO-LOCAL','Ciclo de prueba local',?,?,3,'ACTIVO')",ciclo,hoy,hoy.plusMonths(3).minusDays(1));
        jdbc.update("INSERT INTO turnos_ciclo(id,ciclo_id,codigo,nombre) VALUES (?,?,'DEMO','Turno de prueba local')",turno,ciclo);
        for(int dia=1;dia<=5;dia++)jdbc.update("INSERT INTO horarios_turno(turno_id,dia_semana,hora_entrada,hora_salida) VALUES (?,?,'08:00','20:00')",turno,dia);
        jdbc.update("INSERT INTO matriculas(id,codigo,estudiante_id,ciclo_id,turno_id,fecha_matricula,estado) VALUES (?,?,?,?,?,?,'ACTIVA')",matricula,"DM-"+UUID.randomUUID(),estudiante,ciclo,turno,hoy);
        finanzas.generarAlumno(estudiante,hoy.withDayOfMonth(1),secretaria);
        jdbc.update("""
            INSERT INTO auditoria_eventos(usuario_id,modulo,accion,entidad_tipo,entidad_id,resultado,descripcion)
            VALUES (?,'SEGURIDAD','CREAR_DEMO_LOCAL','USUARIO',?,'EXITOSO','Creación explícita de tres cuentas y matrícula de prueba local; cambio de contraseña obligatorio.')
            """,admin,admin.toString());
        return true;
    }
    private UUID cuenta(String clave,String correo,String celular,String nombre,CodigoRol rol,String password) {
        var u=usuarios.crear(new CrearUsuarioRequest("demo.local."+clave,correo,password,nombre,"Prueba",null,null,celular,rol));
        jdbc.update("INSERT INTO cuentas_demo_local(clave,usuario_id) VALUES (?,?)",clave,u.id());
        return u.id();
    }
}
