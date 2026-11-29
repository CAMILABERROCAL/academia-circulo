package com.academiacirculo.academia.asistencia;

import java.io.IOException;
import java.nio.file.*;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;
import com.academiacirculo.academia.shared.exception.ConflictoDeDatosException;
import com.academiacirculo.academia.shared.exception.RecursoNoEncontradoException;

@Service
public class ArchivoJustificacionService {
    private static final long MAX=5L*1024*1024;
    private final JdbcTemplate jdbc;
    private final Path raiz;
    public record Archivo(Resource recurso,String mime,String nombre) {}
    public ArchivoJustificacionService(JdbcTemplate jdbc,@Value("${app.archivos.justificaciones-dir:./private-uploads/justificaciones}") String directorio) {
        this.jdbc=jdbc; this.raiz=Path.of(directorio).toAbsolutePath().normalize();
    }
    @Transactional
    public void guardar(UUID asistenciaId,UUID usuario,MultipartFile archivo) throws IOException {
        if(archivo==null || archivo.isEmpty() || archivo.getSize()>MAX) throw new IllegalArgumentException("Adjunta un archivo de hasta 5 MB.");
        byte[] bytes=archivo.getBytes();
        String mime=detectar(bytes);
        if(mime==null) throw new IllegalArgumentException("Solo se permiten archivos PDF, JPG, PNG o WEBP válidos.");
        var solicitud=jdbc.query("""
            SELECT j.id,j.estado FROM justificaciones_asistencia j
            JOIN asistencias a ON a.id=j.asistencia_id JOIN matriculas m ON m.id=a.matricula_id
            JOIN estudiantes e ON e.id=m.estudiante_id
            WHERE j.asistencia_id=? AND e.usuario_id=?
            """,(r,n)->new String[]{r.getObject("id",UUID.class).toString(),r.getString("estado")},asistenciaId,usuario);
        if(solicitud.isEmpty()) throw new RecursoNoEncontradoException("No se encontró tu solicitud.");
        if(!"PENDIENTE".equals(solicitud.getFirst()[1])) throw new ConflictoDeDatosException("Solo puedes adjuntar archivos a solicitudes pendientes.");
        UUID id=UUID.fromString(solicitud.getFirst()[0]);
        String clave=UUID.randomUUID().toString();
        String hash=HexFormat.of().formatHex(sha256(bytes));
        Files.createDirectories(raiz);
        Path destino=raiz.resolve(clave).normalize();
        if(!destino.startsWith(raiz)) throw new IllegalArgumentException("Ruta de archivo inválida.");
        Files.write(destino,bytes,StandardOpenOption.CREATE_NEW,StandardOpenOption.WRITE);
        try {
            jdbc.update("""
                UPDATE justificaciones_asistencia SET archivo_clave=?,archivo_nombre_original=?,
                    archivo_mime=?,archivo_tamano_bytes=?,archivo_sha256=?,actualizado_en=CURRENT_TIMESTAMP,
                    version=version+1 WHERE id=? AND estado='PENDIENTE'
                """,clave,nombreSeguro(archivo.getOriginalFilename()),mime,(long)bytes.length,hash,id);
        } catch(RuntimeException ex) { Files.deleteIfExists(destino); throw ex; }
    }
    @Transactional(readOnly=true)
    public Archivo descargar(UUID id,boolean secretaria,UUID usuario) {
        var rows=secretaria?jdbc.query("""
            SELECT archivo_clave,archivo_mime,archivo_nombre_original FROM justificaciones_asistencia
            WHERE id=? AND archivo_clave IS NOT NULL
            """,(r,n)->new String[]{r.getString(1),r.getString(2),r.getString(3)},id)
            :jdbc.query("""
            SELECT j.archivo_clave,j.archivo_mime,j.archivo_nombre_original FROM justificaciones_asistencia j
            JOIN asistencias a ON a.id=j.asistencia_id JOIN matriculas m ON m.id=a.matricula_id
            JOIN estudiantes e ON e.id=m.estudiante_id
            WHERE j.id=? AND e.usuario_id=? AND j.archivo_clave IS NOT NULL
            """,(r,n)->new String[]{r.getString(1),r.getString(2),r.getString(3)},id,usuario);
        if(rows.isEmpty()) throw new RecursoNoEncontradoException("No se encontró el archivo solicitado.");
        Path file=raiz.resolve(rows.getFirst()[0]).normalize();
        if(!file.startsWith(raiz)||!Files.isRegularFile(file)) throw new RecursoNoEncontradoException("El archivo ya no está disponible.");
        return new Archivo(new FileSystemResource(file),rows.getFirst()[1],rows.getFirst()[2]);
    }
    private static String nombreSeguro(String n) { if(n==null||n.isBlank())return "documento"; String s=Path.of(n).getFileName().toString().replaceAll("[^A-Za-z0-9._-]","_");return s.length()>120?s.substring(0,120):s; }
    private static byte[] sha256(byte[] b) { try{return MessageDigest.getInstance("SHA-256").digest(b);}catch(Exception e){throw new IllegalStateException(e);} }
    private static String detectar(byte[] b) {
        if(b.length>=5&&b[0]=='%'&&b[1]=='P'&&b[2]=='D'&&b[3]=='F'&&b[4]=='-')return "application/pdf";
        if(b.length>=3&&(b[0]&255)==255&&(b[1]&255)==216&&(b[2]&255)==255)return "image/jpeg";
        if(b.length>=8&&(b[0]&255)==137&&b[1]==80&&b[2]==78&&b[3]==71&&b[4]==13&&b[5]==10&&b[6]==26&&b[7]==10)return "image/png";
        if(b.length>=12&&b[0]=='R'&&b[1]=='I'&&b[2]=='F'&&b[3]=='F'&&b[8]=='W'&&b[9]=='E'&&b[10]=='B'&&b[11]=='P')return "image/webp";
        return null;
    }
}
