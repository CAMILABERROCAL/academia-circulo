package com.academiacirculo.academia.reportes;
import java.util.*;
import java.time.*;
import java.io.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.apache.poi.ss.usermodel.*;
import com.academiacirculo.academia.asistencia.AsistenciaService;
@Service
public class ReportesAcademicos {
 private final JdbcTemplate jdbc; private final AsistenciaService asistencia;
 public ReportesAcademicos(JdbcTemplate jdbc,AsistenciaService asistencia){this.jdbc=jdbc;this.asistencia=asistencia;}
 private YearMonth mes(String valor){try{return YearMonth.parse(valor);}catch(Exception e){throw new IllegalArgumentException("Selecciona un mes válido.");}}
 @Transactional public Map<String,Object> resumen(String valor){
  var p=mes(valor);var registros=asistencia.consultarSecretaria(valor);
  Map<String,Long> conteos=new LinkedHashMap<>();for(String estado:List.of("PUNTUAL","TARDANZA","FALTA"))conteos.put(estado,registros.stream().filter(a->a.estado().equals(estado)).count());
  var publicaciones=jdbc.queryForList("SELECT c.nombre AS ciclo,p.semana,p.publicado_en AS fecha,COUNT(n.id) AS alumnos,ROUND(AVG(n.nota),1) AS promedio FROM publicaciones_notas p JOIN ciclos c ON c.id=p.ciclo_id JOIN notas_semanales n ON n.publicacion_id=p.id WHERE p.estado='PUBLICADA' AND p.publicado_en>=? AND p.publicado_en<? GROUP BY p.id,c.nombre ORDER BY p.publicado_en DESC",p.atDay(1).atStartOfDay(ZoneId.of("America/Lima")).toOffsetDateTime(),p.plusMonths(1).atDay(1).atStartOfDay(ZoneId.of("America/Lima")).toOffsetDateTime());
  return Map.of("mes",valor,"asistencia",conteos,"justificadas",registros.stream().filter(a->a.justificada()).count(),"publicaciones",publicaciones);
 }
 @Transactional public byte[] excel(String tipo,String valor) throws IOException {
  var p=mes(valor);List<Object[]> filas=new ArrayList<>();String[] titulos;
  if("asistencia".equals(tipo)){
   titulos=new String[]{"Fecha","Código","Alumno","Ciclo","Turno","Entrada Lima","Salida Lima","Estado","Justificada","Motivo","Método entrada","Método salida"};
   for(var a:asistencia.consultarSecretaria(valor))filas.add(new Object[]{a.fecha(),a.codigo(),a.alumno(),a.ciclo(),a.turno(),local(a.entradaEn()),local(a.salidaEn()),a.estado(),a.justificada()?"Sí":"No",a.motivoRevision(),a.metodoEntrada(),a.metodoSalida()});
  }else if("matriculas".equals(tipo)){
   titulos=new String[]{"Fecha matrícula","Código alumno","Alumno","Ciclo","Turno","Estado actual","Cierre Lima"};
   filas=jdbc.query("SELECT m.fecha_matricula,e.codigo_estudiante,u.nombres||' '||u.apellidos alumno,c.nombre ciclo,t.nombre turno,m.estado,m.cerrada_en FROM matriculas m JOIN estudiantes e ON e.id=m.estudiante_id JOIN usuarios u ON u.id=e.usuario_id JOIN ciclos c ON c.id=m.ciclo_id JOIN turnos_ciclo t ON t.id=m.turno_id WHERE m.fecha_matricula>=? AND m.fecha_matricula<? ORDER BY m.fecha_matricula,m.id",(rs,n)->new Object[]{rs.getObject(1),rs.getString(2),rs.getString(3),rs.getString(4),rs.getString(5),rs.getString(6),rs.getTimestamp(7)==null?"":local(rs.getTimestamp(7).toInstant())},p.atDay(1),p.plusMonths(1).atDay(1));
  }else throw new IllegalArgumentException("Reporte no disponible.");
  try(var wb=new XSSFWorkbook();var out=new ByteArrayOutputStream()){
   var sh=wb.createSheet(tipo);var estilo=wb.createCellStyle();var fuente=wb.createFont();fuente.setBold(true);estilo.setFont(fuente);
   var h=sh.createRow(0);for(int i=0;i<titulos.length;i++){h.createCell(i).setCellValue(titulos[i]);h.getCell(i).setCellStyle(estilo);sh.setColumnWidth(i,28*256);}
   int n=1;for(var valores:filas){var row=sh.createRow(n++);for(int i=0;i<valores.length;i++)row.createCell(i).setCellValue(valores[i]==null?"":valores[i].toString());}
   sh.createFreezePane(0,1);sh.setAutoFilter(new org.apache.poi.ss.util.CellRangeAddress(0,Math.max(0,n-1),0,titulos.length-1));wb.write(out);return out.toByteArray();
  }
 }
 private String local(Instant i){return i==null?"":i.atZone(ZoneId.of("America/Lima")).toLocalDateTime().toString();}
}
