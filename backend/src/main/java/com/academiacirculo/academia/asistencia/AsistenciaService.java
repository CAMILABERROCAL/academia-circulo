package com.academiacirculo.academia.asistencia;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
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
    private final byte[] qrSecret;
    public AsistenciaService(JdbcTemplate jdbc,com.academiacirculo.academia.pagos.ControlAccesoAlumno control,
            @org.springframework.beans.factory.annotation.Value("${app.qr.secret}") String qrSecret) {
        this.jdbc = jdbc; this.control=control;
        if (qrSecret == null || qrSecret.getBytes(StandardCharsets.UTF_8).length < 32)
            throw new IllegalStateException("QR_SECRET debe contener al menos 32 bytes.");
        this.qrSecret = qrSecret.getBytes(StandardCharsets.UTF_8);
    }

    public record Qr(String contenido, Instant expiraEn) {}
    public record Registro(UUID id, String codigo, String alumno, String ciclo, String turno,
            LocalDate fecha, Instant entradaEn, Instant salidaEn, String estado) {}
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
        UUID estudiante = estudiantes.getFirst();
        String token = tokenPermanente(estudiante);
        jdbc.update("""
            INSERT INTO credenciales_qr_acceso(estudiante_id, token_hash, expira_en) VALUES (?, ?, NULL)
            ON CONFLICT (estudiante_id) DO UPDATE SET token_hash=EXCLUDED.token_hash, expira_en=NULL
            """, estudiante, hash(token));
        return new Qr(token, null);
    }

    @Transactional
    public Marcacion marcarPorCelular(String celular, String tipo, UUID responsable) {
        if (celular == null) throw new IllegalArgumentException("Ingresa el celular del alumno.");
        String normalizado = celular.replaceAll("[\\s-]", "").replaceFirst("^\\+51", "");
        if (!normalizado.matches("9[0-9]{8}")) throw new IllegalArgumentException("Ingresa un celular peruano válido de 9 dígitos.");
        var alumnos = jdbc.query("""
            SELECT e.id FROM estudiantes e JOIN usuarios u ON u.id=e.usuario_id
            JOIN matriculas m ON m.estudiante_id=e.id AND m.estado='ACTIVA'
            WHERE e.estado='ACTIVO' AND u.estado='ACTIVO'
              AND regexp_replace(regexp_replace(btrim(u.telefono), '^\\+51', ''), '[\\s-]', '', 'g')=?
            ORDER BY m.fecha_matricula DESC NULLS LAST LIMIT 2
            """, (rs,n) -> rs.getObject("id", UUID.class), normalizado);
        if (alumnos.isEmpty()) throw new ConflictoDeDatosException("No se encontró un alumno activo con ese celular y matrícula vigente.");
        if (alumnos.size() > 1) throw new ConflictoDeDatosException("El celular coincide con más de un alumno. Solicita apoyo de secretaría.");
        String token = tokenPermanente(alumnos.getFirst());
        jdbc.update("""
            INSERT INTO credenciales_qr_acceso(estudiante_id, token_hash, expira_en) VALUES (?, ?, NULL)
            ON CONFLICT (estudiante_id) DO UPDATE SET token_hash=EXCLUDED.token_hash, expira_en=NULL
            """, alumnos.getFirst(), hash(token));
        return marcar(token, tipo, responsable);
    }
    @Transactional
    public Marcacion marcar(String token, String tipo, UUID responsable) {
        if (token == null || !token.matches("AC1:[A-Za-z0-9_-]{43}"))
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
            """, (rs, n) -> new Acceso(rs.getObject("estudiante", UUID.class),
                rs.getObject("matricula", UUID.class), rs.getObject("turno_id", UUID.class),
                rs.getTimestamp("expira_en") == null ? null : rs.getTimestamp("expira_en").toInstant(), rs.getBoolean("habilitado"),
                rs.getObject("fecha_inicio", LocalDate.class), rs.getObject("fecha_fin", LocalDate.class)), hash(token));
        Instant ahora = Instant.now(); // after waiting for the lock
        if (accesos.isEmpty()) throw new ConflictoDeDatosException("QR inválido o matrícula inactiva. Pide al alumno generar un nuevo QR.");
        Acceso a = accesos.getFirst();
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
                    INSERT INTO asistencias_acceso(matricula_id, fecha, entrada_en, entrada_por, hora_programada, estado)
                    VALUES (?, ?, ?, ?, ?, ?) RETURNING id
                    """, UUID.class, a.matricula(), fecha, Timestamp.from(ahora), responsable, horario[0], estado);
                mensaje = "Entrada registrada correctamente.";
            }
        } else {
            if (existentes.isEmpty()) throw new ConflictoDeDatosException("No hay una entrada registrada hoy. Registra primero la entrada.");
            id = (UUID) existentes.getFirst().get("id");
            if (existentes.getFirst().get("salida_en") != null) {
                mensaje = "La salida ya estaba registrada. No se duplicó.";
            } else {
                jdbc.update("UPDATE asistencias_acceso SET salida_en=?, salida_por=? WHERE id=?", Timestamp.from(ahora), responsable, id);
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
    public List<Registro> propias(UUID usuario) { return consultar("u.id=?", usuario); }

    private List<Registro> consultar(String condicion, Object valor) {
        return jdbc.query("""
            SELECT a.id, e.codigo_estudiante, u.nombres || ' ' || u.apellidos alumno,
                c.nombre ciclo, t.nombre turno, a.fecha, a.entrada_en, a.salida_en, a.estado
            FROM asistencias_acceso a JOIN matriculas m ON m.id=a.matricula_id
            JOIN estudiantes e ON e.id=m.estudiante_id JOIN usuarios u ON u.id=e.usuario_id
            JOIN ciclos c ON c.id=m.ciclo_id JOIN turnos_ciclo t ON t.id=m.turno_id
            WHERE """ + " " + condicion + " ORDER BY a.entrada_en DESC LIMIT 500", (rs,n) -> new Registro(
                rs.getObject("id", UUID.class), rs.getString("codigo_estudiante"), rs.getString("alumno"),
                rs.getString("ciclo"), rs.getString("turno"), rs.getObject("fecha", LocalDate.class),
                rs.getTimestamp("entrada_en").toInstant(),
                rs.getTimestamp("salida_en") == null ? null : rs.getTimestamp("salida_en").toInstant(), rs.getString("estado")), valor);
    }
    private String tokenPermanente(UUID estudiante) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(qrSecret, "HmacSHA256"));
            return "AC1:" + Base64.getUrlEncoder().withoutPadding()
                .encodeToString(mac.doFinal(estudiante.toString().getBytes(StandardCharsets.UTF_8)));
        } catch (java.security.GeneralSecurityException ex) {
            throw new IllegalStateException("No se pudo generar la credencial QR.", ex);
        }
    }
    static String hash(String token) {
        try { return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(token.getBytes(StandardCharsets.UTF_8))); }
        catch (java.security.NoSuchAlgorithmException ex) { throw new IllegalStateException("SHA-256 no disponible", ex); }
    }
}
