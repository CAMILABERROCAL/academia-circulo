package com.academiacirculo.academia.asistencia;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.sql.Timestamp;
import java.time.*;
import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import com.academiacirculo.academia.shared.exception.ConflictoDeDatosException;

@Service
public class AsistenciaService {
    private static final ZoneId LIMA = ZoneId.of("America/Lima");
    private final JdbcTemplate jdbc;
    private final com.academiacirculo.academia.pagos.ControlAccesoAlumno control;
    public AsistenciaService(JdbcTemplate jdbc,com.academiacirculo.academia.pagos.ControlAccesoAlumno control) { this.jdbc = jdbc;this.control=control; }

    public record Qr(String contenido, Instant expiraEn) {}
    public record Registro(UUID id, String codigo, String alumno, String ciclo, String turno,
            LocalDate fecha, Instant entradaEn, Instant salidaEn, String estado,
            String metodoEntrada, String metodoSalida) {}
    public record AlumnoPortero(UUID estudianteId, String codigo, String alumno, String ciclo, String turno) {}
    public record Marcacion(String mensaje, Registro registro) {}
    private record Acceso(UUID estudiante, UUID matricula, UUID turno, Instant expira,
            boolean habilitado, LocalDate inicio, LocalDate fin) {}

    @Transactional
    public Qr generar(UUID usuario) {
        var estudiantes = jdbc.query("""
            SELECT e.id FROM estudiantes e JOIN usuarios u ON u.id = e.usuario_id
            WHERE e.usuario_id = ? AND e.estado = 'ACTIVO' AND u.estado = 'ACTIVO'
            AND EXISTS (SELECT 1 FROM matriculas m WHERE m.estudiante_id=e.id AND m.estado='ACTIVA')
            """, (rs, n) -> rs.getObject("id", UUID.class), usuario);
        if (estudiantes.isEmpty()) throw new ConflictoDeDatosException("Necesitas una matrícula activa para generar tu QR.");
        // El UUID interno del estudiante actúa como identificador opaco y estable.
        // Solo se almacena su hash; el QR no contiene datos personales.
        String token = "AC2:" + estudiantes.getFirst();
        jdbc.update("""
            INSERT INTO credenciales_qr_acceso(estudiante_id, token_hash, expira_en) VALUES (?, ?, NULL)
            ON CONFLICT (estudiante_id) DO UPDATE SET token_hash=EXCLUDED.token_hash, expira_en=NULL
            """, estudiantes.getFirst(), hash(token));
        return new Qr(token, null);
    }

    @Transactional
    public Marcacion marcar(String token, String tipo, UUID responsable) {
        return marcarInterno(token, tipo, responsable, "QR");
    }

    @Transactional
    public AlumnoPortero buscarPorCelular(String celular) {
        String numero = celular == null ? "" : celular.replaceAll("\\D", "");
        if (numero.startsWith("51") && numero.length() == 11) numero = numero.substring(2);
        if (!numero.matches("9[0-9]{8}"))
            throw new IllegalArgumentException("Ingresa un celular peruano válido de 9 dígitos.");
        var alumnos = jdbc.query("""
            SELECT e.id estudiante_id, e.codigo_estudiante, u.nombres || ' ' || u.apellidos alumno,
                   c.nombre ciclo, t.nombre turno
            FROM estudiantes e
            JOIN usuarios u ON u.id=e.usuario_id
            JOIN matriculas m ON m.estudiante_id=e.id AND m.estado='ACTIVA'
            JOIN ciclos c ON c.id=m.ciclo_id
            JOIN turnos_ciclo t ON t.id=m.turno_id
            WHERE e.estado='ACTIVO' AND u.estado='ACTIVO'
              AND RIGHT(regexp_replace(COALESCE(u.telefono, ''), '[^0-9]', '', 'g'), 9)=?
            ORDER BY m.creado_en DESC
            LIMIT 1
            """, (rs,n) -> new AlumnoPortero(rs.getObject("estudiante_id", UUID.class),
                rs.getString("codigo_estudiante"), rs.getString("alumno"),
                rs.getString("ciclo"), rs.getString("turno")), numero);
        if (alumnos.isEmpty())
            throw new ConflictoDeDatosException("No se encontró un alumno habilitado con matrícula activa para ese celular.");
        return alumnos.getFirst();
    }

