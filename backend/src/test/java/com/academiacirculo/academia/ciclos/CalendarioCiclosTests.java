package com.academiacirculo.academia.ciclos;

import java.time.LocalDate;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(properties="academia.finanzas.emision-automatica=false")
@Transactional
class CalendarioCiclosTests {
    @Autowired JdbcTemplate jdbc;
    void preparar(String fecha) { jdbc.execute("SELECT asegurar_ciclos_calendario(DATE '"+fecha+"')"); }
    @Test void generaPeriodosYHorariosSinDuplicarAlConsultar() {
        preparar("2040-07-15"); preparar("2040-07-15");
        assertEquals(15,jdbc.queryForObject("SELECT count(*) FROM ciclos WHERE automatico AND extract(year from fecha_inicio)=2040",Integer.class));
        assertEquals(15,jdbc.queryForObject("SELECT count(*) FROM ciclos WHERE automatico AND extract(year from fecha_inicio)=2041",Integer.class));
        assertEquals(3,jdbc.queryForObject("SELECT count(*) FROM ciclos WHERE automatico AND estado='ACTIVO'",Integer.class));
        assertEquals(5,jdbc.queryForObject("SELECT duracion_meses FROM ciclos WHERE codigo='AUTO-2040-SEM-2'",Integer.class));
        assertEquals(LocalDate.of(2040,11,30),jdbc.queryForObject("SELECT fecha_fin FROM ciclos WHERE codigo='AUTO-2040-SEM-2'",LocalDate.class));
        assertEquals(LocalDate.of(2040,2,29),jdbc.queryForObject("SELECT fecha_fin FROM ciclos WHERE codigo='AUTO-2040-ESC-02'",LocalDate.class));
        assertEquals(0,jdbc.queryForObject("""
            SELECT count(*) FROM ciclos c WHERE c.automatico AND extract(year from c.fecha_inicio)=2040
            AND ((SELECT count(*) FROM turnos_ciclo t WHERE t.ciclo_id=c.id)<>1
              OR (SELECT count(*) FROM bloques_horario b WHERE b.ciclo_id=c.id)<>CASE WHEN c.tipo_ciclo='ESCOLAR' THEN 10 ELSE 30 END
              OR (SELECT count(*) FROM horarios_turno h JOIN turnos_ciclo t ON t.id=h.turno_id WHERE t.ciclo_id=c.id)<>5)
            """,Integer.class));
        assertEquals(0,jdbc.queryForObject("""
            SELECT count(*) FROM horarios_turno h JOIN turnos_ciclo t ON t.id=h.turno_id JOIN ciclos c ON c.id=t.ciclo_id
            WHERE c.automatico AND (h.hora_salida<>TIME '20:00' OR h.hora_entrada<>
                CASE WHEN c.tipo_ciclo='ESCOLAR' THEN TIME '16:00' ELSE TIME '08:00' END)
            """,Integer.class));
    }
    @Test void cambioDeMesYAnioConservaIdentidadesYCiclosManuales() {
        UUID manual=UUID.randomUUID();
        jdbc.update("INSERT INTO ciclos(id,codigo,nombre,fecha_inicio,fecha_fin,duracion_meses,estado) VALUES (?,?,'Manual',DATE '2040-01-01',DATE '2040-12-31',12,'ACTIVO')",manual,manual.toString().substring(0,20));
        preparar("2040-11-30");
        UUID escolar=jdbc.queryForObject("SELECT id FROM ciclos WHERE codigo='AUTO-2040-ESC-12'",UUID.class);
        preparar("2040-12-01");
        assertEquals("FINALIZADO",jdbc.queryForObject("SELECT estado FROM ciclos WHERE codigo='AUTO-2040-SEM-2'",String.class));
        assertEquals("ACTIVO",jdbc.queryForObject("SELECT estado FROM ciclos WHERE id=?",String.class,escolar));
        preparar("2041-01-01");
        assertEquals(escolar,jdbc.queryForObject("SELECT id FROM ciclos WHERE codigo='AUTO-2040-ESC-12'",UUID.class));
        assertEquals("FINALIZADO",jdbc.queryForObject("SELECT estado FROM ciclos WHERE id=?",String.class,escolar));
        assertEquals("ACTIVO",jdbc.queryForObject("SELECT estado FROM ciclos WHERE id=?",String.class,manual));
        assertEquals(15,jdbc.queryForObject("SELECT count(*) FROM ciclos WHERE automatico AND extract(year from fecha_inicio)=2042",Integer.class));
    }
}
