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
            String metodoEntrada, String metodoSalida, boolean justificada, String motivoRevision) {}
    public record CambioHistorial(UUID id, String accion, String estadoAnterior, String estadoNuevo,
            String motivo, String responsable, Instant creadoEn) {}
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
    public Qr generarSecretaria(UUID estudiante) {
        var usuarios=jdbc.query("SELECT usuario_id FROM estudiantes WHERE id=?",(rs,n)->rs.getObject(1,UUID.class),estudiante);
        if(usuarios.isEmpty()) throw new IllegalArgumentException("Alumno no encontrado.");
        return generar(usuarios.getFirst());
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
        var existentes = jdbc.queryForList("SELECT id, salida_en, estado FROM asistencias_acceso WHERE estudiante_id=? AND fecha=?", a.estudiante(), fecha);
        UUID id;
        String mensaje;
        if ("ENTRADA".equals(tipo)) {
            control.validarEntrada(a.estudiante());
            if (!existentes.isEmpty()) {
                if ("FALTA".equals(existentes.getFirst().get("estado")))
                    throw new ConflictoDeDatosException("La fecha figura como falta. Secretaría debe revisar el registro antes de cualquier cambio.");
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
            if ("FALTA".equals(existentes.getFirst().get("estado")))
                throw new ConflictoDeDatosException("La fecha figura como falta. Secretaría debe revisar el registro antes de registrar una salida.");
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

    @Transactional
    public List<Registro> consultarSecretaria(String mes) {
        YearMonth periodo;
        try { periodo = YearMonth.parse(mes); }
        catch (RuntimeException ex) { throw new IllegalArgumentException("El mes debe tener el formato AAAA-MM."); }
        registrarFaltasCerradas(periodo);
        return consultar("a.fecha>=? AND a.fecha<?", periodo.atDay(1), periodo.plusMonths(1).atDay(1));
    }

    @Transactional(readOnly=true)
    public List<CambioHistorial> consultarHistorial(UUID asistenciaId) {
        return jdbc.query("""
            SELECT h.id, h.accion, h.estado_anterior, h.estado_nuevo, h.motivo,
                   COALESCE(u.nombres || ' ' || u.apellidos, u.nombre_usuario) responsable,
                   h.creado_en
            FROM asistencia_historial_cambios h
            JOIN usuarios u ON u.id=h.responsable_id
            WHERE h.asistencia_id=?
            ORDER BY h.creado_en DESC, h.id DESC
            """, (rs,n) -> new CambioHistorial(
                rs.getObject("id", UUID.class), rs.getString("accion"),
                rs.getString("estado_anterior"), rs.getString("estado_nuevo"),
                rs.getString("motivo"), rs.getString("responsable"),
                rs.getTimestamp("creado_en").toInstant()), asistenciaId);
    }

    private void registrarFaltasCerradas(YearMonth periodo) {
        LocalDate hoy = LocalDate.now(LIMA);
        LocalDate inicio = periodo.atDay(1);
        LocalDate fin = periodo.atEndOfMonth().isAfter(hoy) ? hoy : periodo.atEndOfMonth();
        if (fin.isBefore(inicio)) return;
        jdbc.update("""
            INSERT INTO asistencias_acceso(matricula_id, fecha, entrada_en, entrada_por, hora_programada,
                estado, metodo_entrada)
            SELECT m.id, calendario.dia::date, NULL, NULL, h.hora_entrada, 'FALTA', NULL
            FROM matriculas m
            JOIN ciclos c ON c.id=m.ciclo_id
            JOIN horarios_turno h ON h.turno_id=m.turno_id
            CROSS JOIN LATERAL generate_series(
                GREATEST(c.fecha_inicio, ?::date)::timestamp,
                LEAST(c.fecha_fin, ?::date)::timestamp,
                INTERVAL '1 day'
            ) AS calendario(dia)
            WHERE m.estado IN ('ACTIVA','FINALIZADA','RETIRADA')
              AND m.fecha_matricula <= calendario.dia::date
              AND (m.cerrada_en IS NULL OR calendario.dia::date <= m.cerrada_en::date)
              AND h.dia_semana BETWEEN 1 AND 5
              AND EXTRACT(ISODOW FROM calendario.dia)=h.dia_semana
              AND (
                calendario.dia::date < ?::date
                OR (calendario.dia::date = ?::date
                    AND timezone('America/Lima', CURRENT_TIMESTAMP)::time >= h.hora_salida)
              )
              AND NOT EXISTS (
                SELECT 1 FROM asistencias_acceso aa
                WHERE aa.estudiante_id=m.estudiante_id AND aa.fecha=calendario.dia::date
              )
            ON CONFLICT DO NOTHING
            """, inicio, fin, hoy, hoy);
    }

    @Transactional
    public Registro justificar(UUID asistenciaId, String motivo, UUID responsable) {
        String razon = validarMotivo(motivo);
        var filas = jdbc.query("""
            SELECT estado, justificada FROM asistencias_acceso WHERE id=? FOR UPDATE
            """, (rs,n) -> new Object[]{rs.getString("estado"), rs.getBoolean("justificada")}, asistenciaId);
        if (filas.isEmpty()) throw new ConflictoDeDatosException("No se encontró el registro de asistencia.");
        String estado = (String) filas.getFirst()[0];
        boolean yaJustificada = (Boolean) filas.getFirst()[1];
        if (yaJustificada) throw new ConflictoDeDatosException("Esta asistencia ya tiene una justificación registrada.");
        if (!Set.of("TARDANZA", "FALTA").contains(estado))
            throw new ConflictoDeDatosException("Solo se puede justificar una tardanza o falta registrada.");
        jdbc.update("""
            INSERT INTO asistencia_historial_cambios(asistencia_id, accion, estado_anterior, estado_nuevo, motivo, responsable_id)
            VALUES (?, 'JUSTIFICACION', ?, ?, ?, ?)
            """, asistenciaId, estado, estado, razon, responsable);
        jdbc.update("""
            UPDATE asistencias_acceso SET justificada=true, motivo_revision=?, revision_por=?, revision_en=CURRENT_TIMESTAMP
            WHERE id=?
            """, razon, responsable, asistenciaId);
        return consultar("a.id=?", asistenciaId).getFirst();
    }

    @Transactional
    public Registro corregir(UUID asistenciaId, String nuevoEstado, String motivo, UUID responsable) {
        String razon = validarMotivo(motivo);
        if (!Set.of("PUNTUAL", "TARDANZA").contains(nuevoEstado))
            throw new IllegalArgumentException("El estado corregido debe ser PUNTUAL o TARDANZA.");
        var filas = jdbc.query("""
            SELECT estado FROM asistencias_acceso WHERE id=? AND entrada_en IS NOT NULL FOR UPDATE
            """, (rs,n) -> rs.getString("estado"), asistenciaId);
        if (filas.isEmpty()) throw new ConflictoDeDatosException("No se encontró una marcación de entrada para corregir.");
        String anterior = filas.getFirst();
        if (anterior.equals(nuevoEstado))
            throw new ConflictoDeDatosException("El registro ya tiene ese estado. No se realizó ningún cambio.");
        jdbc.update("""
            INSERT INTO asistencia_historial_cambios(asistencia_id, accion, estado_anterior, estado_nuevo, motivo, responsable_id)
            VALUES (?, 'CORRECCION', ?, ?, ?, ?)
            """, asistenciaId, anterior, nuevoEstado, razon, responsable);
        jdbc.update("""
            UPDATE asistencias_acceso SET estado=?, justificada=false, motivo_revision=?, revision_por=?, revision_en=CURRENT_TIMESTAMP
            WHERE id=?
            """, nuevoEstado, razon, responsable, asistenciaId);
        return consultar("a.id=?", asistenciaId).getFirst();
    }

    private String validarMotivo(String motivo) {
        String razon = motivo == null ? "" : motivo.trim();
        if (razon.length() < 5 || razon.length() > 500)
            throw new IllegalArgumentException("El motivo debe tener entre 5 y 500 caracteres.");
        return razon;
    }

    @Transactional(readOnly=true)
    public List<Registro> hoy() {
        return consultar("a.fecha=?", LocalDate.now(LIMA));
    }
    @Transactional
    public List<Registro> consultarApoderado(UUID estudianteId) {
        LocalDate inicioMes = LocalDate.now(LIMA).withDayOfMonth(1);
        registrarFaltasCerradas(YearMonth.from(inicioMes));
        return consultar("e.id=? AND a.fecha>=? AND a.fecha<?",
            estudianteId, inicioMes, inicioMes.plusMonths(1));
    }

    @Transactional
    public List<Registro> propias(UUID usuario) {
        LocalDate inicioMes = LocalDate.now(LIMA).withDayOfMonth(1);
        registrarFaltasCerradas(YearMonth.from(inicioMes));
        return consultar("u.id=? AND a.fecha>=? AND a.fecha<?",
            usuario, inicioMes, inicioMes.plusMonths(1));
    }

    private List<Registro> consultar(String condicion, Object... valores) {
        return jdbc.query("""
            SELECT a.id, e.codigo_estudiante, u.nombres || ' ' || u.apellidos alumno,
                c.nombre ciclo, t.nombre turno, a.fecha, a.entrada_en, a.salida_en, a.estado,
                a.metodo_entrada, a.metodo_salida, a.justificada, a.motivo_revision
            FROM asistencias_acceso a JOIN matriculas m ON m.id=a.matricula_id
            JOIN estudiantes e ON e.id=m.estudiante_id JOIN usuarios u ON u.id=e.usuario_id
            JOIN ciclos c ON c.id=m.ciclo_id JOIN turnos_ciclo t ON t.id=m.turno_id
            WHERE """ + " " + condicion + " ORDER BY a.fecha DESC, a.entrada_en DESC NULLS LAST", (rs,n) -> new Registro(
                rs.getObject("id", UUID.class), rs.getString("codigo_estudiante"), rs.getString("alumno"),
                rs.getString("ciclo"), rs.getString("turno"), rs.getObject("fecha", LocalDate.class),
                rs.getTimestamp("entrada_en") == null ? null : rs.getTimestamp("entrada_en").toInstant(),
                rs.getTimestamp("salida_en") == null ? null : rs.getTimestamp("salida_en").toInstant(), rs.getString("estado"),
                rs.getString("metodo_entrada"), rs.getString("metodo_salida"),
                rs.getBoolean("justificada"), rs.getString("motivo_revision")), valores);
    }
    static String hash(String token) {
        try { return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(token.getBytes(StandardCharsets.UTF_8))); }
        catch (java.security.NoSuchAlgorithmException ex) { throw new IllegalStateException("SHA-256 no disponible", ex); }
    }
}