    @Transactional
    public Marcacion marcarManual(UUID estudianteId, String tipo, UUID responsable) {
        var habilitados = jdbc.query("""
            SELECT e.id FROM estudiantes e JOIN usuarios u ON u.id=e.usuario_id
            WHERE e.id=? AND e.estado='ACTIVO' AND u.estado='ACTIVO'
              AND EXISTS (SELECT 1 FROM matriculas m WHERE m.estudiante_id=e.id AND m.estado='ACTIVA')
            """, (rs,n) -> rs.getObject("id", UUID.class), estudianteId);
        if (habilitados.isEmpty())
            throw new ConflictoDeDatosException("No se encontró un alumno habilitado con matrícula activa.");
        String token = "AC2:" + estudianteId;
        jdbc.update("""
            INSERT INTO credenciales_qr_acceso(estudiante_id, token_hash, expira_en) VALUES (?, ?, NULL)
            ON CONFLICT (estudiante_id) DO UPDATE SET token_hash=EXCLUDED.token_hash, expira_en=NULL
            """, estudianteId, hash(token));
        return marcarInterno(token, tipo, responsable, "MANUAL");
    }

    private Marcacion marcarInterno(String token, String tipo, UUID responsable, String metodo) {
        boolean temporal = token != null && token.matches("AC1:[A-Za-z0-9_-]{43}");
        boolean fijo = token != null && token.matches("AC2:[0-9a-fA-F-]{36}");
        if (!temporal && !fijo)
            throw new IllegalArgumentException("Este QR no pertenece a Academia Círculo.");
        if (!Set.of("ENTRADA", "SALIDA").contains(tipo)) throw new IllegalArgumentException("Selecciona entrada o salida.");
        // Lock the credential and enrollment: two cameras cannot create duplicate attendance.
        var accesos = jdbc.query("""
            SELECT e.id estudiante, m.id matricula, m.turno_id, q.expira_en,
              (e.estado='ACTIVO' AND u.estado='ACTIVO' AND t.estado='ACTIVO'
               AND c.estado IN ('PLANIFICADO','ACTIVO')) habilitado, c.fecha_inicio, c.fecha_fin
            FROM credenciales_qr_acceso q
            JOIN estudiantes e ON e.id=q.estudiante_id
            JOIN usuarios u ON u.id=e.usuario_id
            JOIN matriculas m ON m.estudiante_id=e.id AND m.estado='ACTIVA'
            JOIN turnos_ciclo t ON t.id=m.turno_id
            JOIN ciclos c ON c.id=m.ciclo_id
            WHERE q.token_hash=? FOR UPDATE OF q, m, e, u, t, c
            """, (rs, n) -> {
                Timestamp vencimiento = rs.getTimestamp("expira_en");
                return new Acceso(rs.getObject("estudiante", UUID.class),
                    rs.getObject("matricula", UUID.class), rs.getObject("turno_id", UUID.class),
                    vencimiento == null ? null : vencimiento.toInstant(), rs.getBoolean("habilitado"),
                    rs.getObject("fecha_inicio", LocalDate.class), rs.getObject("fecha_fin", LocalDate.class));
            }, hash(token));
        Instant ahora = Instant.now(); // after waiting for the lock
        if (accesos.isEmpty()) throw new ConflictoDeDatosException("QR no registrado o alumno sin matrícula activa. Acude a secretaría.");
        Acceso a = accesos.getFirst();
        // Los QR AC1 ya emitidos conservan su vencimiento durante la transición.
        // Los QR AC2 son fijos y no caducan.
        if (temporal && a.expira() != null && !ahora.isBefore(a.expira()))
            throw new ConflictoDeDatosException("El QR temporal venció. Solicita el QR personal actualizado.");
        if (!a.habilitado()) throw new ConflictoDeDatosException("El alumno, su cuenta, ciclo y turno deben estar habilitados.");
        LocalDate fecha = ahora.atZone(LIMA).toLocalDate();
        if (fecha.isBefore(a.inicio()) || fecha.isAfter(a.fin())) throw new ConflictoDeDatosException("La fecha está fuera del periodo del ciclo.");
        var existentes = jdbc.queryForList("SELECT id, salida_en FROM asistencias_acceso WHERE matricula_id=? AND fecha=?", a.matricula(), fecha);
        UUID id;
        String mensaje;
        if ("ENTRADA".equals(tipo)) {
            control.validarEntrada(a.estudiante());
            if (!existentes.isEmpty()) {
                id = (UUID) existentes.getFirst().get("id");
                mensaje = "La entrada ya estaba registrada. No se duplicó.";
            } else {
                var horarios = jdbc.query("SELECT hora_entrada, hora_salida FROM horarios_turno WHERE turno_id=? AND dia_semana=?",
                    (rs,n) -> new LocalTime[]{rs.getObject(1, LocalTime.class), rs.getObject(2, LocalTime.class)}, a.turno(), fecha.getDayOfWeek().getValue());
                if (horarios.isEmpty()) throw new ConflictoDeDatosException("El alumno no tiene horario para hoy.");
                LocalTime[] horario = horarios.getFirst();
                Instant inicio = fecha.atTime(horario[0]).atZone(LIMA).toInstant();
                Instant fin = fecha.atTime(horario[1]).atZone(LIMA).toInstant();
                if (ahora.isBefore(inicio.minusSeconds(3600)) || !ahora.isBefore(fin))
                    throw new ConflictoDeDatosException("Fuera de horario: entrada desde una hora antes del turno hasta su finalización.");
                String estado = ahora.isAfter(inicio.plusSeconds(900)) ? "TARDANZA" : "PUNTUAL";
                id = jdbc.queryForObject("""
                    INSERT INTO asistencias_acceso(matricula_id, fecha, entrada_en, entrada_por, hora_programada, estado, metodo_entrada)
                    VALUES (?, ?, ?, ?, ?, ?, ?) RETURNING id
                    """, UUID.class, a.matricula(), fecha, Timestamp.from(ahora), responsable, horario[0], estado, metodo);
                mensaje = "Entrada registrada correctamente.";
            }
        } else {
            if (existentes.isEmpty()) throw new ConflictoDeDatosException("No hay una entrada registrada hoy. Registra primero la entrada.");
            id = (UUID) existentes.getFirst().get("id");
            if (existentes.getFirst().get("salida_en") != null) {
                mensaje = "La salida ya estaba registrada. No se duplicó.";
            } else {
                jdbc.update("UPDATE asistencias_acceso SET salida_en=?, salida_por=?, metodo_salida=? WHERE id=?", Timestamp.from(ahora), responsable, metodo, id);
                mensaje = "Salida registrada correctamente.";
            }
        }
        return new Marcacion(mensaje, consultar("a.id=?", id).getFirst());
    }

