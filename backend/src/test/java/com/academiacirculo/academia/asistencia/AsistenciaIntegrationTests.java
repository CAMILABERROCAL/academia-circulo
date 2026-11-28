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
        jdbc.update("DELETE FROM movimientos_matricula WHERE estudiante_id=?",estudiante);
        jdbc.update("DELETE FROM matriculas WHERE estudiante_id=? AND id<>?",estudiante,matricula);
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
    HttpClient secretaria() throws Exception {
        jdbc.update("DELETE FROM usuario_roles WHERE usuario_id=?",portero);
        jdbc.update("INSERT INTO usuario_roles(usuario_id,rol_id) SELECT ?,id FROM roles WHERE codigo='ROLE_SECRETARIA'",portero);
        return login(portero);
    }
    String movimiento(String accion,UUID cicloNuevo,UUID turnoNuevo) {
        return "{\"matriculaAnteriorId\":\""+matricula+"\",\"accion\":\""+accion+"\",\"motivo\":\"Solicitud del alumno\",\"cicloId\":\""+cicloNuevo+"\",\"turnoId\":\""+turnoNuevo+"\"}";
    }
    String rutaMovimiento() { return "/api/secretaria/estudiantes/"+estudiante+"/movimientos-matricula"; }
    @Test void retiroConservaCuentaYPermiteNuevaMatriculaEnMismoCiclo() throws Exception {
        var client=secretaria();
        assertEquals(200,post(client,rutaMovimiento(),movimiento("RETIRO",ciclo,turno)).statusCode());
        assertEquals("RETIRADA",jdbc.queryForObject("SELECT estado FROM matriculas WHERE id=?",String.class,matricula));
        assertEquals("ACTIVO",jdbc.queryForObject("SELECT estado FROM usuarios WHERE id=?",String.class,usuario));
        assertEquals(409,post(client,rutaMovimiento(),movimiento("RETIRO",ciclo,turno)).statusCode());
        var respuesta=post(client,"/api/secretaria/matriculas","{\"estudianteId\":\""+estudiante+"\",\"cicloId\":\""+ciclo+"\",\"turnoId\":\""+turno+"\"}");
        assertEquals(201,respuesta.statusCode(),respuesta.body());
        assertEquals(2,jdbc.queryForObject("SELECT count(*) FROM matriculas WHERE estudiante_id=?",Integer.class,estudiante));
        assertEquals(1,jdbc.queryForObject("SELECT count(*) FROM movimientos_matricula WHERE estudiante_id=?",Integer.class,estudiante));
    }
    @Test void cambioYContinuidadConservanHistorial() throws Exception {
        UUID destino=UUID.randomUUID(), turnoDestino=UUID.randomUUID();
        LocalDate hoy=LocalDate.now(lima);
        jdbc.update("INSERT INTO ciclos(id,codigo,nombre,fecha_inicio,fecha_fin,duracion_meses,estado) VALUES (?,?,?, ?,?,1,'ACTIVO')",destino,destino.toString().substring(0,8),"Nuevo ciclo",hoy.minusDays(1),hoy.plusDays(30));
        jdbc.update("INSERT INTO turnos_ciclo(id,ciclo_id,codigo,nombre) VALUES (?,?,'NUEVO','Nuevo turno')",turnoDestino,destino);
        jdbc.update("INSERT INTO horarios_turno(turno_id,dia_semana,hora_entrada,hora_salida) VALUES (?,1,'08:00','20:00')",turnoDestino);
        try {
            var client=secretaria();
            var res=post(client,rutaMovimiento(),movimiento("CAMBIO",destino,turnoDestino));
            assertEquals(200,res.statusCode(),res.body());
            UUID nueva=jdbc.queryForObject("SELECT id FROM matriculas WHERE estudiante_id=? AND estado='ACTIVA'",UUID.class,estudiante);
            assertEquals(matricula,jdbc.queryForObject("SELECT matricula_anterior_id FROM matriculas WHERE id=?",UUID.class,nueva));
            assertEquals("FINALIZADA",jdbc.queryForObject("SELECT estado FROM matriculas WHERE id=?",String.class,matricula));
            assertEquals(409,post(client,rutaMovimiento(),movimiento("CAMBIO",destino,turnoDestino)).statusCode());
            String continuar=movimiento("CONTINUIDAD",ciclo,turno).replace(matricula.toString(),nueva.toString());
            assertEquals(200,post(client,rutaMovimiento(),continuar).statusCode());
            assertEquals(1,jdbc.queryForObject("SELECT count(*) FROM matriculas WHERE estudiante_id=? AND estado='ACTIVA'",Integer.class,estudiante));
            assertEquals(2,jdbc.queryForObject("SELECT count(*) FROM movimientos_matricula WHERE estudiante_id=?",Integer.class,estudiante));
        } finally {
            jdbc.update("DELETE FROM movimientos_matricula WHERE estudiante_id=?",estudiante);
            jdbc.update("UPDATE matriculas SET matricula_anterior_id=NULL WHERE estudiante_id=?",estudiante);
            jdbc.update("DELETE FROM matriculas WHERE estudiante_id=? AND id<>?",estudiante,matricula);
            jdbc.update("DELETE FROM horarios_turno WHERE turno_id=?",turnoDestino);
            jdbc.update("DELETE FROM turnos_ciclo WHERE id=?",turnoDestino);
            jdbc.update("DELETE FROM ciclos WHERE id=?",destino);
        }
    }
    @Test void cambioInvalidoRevierteCierreDeMatricula() throws Exception {
        var respuesta=post(secretaria(),rutaMovimiento(),movimiento("CAMBIO",UUID.randomUUID(),turno));
        assertEquals(404,respuesta.statusCode(),respuesta.body());
        assertEquals("ACTIVA",jdbc.queryForObject("SELECT estado FROM matriculas WHERE id=?",String.class,matricula));
        assertEquals(0,jdbc.queryForObject("SELECT count(*) FROM movimientos_matricula WHERE estudiante_id=?",Integer.class,estudiante));
    }
    @Test void administradorNoPuedeRetirarNiCrearCiclos() throws Exception {
        jdbc.update("DELETE FROM usuario_roles WHERE usuario_id=?",portero);
        jdbc.update("INSERT INTO usuario_roles(usuario_id,rol_id) SELECT ?,id FROM roles WHERE codigo='ROLE_ADMIN'",portero);
        var admin=login(portero);
        assertEquals(403,post(admin,rutaMovimiento(),movimiento("RETIRO",ciclo,turno)).statusCode());
        assertEquals(403,post(admin,"/api/secretaria/ciclos","{}").statusCode());
        assertEquals(403,admin.send(HttpRequest.newBuilder(URI.create(base()+"/api/director/ciclos")).GET().build(),HttpResponse.BodyHandlers.ofString()).statusCode());
    }
    @Test void secretariaConsultaTurnosYRechazaDestinoActual() throws Exception {
        var client=secretaria();
        assertEquals(200,client.send(HttpRequest.newBuilder(URI.create(base()+"/api/secretaria/ciclos/"+ciclo+"/turnos")).GET().build(),HttpResponse.BodyHandlers.ofString()).statusCode());
        assertEquals(409,post(client,rutaMovimiento(),movimiento("CAMBIO",ciclo,turno)).statusCode());
    }
    @Test void secretariaRestableceClaveAlumnoYCierraSesionAnterior() throws Exception {
        var alumno=login(usuario);
        var sec=secretaria();
        var res=post(sec,"/api/secretaria/estudiantes/"+estudiante+"/restablecer-password","{}");
        assertEquals(200,res.statusCode(),res.body());
        String temporal=res.body().split("\"passwordTemporal\":\"")[1].split("\"")[0];
        assertTrue(temporal.length()>=12);
        String hash=jdbc.queryForObject("SELECT password_hash FROM usuarios WHERE id=?",String.class,usuario);
        assertTrue(encoder.matches(temporal,hash));
        assertFalse(hash.contains(temporal));
        assertEquals(true,jdbc.queryForObject("SELECT debe_cambiar_password FROM usuarios WHERE id=?",Boolean.class,usuario));
        assertEquals(401,alumno.send(HttpRequest.newBuilder(URI.create(base()+"/api/auth/me")).GET().build(),HttpResponse.BodyHandlers.ofString()).statusCode());
        var nuevo=cliente();
        var acceso=post(nuevo,"/api/auth/login-celular","{\"tipoAcceso\":\"ALUMNO\",\"celular\":\"987654321\",\"password\":\""+temporal+"\"}");
        assertEquals(200,acceso.statusCode(),acceso.body());
        assertEquals(403,post(nuevo,"/api/estudiante/mi-qr","{}").statusCode());
    }
    @Test void administradorDesactivaPersonalYCierraSesionSinBorrarHistorial() throws Exception {
        var guardia=login(portero);
        UUID adminId=crearUsuario("ROLE_ADMIN");
        try {
            var admin=login(adminId);
            assertEquals(204,post(admin,"/api/admin/personal/"+portero+"/estado","{\"activo\":false}").statusCode());
            assertEquals("INACTIVO",jdbc.queryForObject("SELECT estado FROM usuarios WHERE id=?",String.class,portero));
            assertEquals(401,guardia.send(HttpRequest.newBuilder(URI.create(base()+"/api/auth/me")).GET().build(),HttpResponse.BodyHandlers.ofString()).statusCode());
            assertEquals(401,post(cliente(),"/api/auth/login","{\"identificador\":\""+portero+"@example.test\",\"password\":\""+clave+"\"}").statusCode());
            assertEquals(204,post(admin,"/api/admin/personal/"+portero+"/estado","{\"activo\":true}").statusCode());
            assertEquals(409,post(admin,"/api/admin/personal/"+adminId+"/estado","{\"activo\":false}").statusCode());
            assertEquals(403,post(admin,"/api/secretaria/estudiantes/"+estudiante+"/restablecer-password","{}").statusCode());
        } finally { jdbc.update("DELETE FROM usuarios WHERE id=?",adminId); }
    }
    @Test void secretariaNoPuedeDesactivarPersonalNiRestablecerOtroTipoDeCuenta() throws Exception {
        var sec=secretaria();
        assertEquals(403,post(sec,"/api/admin/personal/"+portero+"/estado","{\"activo\":false}").statusCode());
        assertEquals(404,post(sec,"/api/secretaria/estudiantes/"+portero+"/restablecer-password","{}").statusCode());
    }
    @Test void secretariaRestableceApoderadoSinModificarPerfil() throws Exception {
        UUID apoderadoUsuario=crearUsuario("ROLE_APODERADO"), perfil=UUID.randomUUID();
        jdbc.update("INSERT INTO apoderados(id,usuario_id) VALUES (?,?)",perfil,apoderadoUsuario);
        try {
            var res=post(secretaria(),"/api/secretaria/apoderados/"+perfil+"/restablecer-password","{}");
            assertEquals(200,res.statusCode(),res.body());
            assertEquals(true,jdbc.queryForObject("SELECT debe_cambiar_password FROM usuarios WHERE id=?",Boolean.class,apoderadoUsuario));
            assertEquals(apoderadoUsuario,jdbc.queryForObject("SELECT usuario_id FROM apoderados WHERE id=?",UUID.class,perfil));
        } finally {
            jdbc.update("DELETE FROM apoderados WHERE id=?",perfil);
            jdbc.update("DELETE FROM usuarios WHERE id=?",apoderadoUsuario);
        }
    }
    @Test void registroGeneraClaveInicialYNoLaExponeEnFicha() throws Exception {
        var sec=secretaria();
        UUID nuevoUsuario=null,nuevoEstudiante=null;
        String codigo="AUTO-"+UUID.randomUUID().toString().substring(0,8).toUpperCase(java.util.Locale.ROOT);
        String celular="9"+String.format("%08d",new java.security.SecureRandom().nextInt(100000000));
        try {
            String body="{\"codigoEstudiante\":\""+codigo+"\",\"ficha\":{\"nombres\":\"Alumno\",\"apellidos\":\"Temporal\",\"fechaNacimiento\":\"2000-01-01\",\"correo\":\""+codigo+"@example.test\",\"celular\":\""+celular+"\",\"direccionReferencial\":\"Dirección de prueba\",\"sigueTratamientoMedico\":false}}";
            var res=post(sec,"/api/secretaria/estudiantes",body);
            assertEquals(201,res.statusCode(),res.body());
            String temporal=res.body().split("\"passwordTemporal\":\"")[1].split("\"")[0];
            assertEquals(24,temporal.length());
            nuevoEstudiante=jdbc.queryForObject("SELECT id FROM estudiantes WHERE codigo_estudiante=?",UUID.class,codigo);
            nuevoUsuario=jdbc.queryForObject("SELECT usuario_id FROM estudiantes WHERE id=?",UUID.class,nuevoEstudiante);
            assertTrue(encoder.matches(temporal,jdbc.queryForObject("SELECT password_hash FROM usuarios WHERE id=?",String.class,nuevoUsuario)));
            assertTrue(res.headers().firstValue("Cache-Control").orElse("").contains("no-store"));
            var ficha=sec.send(HttpRequest.newBuilder(URI.create(base()+"/api/secretaria/estudiantes/"+nuevoEstudiante+"/ficha")).GET().build(),HttpResponse.BodyHandlers.ofString());
            assertEquals(200,ficha.statusCode());assertFalse(ficha.body().contains(temporal));assertFalse(ficha.body().contains("passwordTemporal"));
            var client=cliente();
            var acceso=post(client,"/api/auth/login-celular","{\"tipoAcceso\":\"ALUMNO\",\"celular\":\""+celular+"\",\"password\":\""+temporal+"\"}");
            assertEquals(200,acceso.statusCode(),acceso.body());assertTrue(acceso.body().contains("\"debeCambiarPassword\":true"));
            assertEquals(403,post(client,"/api/estudiante/mi-qr","{}").statusCode());
        } finally {
            if(nuevoEstudiante!=null)jdbc.update("DELETE FROM estudiantes WHERE id=?",nuevoEstudiante);
            if(nuevoUsuario!=null)jdbc.update("DELETE FROM usuarios WHERE id=?",nuevoUsuario);
        }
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
    @Test void baseImpideCelularDuplicadoAlAsignarRolAlumno() {
        jdbc.update("UPDATE usuarios SET telefono='987654321' WHERE id=?",usuario);
        jdbc.update("UPDATE usuarios SET telefono='+51987654321' WHERE id=?",portero);
        assertThrows(org.springframework.dao.DataIntegrityViolationException.class, () ->
            jdbc.update("INSERT INTO usuario_roles(usuario_id,rol_id) SELECT ?,id FROM roles WHERE codigo='ROLE_ESTUDIANTE'",portero));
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
