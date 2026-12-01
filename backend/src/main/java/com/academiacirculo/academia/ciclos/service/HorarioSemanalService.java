package com.academiacirculo.academia.ciclos.service;
import java.util.*;
import java.time.LocalTime;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import com.academiacirculo.academia.shared.exception.ConflictoDeDatosException;
@Service
public class HorarioSemanalService {
 private final JdbcTemplate jdbc;
 public HorarioSemanalService(JdbcTemplate jdbc){this.jdbc=jdbc;}
 public record Bloque(UUID id,int dia,LocalTime inicio,LocalTime fin,String actividad){}
 public record Horario(String tipo,List<Bloque> bloques){}
 public Horario consultar(UUID ciclo){
  var tipos=jdbc.query("SELECT tipo_ciclo FROM ciclos WHERE id=?",(rs,n)->Optional.ofNullable(rs.getString(1)),ciclo);
  if(tipos.isEmpty()) throw new IllegalArgumentException("Ciclo no encontrado.");
  return new Horario(tipos.getFirst().orElse(null),bloques(ciclo));
 }
 public List<Bloque> bloques(UUID ciclo){return jdbc.query("SELECT * FROM bloques_horario WHERE ciclo_id=? ORDER BY inicio,dia",(r,n)->new Bloque(r.getObject("id",UUID.class),r.getInt("dia"),r.getObject("inicio",LocalTime.class),r.getObject("fin",LocalTime.class),r.getString("actividad")),ciclo);}
 @Transactional public void clasificar(UUID ciclo,String tipo){
  if(tipo==null || !Set.of("ANUAL","SEMESTRAL","ESCOLAR").contains(tipo)) throw new IllegalArgumentException("Selecciona el tipo de ciclo.");
  if(jdbc.update("UPDATE ciclos SET tipo_ciclo=? WHERE id=? AND tipo_ciclo IS NULL",tipo,ciclo)!=1) throw new ConflictoDeDatosException("El ciclo ya está clasificado o no existe.");
 }
 @Transactional public void corregir(UUID ciclo,Bloque b,String motivo,UUID responsable){
  if(b==null || b.id()==null || b.dia()<1 || b.dia()>5 || b.inicio()==null || b.fin()==null || !b.fin().isAfter(b.inicio()) || b.actividad()==null || b.actividad().isBlank() || b.actividad().length()>120 || motivo==null || motivo.trim().length()<5 || motivo.length()>500) throw new IllegalArgumentException("Revisa las horas, actividad y motivo (5–500 caracteres).");
  jdbc.queryForList("SELECT id FROM ciclos WHERE id=? FOR UPDATE",ciclo);
  if(jdbc.queryForObject("SELECT COUNT(*) FROM bloques_horario WHERE ciclo_id=? AND id<>? AND dia=? AND inicio<? AND fin>?",Integer.class,ciclo,b.id(),b.dia(),b.fin(),b.inicio())>0)throw new ConflictoDeDatosException("El bloque se cruza con otro horario.");
  int audit=jdbc.update("INSERT INTO cambios_horario(ciclo_id,responsable_id,motivo,anterior,nuevo) SELECT ciclo_id,?,?,to_jsonb(b),jsonb_build_object('dia',?::int,'inicio',?::text,'fin',?::text,'actividad',?::text) FROM bloques_horario b WHERE id=? AND ciclo_id=?",responsable,motivo.trim(),b.dia(),b.inicio().toString(),b.fin().toString(),b.actividad().trim(),b.id(),ciclo);
  if(audit!=1)throw new IllegalArgumentException("Bloque no encontrado.");
  jdbc.update("UPDATE bloques_horario SET dia=?,inicio=?,fin=?,actividad=? WHERE id=?",b.dia(),b.inicio(),b.fin(),b.actividad().trim(),b.id());
 }
}