    @Transactional(readOnly=true)
    public List<Registro> hoy() {
        return consultar("a.fecha=?", LocalDate.now(LIMA));
    }
    @Transactional(readOnly=true)
    public List<Registro> propias(UUID usuario) {
        LocalDate inicioMes = LocalDate.now(LIMA).withDayOfMonth(1);
        return consultar("u.id=? AND a.fecha>=? AND a.fecha<?",
            usuario, inicioMes, inicioMes.plusMonths(1));
    }

    private List<Registro> consultar(String condicion, Object... valores) {
        return jdbc.query("""
            SELECT a.id, e.codigo_estudiante, u.nombres || ' ' || u.apellidos alumno,
                c.nombre ciclo, t.nombre turno, a.fecha, a.entrada_en, a.salida_en, a.estado,
                a.metodo_entrada, a.metodo_salida
            FROM asistencias_acceso a JOIN matriculas m ON m.id=a.matricula_id
            JOIN estudiantes e ON e.id=m.estudiante_id JOIN usuarios u ON u.id=e.usuario_id
            JOIN ciclos c ON c.id=m.ciclo_id JOIN turnos_ciclo t ON t.id=m.turno_id
            WHERE """ + " " + condicion + " ORDER BY a.entrada_en DESC LIMIT 500", (rs,n) -> new Registro(
                rs.getObject("id", UUID.class), rs.getString("codigo_estudiante"), rs.getString("alumno"),
                rs.getString("ciclo"), rs.getString("turno"), rs.getObject("fecha", LocalDate.class),
                rs.getTimestamp("entrada_en").toInstant(),
                rs.getTimestamp("salida_en") == null ? null : rs.getTimestamp("salida_en").toInstant(), rs.getString("estado"),
                rs.getString("metodo_entrada"), rs.getString("metodo_salida")), valores);
    }
    static String hash(String token) {
        try { return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(token.getBytes(StandardCharsets.UTF_8))); }
        catch (java.security.NoSuchAlgorithmException ex) { throw new IllegalStateException("SHA-256 no disponible", ex); }
    }
}
