package com.academiacirculo.academia.asistencia;
import java.util.*;
import java.time.*;
import java.io.IOException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;
import com.academiacirculo.academia.shared.exception.*;
@Service
public class SolicitudesAsistenciaService {
 private final JdbcTemplate jdbc;private final AsistenciaService asistencia;
 public SolicitudesAsistenciaService(JdbcTemplate jdbc,AsistenciaService asistencia){this.jdbc=jdbc;this.asistencia=asistencia;}
 public record Solicitud(UUID id,UUID asistenciaId,String alumno,LocalDate fecha,String motivo,String estado,String observacion,boolean tieneArchivo){}
 public record Archivo(byte[] contenido,String nombre,String mime){}
 @Transactional(readOnly=true) public List<Solicitud> listar(UUID usuario){
  String filtro=usuario==null?"TRUE":"j.solicitante_id=? AND a.fecha>=date_trunc('month',timezone('America/Lima',CURRENT_TIMESTAMP))::date";
  return jdbc.query("SELECT j.id,j.asistencia_id,j.motivo,j.estado,j.observacion,(j.archivo IS NOT NULL) tiene_archivo,a.fecha,u.nombres||' '||u.apellidos alumno FROM solicitudes_asistencia j JOIN asistencias_acceso a ON a.id=j.asistencia_id JOIN usuarios u ON u.id=j.solicitante_id WHERE "+filtro+" ORDER BY j.creado_en DESC LIMIT 500",(r,n)->new Solicitud(r.getObject("id",UUID.class),r.getObject("asistencia_id",UUID.class),r.getString("alumno"),r.getObject("fecha",LocalDate.class),r.getString("motivo"),r.getString("estado"),r.getString("observacion"),r.getBoolean("tiene_archivo")),usuario==null?new Object[]{}:new Object[]{usuario});
 }
 @Transactional public UUID solicitar(UUID id,String motivo,UUID usuario,MultipartFile file) throws IOException {
  if(motivo==null||motivo.trim().length()<5||motivo.length()>500)throw new IllegalArgumentException("El motivo debe tener de 5 a 500 caracteres.");
  var rows=jdbc.queryForList("SELECT a.id FROM asistencias_acceso a JOIN estudiantes e ON e.id=a.estudiante_id WHERE a.id=? AND e.usuario_id=? AND a.estado IN ('FALTA','TARDANZA') AND NOT a.justificada AND a.fecha>=date_trunc('month',timezone('America/Lima',CURRENT_TIMESTAMP))::date FOR UPDATE OF a",id,usuario);
  if(rows.isEmpty())throw new RecursoNoEncontradoException("La falta o tardanza no está disponible para tu cuenta.");
  if(jdbc.queryForObject("SELECT COUNT(*) FROM solicitudes_asistencia WHERE asistencia_id=?",Integer.class,id)>0)throw new ConflictoDeDatosException("Ya enviaste una solicitud para esta asistencia.");
  byte[] bytes=null;String mime=null,nombre=null;
  if(file!=null&&!file.isEmpty()){
   if(file.getSize()>5L*1024*1024)throw new IllegalArgumentException("El archivo no debe superar 5 MB.");
   bytes=file.getBytes();mime=detectar(bytes);
   if(mime==null)throw new IllegalArgumentException("Adjunta un PDF, JPG, PNG o WEBP válido.");
   nombre=Optional.ofNullable(file.getOriginalFilename()).orElse("documento").replaceAll("[^A-Za-z0-9._-]","_");
   if(nombre.isBlank())nombre="documento";nombre=nombre.substring(0,Math.min(nombre.length(),120));
  }
  return jdbc.queryForObject("INSERT INTO solicitudes_asistencia(asistencia_id,motivo,solicitante_id,archivo,archivo_nombre,archivo_mime) VALUES (?,?,?,?,?,?) RETURNING id",UUID.class,id,motivo.trim(),usuario,bytes,nombre,mime);
 }
 @Transactional public void revisar(UUID id,boolean aprobar,String observacion,UUID responsable){
  if(observacion==null||observacion.trim().length()<5||observacion.length()>500)throw new IllegalArgumentException("Indica el motivo de revisión (5–500 caracteres).");
  var rows=jdbc.queryForList("SELECT asistencia_id,estado FROM solicitudes_asistencia WHERE id=? FOR UPDATE",id);
  if(rows.isEmpty())throw new RecursoNoEncontradoException("Solicitud no encontrada.");
  if(!"PENDIENTE".equals(rows.getFirst().get("estado")))throw new ConflictoDeDatosException("La solicitud ya fue revisada.");
  UUID registro=(UUID)rows.getFirst().get("asistencia_id");
  if(aprobar)asistencia.justificar(registro,observacion.trim(),responsable);
  jdbc.update("UPDATE solicitudes_asistencia SET estado=?,observacion=?,revisor_id=?,revisado_en=CURRENT_TIMESTAMP WHERE id=?",aprobar?"APROBADA":"RECHAZADA",observacion.trim(),responsable,id);
 }
 @Transactional(readOnly=true) public Archivo descargar(UUID id,UUID usuario){
  String filtro=usuario==null?"":" AND solicitante_id=?";
  var rows=jdbc.query("SELECT archivo,archivo_nombre,archivo_mime FROM solicitudes_asistencia WHERE id=? AND archivo IS NOT NULL"+filtro,(r,n)->new Archivo(r.getBytes(1),r.getString(2),r.getString(3)),usuario==null?new Object[]{id}:new Object[]{id,usuario});
  if(rows.isEmpty())throw new RecursoNoEncontradoException("Archivo no encontrado.");return rows.getFirst();
 }
 static String detectar(byte[] b){
  if(b.length>=5&&b[0]=='%'&&b[1]=='P'&&b[2]=='D'&&b[3]=='F'&&b[4]=='-')return "application/pdf";
  if(b.length>=3&&(b[0]&255)==255&&(b[1]&255)==216&&(b[2]&255)==255)return "image/jpeg";
  if(b.length>=8&&(b[0]&255)==137&&b[1]==80&&b[2]==78&&b[3]==71&&b[4]==13&&b[5]==10&&b[6]==26&&b[7]==10)return "image/png";
  if(b.length>=12&&b[0]=='R'&&b[1]=='I'&&b[2]=='F'&&b[3]=='F'&&b[8]=='W'&&b[9]=='E'&&b[10]=='B'&&b[11]=='P')return "image/webp";
  return null;
 }
}
