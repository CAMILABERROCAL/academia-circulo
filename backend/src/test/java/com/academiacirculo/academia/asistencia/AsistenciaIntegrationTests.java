package com.academiacirculo.academia.asistencia;

import java.time.*;
import java.util.*;
import java.net.*;
import java.net.http.*;
import java.sql.Timestamp;
import java.util.concurrent.CompletableFuture;
import com.academiacirculo.academia.shared.exception.ConflictoDeDatosException;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(webEnvironment=SpringBootTest.WebEnvironment.RANDOM_PORT)
class AsistenciaIntegrationTests {
    @Autowired AsistenciaService service;
    @Autowired JdbcTemplate jdbc;
    @Autowired PasswordEncoder encoder;
    @LocalServerPort int port;
    UUID usuario, portero, estudiante, ciclo, turno, matricula;
    final String clave = UUID.randomUUID().toString();
    final ZoneId lima = ZoneId.of("America/Lima");

    @BeforeEach void preparar() {
        usuario=crearUsuario("ROLE_ESTUDIANTE"); portero=crearUsuario("ROLE_PORTERO");
        estudiante=UUID.randomUUID(); ciclo=UUID.randomUUID(); turno=UUID.randomUUID(); matricula=UUID.randomUUID();
        LocalDate hoy=LocalDate.now(lima);
        jdbc.update("INSERT INTO estudiantes(id,usuario_id,codigo_estudiante) VALUES (?,?,?)", estudiante,usuario,"TEST-"+usuario.toString().substring(0,8));
        jdbc.update("INSERT INTO ciclos(id,codigo,nombre,fecha_inicio,fecha_fin,duracion_meses,estado) VALUES (?,?,?, ?,?,1,'ACTIVO')", ciclo,ciclo.toString().substring(0,8),"Ciclo prueba",hoy.minusDays(1),hoy.plusDays(1));
        jdbc.update("INSERT INTO turnos_ciclo(id,ciclo_id,codigo,nombre) VALUES (?,?,'PRUEBA','Turno prueba')",turno,ciclo);
        jdbc.update("INSERT INTO horarios_turno(turno_id,dia_semana,hora_entrada,hora_salida) VALUES (?,?,'00:00','23:59:59')",turno,hoy.getDayOfWeek().getValue());
        jdbc.update("INSERT INTO matriculas(id,codigo,estudiante_id,ciclo_id,turno_id,estado) VALUES (?,?,?,?,?,'ACTIVA')",matricula,matricula.toString(),estudiante,ciclo,turno);
    }
    UUID crearUsuario(String rol) {
        UUID id=UUID.randomUUID();
        jdbc.update("INSERT INTO usuarios(id,nombre_usuario,password_hash,nombres,apellidos,debe_cambiar_password) VALUES (?,?,?,'Prueba','Automática',false)",id,id.toString(),encoder.encode(clave));
        jdbc.update("INSERT INTO usuario_roles(usuario_id,rol_id) SELECT ?,id FROM roles WHERE codigo=?",id,rol);
        return id;
    }
    @AfterEach void limpiar() {
        jdbc.update("DELETE FROM asistencias_acceso WHERE matricula_id=?",matricula);
        jdbc.update("DELETE FROM credenciales_qr_acceso WHERE estudiante_id=?",estudiante);
        jdbc.update("DELETE FROM matriculas WHERE id=?",matricula);
        jdbc.update("DELETE FROM horarios_turno WHERE turno_id=?",turno);
        jdbc.update("DELETE FROM turnos_ciclo WHERE id=?",turno);
        jdbc.update("DELETE FROM ciclos WHERE id=?",ciclo);
        jdbc.update("DELETE FROM estudiantes WHERE id=?",estudiante);
        jdbc.update("DELETE FROM usuarios WHERE id IN (?,?)",usuario,portero);
    }
    @Test void entradaSalidaYDuplicados() {
        var qr=service.generar(usuario);
        var primera=service.marcar(qr.contenido(),"ENTRADA",portero);
        var duplicada=service.marcar(qr.contenido(),"ENTRADA",portero);
        assertEquals(primera.registro().id(),duplicada.registro().id());
        assertNull(duplicada.registro().salidaEn());
        var salida=service.marcar(qr.contenido(),"SALIDA",portero);
        assertNotNull(salida.registro().salidaEn());
        assertEquals(salida.registro().salidaEn(),service.marcar(qr.contenido(),"SALIDA",portero).registro().salidaEn());
        assertEquals(1, service.propias(usuario).size());
    }
    @Test void dosCamarasNoDuplicanEntrada() {
        var qr=service.generar(usuario);
        var uno=CompletableFuture.supplyAsync(()->service.marcar(qr.contenido(),"ENTRADA",portero));
        var dos=CompletableFuture.supplyAsync(()->service.marcar(qr.contenido(),"ENTRADA",portero));
        assertEquals(uno.join().registro().id(),dos.join().registro().id());
        assertEquals(1,service.propias(usuario).size());
    }
    @Test void rechazaSalidaSinEntrada() {
        assertThrows(ConflictoDeDatosException.class,()->service.marcar(service.generar(usuario).contenido(),"SALIDA",portero));
        assertTrue(service.propias(usuario).isEmpty());
    }
    @Test void rechazaQrInvalido() { assertThrows(IllegalArgumentException.class,()->service.marcar("1234","ENTRADA",portero)); }
    @Test void rechazaQrVencido() {
        var qr=service.generar(usuario);
        jdbc.update("UPDATE credenciales_qr_acceso SET expira_en=? WHERE estudiante_id=?",Timestamp.from(Instant.now().minusSeconds(1)),estudiante);
        assertThrows(ConflictoDeDatosException.class,()->service.marcar(qr.contenido(),"ENTRADA",portero));
    }
    @Test void renovarInvalidaAnteriorYNoGuardaTokenEnClaro() {
        var anterior=service.generar(usuario); var nuevo=service.generar(usuario);
        assertNotEquals(anterior.contenido(),nuevo.contenido());
        String almacenado=jdbc.queryForObject("SELECT token_hash FROM credenciales_qr_acceso WHERE estudiante_id=?",String.class,estudiante);
        assertEquals(64,almacenado.length()); assertNotEquals(nuevo.contenido(),almacenado);
        assertThrows(ConflictoDeDatosException.class,()->service.marcar(anterior.contenido(),"ENTRADA",portero));
        assertNotNull(service.marcar(nuevo.contenido(),"ENTRADA",portero).registro());
    }
    @Test void rechazaMatriculaInactiva() {
        var qr=service.generar(usuario);
        jdbc.update("UPDATE matriculas SET estado='CANCELADA' WHERE id=?",matricula);
        assertThrows(ConflictoDeDatosException.class,()->service.marcar(qr.contenido(),"ENTRADA",portero));
        assertThrows(ConflictoDeDatosException.class,()->service.generar(usuario));
    }
    @Test void rechazaDiaSinHorario() {
        var qr=service.generar(usuario); jdbc.update("DELETE FROM horarios_turno WHERE turno_id=?",turno);
        assertThrows(ConflictoDeDatosException.class,()->service.marcar(qr.contenido(),"ENTRADA",portero));
    }
    @Test void rechazaCicloFueraDeFecha() {
        var qr=service.generar(usuario);
        jdbc.update("UPDATE ciclos SET fecha_inicio=?,fecha_fin=? WHERE id=?",LocalDate.now(lima).plusDays(1),LocalDate.now(lima).plusDays(2),ciclo);
        assertThrows(ConflictoDeDatosException.class,()->service.marcar(qr.contenido(),"ENTRADA",portero));
    }
    @Test void alumnosNoPuedenMarcarYPorteroNoPuedeGenerarQr() throws Exception {
        var anonimo=HttpClient.newHttpClient();
        assertEquals(401,anonimo.send(HttpRequest.newBuilder(URI.create(base()+"/api/portero/asistencias")).GET().build(),HttpResponse.BodyHandlers.ofString()).statusCode());
        var alumno=login(usuario);
        assertEquals(403,alumno.send(HttpRequest.newBuilder(URI.create(base()+"/api/portero/asistencias")).GET().build(),HttpResponse.BodyHandlers.ofString()).statusCode());
        var guardia=login(portero);
        assertEquals(200,guardia.send(HttpRequest.newBuilder(URI.create(base()+"/api/portero/asistencias")).GET().build(),HttpResponse.BodyHandlers.ofString()).statusCode());
        assertEquals(403,post(guardia,"/api/estudiante/mi-qr","{}").statusCode());
        assertEquals(200,post(alumno,"/api/estudiante/mi-qr","{}").statusCode());
        assertEquals(403,post(alumno,"/api/portero/marcaciones","{\"token\":\""+service.generar(usuario).contenido()+"\",\"tipo\":\"ENTRADA\"}").statusCode());
    }
    HttpClient cliente() {
        return HttpClient.newBuilder().cookieHandler(new CookieManager(null,CookiePolicy.ACCEPT_ALL)).build();
    }
    @Test void alumnoIngresaSoloConCelularSinCodigo() throws Exception {
        jdbc.update("UPDATE usuarios SET telefono='987654321' WHERE id=?", usuario);
        var respuesta=post(cliente(),"/api/auth/login-celular",
                "{\"tipoAcceso\":\"ALUMNO\",\"celular\":\"+51987654321\",\"password\":\""+clave+"\"}");
        assertEquals(200,respuesta.statusCode(),respuesta.body());
    }
    @Test void alumnoNoIngresaPorCorreoNiUsuario() throws Exception {
        jdbc.update("UPDATE usuarios SET correo=? WHERE id=?",usuario+"@example.test",usuario);
        for (String identificador : List.of(usuario.toString(),usuario+"@example.test")) {
            assertEquals(401,post(cliente(),"/api/auth/login","{\"identificador\":\""+identificador+"\",\"password\":\""+clave+"\"}").statusCode());
        }
    }
    @Test void personalYApoderadoIngresanPorCorreoNoPorCelular() throws Exception {
        jdbc.update("UPDATE usuarios SET correo=?,telefono='987654322' WHERE id=?",portero+"@example.test",portero);
        for (String rol : List.of("ROLE_ADMIN","ROLE_SECRETARIA","ROLE_PORTERO","ROLE_APODERADO")) {
            jdbc.update("DELETE FROM usuario_roles WHERE usuario_id=?",portero);
            jdbc.update("INSERT INTO usuario_roles(usuario_id,rol_id) SELECT ?,id FROM roles WHERE codigo=?",portero,rol);
            assertEquals(200,post(cliente(),"/api/auth/login","{\"identificador\":\""+portero+"@EXAMPLE.TEST\",\"password\":\""+clave+"\"}").statusCode());
            for (String tipo : List.of("PERSONAL","APODERADO","ALUMNO")) {
                assertEquals(401,post(cliente(),"/api/auth/login-celular","{\"tipoAcceso\":\""+tipo+"\",\"celular\":\"987654322\",\"password\":\""+clave+"\"}").statusCode());
            }
        }
    }
    @Test void credencialesIncorrectasNoCreanSesion() throws Exception {
        jdbc.update("UPDATE usuarios SET telefono='987654321' WHERE id=?",usuario);
        var client=cliente();
        assertEquals(401,post(client,"/api/auth/login-celular","{\"tipoAcceso\":\"ALUMNO\",\"celular\":\"987654321\",\"password\":\"incorrecta\"}").statusCode());
        assertEquals(401,client.send(HttpRequest.newBuilder(URI.create(base()+"/api/auth/me")).GET().build(),HttpResponse.BodyHandlers.ofString()).statusCode());
    }
    @Test void duplicadosAntiguosDeCelularSeRechazan() throws Exception {
        jdbc.update("UPDATE usuarios SET telefono='987654321' WHERE id IN (?,?)",usuario,portero);
        jdbc.update("INSERT INTO usuario_roles(usuario_id,rol_id) SELECT ?,id FROM roles WHERE codigo='ROLE_ESTUDIANTE'",portero);
        assertEquals(401,post(cliente(),"/api/auth/login-celular","{\"tipoAcceso\":\"ALUMNO\",\"celular\":\"987654321\",\"password\":\""+clave+"\"}").statusCode());
    }
    String base(){return "http://127.0.0.1:"+port;}
    HttpClient login(UUID id) throws Exception {
        var client=HttpClient.newBuilder().cookieHandler(new CookieManager(null,CookiePolicy.ACCEPT_ALL)).build();
        String path, body;
        if (id.equals(usuario)) {
            jdbc.update("UPDATE usuarios SET telefono='987654321' WHERE id=?", id);
            path="/api/auth/login-celular";
            body="{\"tipoAcceso\":\"ALUMNO\",\"celular\":\"987654321\",\"password\":\""+clave+"\"}";
        } else {
            jdbc.update("UPDATE usuarios SET correo=? WHERE id=?", id+"@example.test", id);
            path="/api/auth/login";
            body="{\"identificador\":\""+id+"@example.test\",\"password\":\""+clave+"\"}";
        }
        var res=post(client,path,body);
        assertEquals(200,res.statusCode(),res.body()); return client;
    }
    HttpResponse<String> post(HttpClient client,String path,String json) throws Exception {
        client.send(HttpRequest.newBuilder(URI.create(base()+"/api/auth/csrf")).GET().build(),HttpResponse.BodyHandlers.ofString());
        String csrf=((CookieManager)client.cookieHandler().orElseThrow()).getCookieStore().getCookies().stream().filter(c->c.getName().equals("XSRF-TOKEN")).findFirst().orElseThrow().getValue();
        return client.send(HttpRequest.newBuilder(URI.create(base()+path)).header("Content-Type","application/json").header("X-XSRF-TOKEN",csrf).POST(HttpRequest.BodyPublishers.ofString(json)).build(),HttpResponse.BodyHandlers.ofString());
    }
}
