package com.academiacirculo.academia.usuarios.service;

import java.util.*;
import java.security.SecureRandom;
import org.springframework.stereotype.Service;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import com.academiacirculo.academia.security.service.UsuarioPrincipal;
import com.academiacirculo.academia.shared.exception.RecursoNoEncontradoException;
import com.academiacirculo.academia.shared.exception.ConflictoDeDatosException;

@Service
public class GestionCuentaService {
    private final JdbcTemplate jdbc;
    private final PasswordEncoder encoder;
    private final SecureRandom random=new SecureRandom();
    public GestionCuentaService(JdbcTemplate jdbc,PasswordEncoder encoder) {this.jdbc=jdbc;this.encoder=encoder;}
    public record Cambio(String nombreUsuario,String passwordTemporal) {
        @Override public String toString(){ return "Cambio[datos protegidos]"; }
    }
    @Transactional(readOnly=true)
    @PreAuthorize("hasAuthority('ROLE_ADMIN')")
    public List<Map<String,Object>> personal(String busqueda) {
        return jdbc.queryForList("""
            SELECT u.id,u.nombres,u.apellidos,u.correo,u.estado,
                string_agg(r.codigo,', ' ORDER BY r.codigo) AS roles
            FROM usuarios u JOIN usuario_roles ur ON ur.usuario_id=u.id JOIN roles r ON r.id=ur.rol_id
            WHERE r.codigo IN ('ROLE_SECRETARIA','ROLE_PORTERO')
              AND (lower(u.nombres || ' ' || u.apellidos || ' ' || coalesce(u.correo,'')) LIKE ?)
              AND NOT EXISTS (SELECT 1 FROM usuario_roles x JOIN roles y ON y.id=x.rol_id
                  WHERE x.usuario_id=u.id AND y.codigo NOT IN ('ROLE_SECRETARIA','ROLE_PORTERO'))
            GROUP BY u.id ORDER BY u.apellidos,u.nombres,u.id LIMIT 100
            """, "%"+busqueda.strip().toLowerCase(Locale.ROOT)+"%");
    }
    @Transactional
    @PreAuthorize("hasAuthority('ROLE_ADMIN')")
    public Cambio estado(UUID id,boolean activo) {
        var cuenta=bloquear(id,Set.of("ROLE_SECRETARIA","ROLE_PORTERO"));
        jdbc.update("UPDATE usuarios SET estado=?,actualizado_en=CURRENT_TIMESTAMP,version=version+1 WHERE id=?",activo?"ACTIVO":"INACTIVO",id);
        auditar(id,activo?"ACTIVAR_CUENTA":"DESACTIVAR_CUENTA");
        return new Cambio(cuenta,null);
    }
    @Transactional
    @PreAuthorize("hasAuthority('ROLE_SECRETARIA')")
    public Cambio restablecer(UUID perfilId,boolean alumno) {
        var ids=jdbc.query(alumno ? "SELECT usuario_id FROM estudiantes WHERE id=?" : "SELECT usuario_id FROM apoderados WHERE id=?",
            (rs,n)->rs.getObject(1,UUID.class),perfilId);
        if(ids.isEmpty()) throw new RecursoNoEncontradoException("Perfil no encontrado.");
        UUID id=ids.getFirst();
        String cuenta=bloquear(id,Set.of(alumno?"ROLE_ESTUDIANTE":"ROLE_APODERADO"));
        byte[] bytes=new byte[18];random.nextBytes(bytes);
        String clave=Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        jdbc.update("""
            UPDATE usuarios SET password_hash=?,debe_cambiar_password=true,intentos_fallidos=0,
            bloqueado_hasta=NULL,password_cambiado_en=CURRENT_TIMESTAMP,actualizado_en=CURRENT_TIMESTAMP,version=version+1 WHERE id=?
            """,encoder.encode(clave),id);
        auditar(id,"RESTABLECER_PASSWORD");
        return new Cambio(cuenta,clave);
    }
    private String bloquear(UUID id,Set<String> permitidos) {
        var cuentas=jdbc.query("SELECT nombre_usuario FROM usuarios WHERE id=? FOR UPDATE",(rs,n)->rs.getString(1),id);
        if(cuentas.isEmpty()) throw new RecursoNoEncontradoException("Cuenta no encontrada.");
        var roles=jdbc.queryForList("SELECT r.codigo FROM usuario_roles ur JOIN roles r ON r.id=ur.rol_id WHERE ur.usuario_id=?",String.class,id);
        if(roles.isEmpty() || !permitidos.containsAll(roles)) throw new ConflictoDeDatosException("No puedes gestionar este tipo de cuenta desde esta opción.");
        return cuentas.getFirst();
    }
    private void auditar(UUID id,String accion) {
        var responsable=(UsuarioPrincipal)SecurityContextHolder.getContext().getAuthentication().getPrincipal();
        jdbc.update("""
            INSERT INTO auditoria_eventos(usuario_id,modulo,accion,entidad_tipo,entidad_id,resultado,descripcion)
            VALUES (?,'USUARIOS',?,'USUARIO',?,'EXITOSO','Gestión de cuenta autorizada.')
            """,responsable.getUsuarioId(),accion,id.toString());
    }
}
