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

@SpringBootTest(webEnvironment=SpringBootTest.WebEnvironment.RANDOM_PORT,properties="academia.finanzas.emision-automatica=false")
class AsistenciaIntegrationTests {
    @Autowired AsistenciaService service;
    @Autowired JdbcTemplate jdbc;
    @Autowired PasswordEncoder encoder;
    @Autowired com.academiacirculo.academia.notas.service.NotasService notas;
    @Autowired com.academiacirculo.academia.notas.service.NotasExcelService notasExcel;
    @Autowired com.academiacirculo.academia.ciclos.service.HorarioSemanalService horarios;
    @Autowired com.academiacirculo.academia.reportes.ReportesAcademicos reportes;
    @Autowired SolicitudesAsistenciaService solicitudes;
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
        jdbc.update("INSERT INTO matriculas(id,codigo,estudiante_id,ciclo_id,turno_id,estado,fecha_matricula) VALUES (?,?,?,?,?,'ACTIVA',?)",matricula,matricula.toString(),estudiante,ciclo,turno,hoy);
    }
    UUID crearUsuario(String rol) {
        UUID id=UUID.randomUUID();
        jdbc.update("INSERT INTO usuarios(id,nombre_usuario,password_hash,nombres,apellidos,debe_cambiar_password) VALUES (?,?,?,'Prueba','Automática',false)",id,id.toString(),encoder.encode(clave));
        jdbc.update("INSERT INTO usuario_roles(usuario_id,rol_id) SELECT ?,id FROM roles WHERE codigo=?",id,rol);
        return id;
    }
    @AfterEach void limpiar() {
        limpiarFinanzas();
        jdbc.update("DELETE FROM notas_semanales WHERE publicacion_id IN(SELECT id FROM publicaciones_notas WHERE ciclo_id=?)",ciclo);
        jdbc.update("DELETE FROM publicaciones_notas WHERE ciclo_id=?",ciclo);
        jdbc.update("DELETE FROM cambios_horario WHERE ciclo_id=?",ciclo);
        jdbc.update("DELETE FROM bloques_horario WHERE ciclo_id=?",ciclo);
        jdbc.update("DELETE FROM movimientos_matricula WHERE estudiante_id=?",estudiante);
        jdbc.update("DELETE FROM matriculas WHERE estudiante_id=? AND id<>?",estudiante,matricula);
        jdbc.update("DELETE FROM asistencia_historial_cambios WHERE asistencia_id IN (SELECT id FROM asistencias_acceso WHERE matricula_id=?)",matricula);
        jdbc.update("DELETE FROM asistencias_acceso WHERE matricula_id=?",matricula);
        jdbc.update("DELETE FROM credenciales_qr_acceso WHERE estudiante_id=?",estudiante);
        jdbc.update("DELETE FROM matriculas WHERE id=?",matricula);
        jdbc.update("DELETE FROM horarios_turno WHERE turno_id=?",turno);
        jdbc.update("DELETE FROM turnos_ciclo WHERE id=?",turno);
        jdbc.update("DELETE FROM ciclos WHERE id=?",ciclo);
        jdbc.update("DELETE FROM estudiantes WHERE id=?",estudiante);
        jdbc.update("DELETE FROM usuarios WHERE id IN (?,?)",usuario,portero);
    }
    void limpiarFinanzas() {
        jdbc.update("DELETE FROM pago_historial_estados WHERE pago_id IN (SELECT p.id FROM pagos p JOIN cuotas_pago q ON q.id=p.cuota_pago_id WHERE q.estudiante_id=?)",estudiante);
        jdbc.update("DELETE FROM pagos WHERE cuota_pago_id IN (SELECT id FROM cuotas_pago WHERE estudiante_id=?)",estudiante);
        jdbc.update("DELETE FROM mensualidad_historial WHERE cuota_id IN (SELECT id FROM cuotas_pago WHERE estudiante_id=?)",estudiante);
        jdbc.update("DELETE FROM cuotas_pago WHERE estudiante_id=?",estudiante);
        jdbc.update("DELETE FROM planes_pago WHERE matricula_id IN (SELECT id FROM matriculas WHERE estudiante_id=?)",estudiante);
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
    @Test void busquedaManualYMarcacionQuedanIdentificadas() {
        jdbc.update("UPDATE usuarios SET telefono=? WHERE id=?", "987654321", usuario);
        var alumno = service.buscarPorCelular("+51987654321");
        assertEquals(estudiante, alumno.estudianteId());
        var marcado = service.marcarManual(alumno.estudianteId(), "ENTRADA", portero);
        assertEquals("MANUAL", marcado.registro().metodoEntrada());
        assertNull(marcado.registro().metodoSalida());
        assertEquals("MANUAL", jdbc.queryForObject("SELECT metodo_entrada FROM asistencias_acceso WHERE matricula_id=?", String.class, matricula));
    }
    @Test void generaFaltaAlCerrarHorarioYPermiteJustificarla() {
        LocalDate ayer=LocalDate.now(lima).minusDays(1);
        while (ayer.getDayOfWeek().getValue() > 5) ayer=ayer.minusDays(1);
        jdbc.update("UPDATE ciclos SET fecha_inicio=? WHERE id=?",ayer,ciclo);
        jdbc.update("UPDATE matriculas SET fecha_matricula=? WHERE id=?",ayer,matricula);
        jdbc.update("INSERT INTO horarios_turno(turno_id,dia_semana,hora_entrada,hora_salida) VALUES (?,?, '08:00','13:00')",turno,ayer.getDayOfWeek().getValue());
        LocalDate fechaFalta=ayer;
        var lista=service.consultarSecretaria(fechaFalta.toString().substring(0,7));
        var falta=lista.stream().filter(r->r.fecha().equals(fechaFalta)).findFirst().orElseThrow();
        assertEquals("FALTA",falta.estado());
        assertNull(falta.entradaEn());
        var justificada=service.justificar(falta.id(),"Motivo de salud informado a secretaría",portero);
        assertTrue(justificada.justificada());
        assertEquals("Motivo de salud informado a secretaría",justificada.motivoRevision());
    }
    @Test void secretariaPuedeJustificarYCorregirConHistorial() {
        UUID secretaria=portero;
        var qr=service.generar(usuario);
            var entrada=service.marcar(qr.contenido(),"ENTRADA",portero).registro();
            jdbc.update("UPDATE asistencias_acceso SET estado='TARDANZA' WHERE id=?",entrada.id());
            var justificada=service.justificar(entrada.id(),"Incidencia comunicada por la familia",secretaria);
            assertTrue(justificada.justificada());
            assertEquals("Incidencia comunicada por la familia",justificada.motivoRevision());
            var corregida=service.corregir(entrada.id(),"PUNTUAL","Horario excepcional autorizado",secretaria);
            assertEquals("PUNTUAL",corregida.estado());
            assertFalse(corregida.justificada());
            assertEquals(2,jdbc.queryForObject("SELECT COUNT(*) FROM asistencia_historial_cambios WHERE asistencia_id=?",Integer.class,entrada.id()));
            assertEquals(1,service.consultarSecretaria(LocalDate.now(lima).toString().substring(0,7)).size());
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
    @Test void qrFijoNoTieneVencimiento() {
        var qr=service.generar(usuario);
        assertNull(qr.expiraEn());
        assertNull(jdbc.queryForObject("SELECT expira_en FROM credenciales_qr_acceso WHERE estudiante_id=?",Timestamp.class,estudiante));
        assertNotNull(service.marcar(qr.contenido(),"ENTRADA",portero).registro());
    }
    @Test void qrPermaneceFijoYNoGuardaTokenEnClaro() {
        var primero=service.generar(usuario); var siguiente=service.generar(usuario);
        assertEquals(primero.contenido(),siguiente.contenido());
        assertTrue(primero.contenido().startsWith("AC2:"));
        String almacenado=jdbc.queryForObject("SELECT token_hash FROM credenciales_qr_acceso WHERE estudiante_id=?",String.class,estudiante);
        assertEquals(64,almacenado.length()); assertNotEquals(siguiente.contenido(),almacenado);
        assertNotNull(service.marcar(primero.contenido(),"ENTRADA",portero).registro());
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
            limpiarFinanzas();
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

    @Autowired com.academiacirculo.academia.pagos.FinanzasService finanzas;
    UUID emitirCuota() {
        finanzas.generarAlumno(estudiante,LocalDate.now(lima).withDayOfMonth(1),portero);
        return jdbc.queryForObject("SELECT id FROM cuotas_pago WHERE estudiante_id=?",UUID.class,estudiante);
    }
    @Test void mensualidadUnicaBecaYLimiteDeTolerancia() {
        jdbc.update("UPDATE matriculas SET beca_tipo='ECONOMICA',beca_porcentaje=50 WHERE id=?",matricula);
        UUID cuota=emitirCuota();emitirCuota();
        assertEquals(1,jdbc.queryForObject("SELECT count(*) FROM cuotas_pago WHERE estudiante_id=?",Integer.class,estudiante));
        assertEquals(0,new java.math.BigDecimal("150.00").compareTo(jdbc.queryForObject("SELECT monto FROM cuotas_pago WHERE id=?",java.math.BigDecimal.class,cuota)));
        LocalDate fin=LocalDate.of(2026,12,31);
        assertFalse(com.academiacirculo.academia.pagos.FinanzasService.vencida(fin,LocalDate.of(2027,1,5)));
        assertTrue(com.academiacirculo.academia.pagos.FinanzasService.vencida(fin,LocalDate.of(2027,1,6)));
    }
    @Test void cobroCompletoAnulacionYRecobroConHistorial() throws Exception {
        var sec=secretaria(); UUID cuota=emitirCuota();
        String ruta="/api/secretaria/finanzas/"+cuota;
        assertEquals(409,post(sec,ruta+"/cobrar","{\"metodo\":\"PLIN\",\"montoConfirmado\":100,\"version\":0}").statusCode());
        var cobro=post(sec,ruta+"/cobrar","{\"metodo\":\"PLIN\",\"montoConfirmado\":300,\"version\":0}");
        assertEquals(200,cobro.statusCode(),cobro.body());
        assertEquals(409,post(sec,ruta+"/cobrar","{\"metodo\":\"EFECTIVO\",\"montoConfirmado\":300,\"version\":0}").statusCode());
        UUID pago=jdbc.queryForObject("SELECT id FROM pagos WHERE cuota_pago_id=?",UUID.class,cuota);
        assertEquals(200,post(sec,"/api/secretaria/finanzas/pagos/"+pago+"/anular","{\"motivo\":\"Medio registrado por error\"}").statusCode());
        assertEquals("PENDIENTE",jdbc.queryForObject("SELECT estado FROM cuotas_pago WHERE id=?",String.class,cuota));
        assertEquals(409,post(sec,"/api/secretaria/finanzas/pagos/"+pago+"/anular","{\"motivo\":\"Repetición\"}").statusCode());
        assertEquals(200,post(sec,ruta+"/cobrar","{\"metodo\":\"EFECTIVO\",\"montoConfirmado\":300,\"version\":2}").statusCode());
        assertEquals(2,jdbc.queryForObject("SELECT count(*) FROM pagos WHERE cuota_pago_id=?",Integer.class,cuota));
        assertEquals(4,finanzas.historial(cuota).size());
    }
    @Test void ajusteBecaYPermisosFinancieros() throws Exception {
        var sec=secretaria(); UUID cuota=emitirCuota(); String ruta="/api/secretaria/finanzas/"+cuota;
        var ajuste=post(sec,ruta+"/ajustar","{\"tipo\":\"RENDIMIENTO\",\"porcentaje\":25,\"montoManual\":100,\"motivo\":\"Ingreso a mitad de mes\",\"version\":0}");
        assertEquals(200,ajuste.statusCode(),ajuste.body());
        assertEquals(0,new java.math.BigDecimal("100").compareTo(jdbc.queryForObject("SELECT monto FROM cuotas_pago WHERE id=?",java.math.BigDecimal.class,cuota)));
        assertEquals(409,post(sec,ruta+"/ajustar","{\"tipo\":\"NINGUNA\",\"porcentaje\":0,\"motivo\":\"Solicitud desactualizada\",\"version\":0}").statusCode());
        assertEquals(400,post(sec,ruta+"/ajustar","{\"tipo\":\"RENDIMIENTO\",\"porcentaje\":75,\"motivo\":\"No permitido\",\"version\":1}").statusCode());
        assertEquals(403,post(login(usuario),ruta+"/cobrar","{\"metodo\":\"EFECTIVO\",\"montoConfirmado\":100,\"version\":1}").statusCode());
        jdbc.update("DELETE FROM usuario_roles WHERE usuario_id=?",portero);
        jdbc.update("INSERT INTO usuario_roles(usuario_id,rol_id) SELECT ?,id FROM roles WHERE codigo='ROLE_ADMIN'",portero);
        var admin=login(portero);
        assertEquals(403,post(admin,ruta+"/cobrar","{\"metodo\":\"EFECTIVO\",\"montoConfirmado\":100,\"version\":1}").statusCode());
        var lista=admin.send(HttpRequest.newBuilder(URI.create(base()+"/api/admin/finanzas?mes="+YearMonth.now(lima))).GET().build(),HttpResponse.BodyHandlers.ofString());
        assertEquals(200,lista.statusCode());
    }
    @Test void cambioDeCicloConservaMensualidadPagadaYBeca() throws Exception {
        jdbc.update("UPDATE matriculas SET beca_tipo='ECONOMICA',beca_porcentaje=50 WHERE id=?",matricula);
        UUID cuota=emitirCuota();
        finanzas.cobrar(cuota,new com.academiacirculo.academia.pagos.FinanzasService.Cobro(com.academiacirculo.academia.pagos.FinanzasService.Metodo.YAPE,new java.math.BigDecimal("150"),0L),portero);
        var sec=secretaria();
        assertEquals(200,post(sec,rutaMovimiento(),movimiento("RETIRO",ciclo,turno)).statusCode());
        var res=post(sec,"/api/secretaria/matriculas","{\"estudianteId\":\""+estudiante+"\",\"cicloId\":\""+ciclo+"\",\"turnoId\":\""+turno+"\"}");
        assertEquals(201,res.statusCode(),res.body());
        assertEquals(1,jdbc.queryForObject("SELECT count(*) FROM cuotas_pago WHERE estudiante_id=?",Integer.class,estudiante));
        assertEquals("PAGADO",jdbc.queryForObject("SELECT estado FROM cuotas_pago WHERE id=?",String.class,cuota));
        assertEquals(50,jdbc.queryForObject("SELECT beca_porcentaje FROM matriculas WHERE estudiante_id=? AND estado='ACTIVA'",Integer.class,estudiante));
    }

    @Autowired com.academiacirculo.academia.pagos.ReportesFinancieros reportesFinancieros;
    @Test void constanciaYExcelRealesRestringidosConservanNombreDelCobro() throws Exception {
        var sec=secretaria();UUID cuota=emitirCuota();
        finanzas.cobrar(cuota,new com.academiacirculo.academia.pagos.FinanzasService.Cobro(com.academiacirculo.academia.pagos.FinanzasService.Metodo.TRANSFERENCIA,new java.math.BigDecimal("300"),0L),portero);
        UUID pago=jdbc.queryForObject("SELECT id FROM pagos WHERE cuota_pago_id=?",UUID.class,cuota);
        jdbc.update("UPDATE usuarios SET nombres='Nombre cambiado' WHERE id=?",usuario);
        byte[] pdf=reportesFinancieros.constancia(pago);
        try(var documento=org.apache.pdfbox.Loader.loadPDF(pdf)) {
            String texto=new org.apache.pdfbox.text.PDFTextStripper().getText(documento);
            assertTrue(texto.contains("Prueba Automática"));assertFalse(texto.contains("Nombre cambiado"));
            assertTrue(texto.contains("300.00"));assertTrue(texto.contains("TRANSFERENCIA"));
        }
        byte[] excel=reportesFinancieros.excel(LocalDate.now(lima).withDayOfMonth(1));
        try(var libro=new org.apache.poi.xssf.usermodel.XSSFWorkbook(new java.io.ByteArrayInputStream(excel))) {
            assertEquals(2,libro.getNumberOfSheets());assertNotNull(libro.getSheet("Mensualidades"));assertNotNull(libro.getSheet("Cobros del mes"));
        }
        String url=base()+"/api/admin/finanzas/excel?mes="+YearMonth.now(lima);
        assertEquals(403,sec.send(HttpRequest.newBuilder(URI.create(url)).GET().build(),HttpResponse.BodyHandlers.ofByteArray()).statusCode());
        assertEquals(403,login(usuario).send(HttpRequest.newBuilder(URI.create(base()+"/api/secretaria/finanzas/pagos/"+pago+"/constancia")).GET().build(),HttpResponse.BodyHandlers.ofByteArray()).statusCode());
    }
    @Test void becaRendimientoNoSeArrastraYOtroCobroConcurrenteEsRechazado() {
        jdbc.update("UPDATE matriculas SET beca_tipo='RENDIMIENTO',beca_porcentaje=50,beca_mes=? WHERE id=?",LocalDate.now(lima).withDayOfMonth(1).minusMonths(1),matricula);
        UUID cuota=emitirCuota();
        assertEquals(0,new java.math.BigDecimal("300").compareTo(jdbc.queryForObject("SELECT monto FROM cuotas_pago WHERE id=?",java.math.BigDecimal.class,cuota)));
        var solicitud=new com.academiacirculo.academia.pagos.FinanzasService.Cobro(com.academiacirculo.academia.pagos.FinanzasService.Metodo.EFECTIVO,new java.math.BigDecimal("300"),0L);
        java.util.function.Supplier<Boolean> cobrar=()->{try{finanzas.cobrar(cuota,solicitud,portero);return true;}catch(ConflictoDeDatosException e){return false;}};
        var a=CompletableFuture.supplyAsync(cobrar);var b=CompletableFuture.supplyAsync(cobrar);
        assertNotEquals(a.join(),b.join());
        assertEquals(1,jdbc.queryForObject("SELECT count(*) FROM pagos WHERE cuota_pago_id=?",Integer.class,cuota));
    }
    @Test void retiroNoGeneraMesesPosterioresYTarifaNoReescribeCuotas() {
        UUID cuota=emitirCuota();LocalDate futuro=LocalDate.now(lima).withDayOfMonth(1).plusMonths(2);
        try {
            finanzas.tarifa(new com.academiacirculo.academia.pagos.FinanzasService.Tarifa(futuro,new java.math.BigDecimal("350"),"Nuevo precio próximo ciclo"),portero);
            assertEquals(0,new java.math.BigDecimal("300").compareTo(jdbc.queryForObject("SELECT monto FROM cuotas_pago WHERE id=?",java.math.BigDecimal.class,cuota)));
            assertThrows(IllegalArgumentException.class,()->finanzas.tarifa(new com.academiacirculo.academia.pagos.FinanzasService.Tarifa(LocalDate.now(lima).withDayOfMonth(1),new java.math.BigDecimal("350"),"No retroactivo"),portero));
            limpiarFinanzas();
            jdbc.update("UPDATE matriculas SET estado='RETIRADA',cerrada_en=? WHERE id=?",java.sql.Timestamp.from(LocalDate.now(lima).withDayOfMonth(1).minusDays(1).atStartOfDay(lima).toInstant()),matricula);
            assertEquals(0,finanzas.generarAlumno(estudiante,LocalDate.now(lima).withDayOfMonth(1),portero));
        } finally {jdbc.update("DELETE FROM tarifas_mensuales WHERE desde=?",futuro);}
    }

    @Test void dashboardAdministradorConsultaDoceMesesSinAccesoSecretaria() throws Exception {
        var sec=secretaria();String ruta=base()+"/api/admin/dashboard?anio="+LocalDate.now(lima).getYear();
        assertEquals(403,sec.send(HttpRequest.newBuilder(URI.create(ruta)).GET().build(),HttpResponse.BodyHandlers.ofString()).statusCode());
        jdbc.update("DELETE FROM usuario_roles WHERE usuario_id=?",portero);
        jdbc.update("INSERT INTO usuario_roles(usuario_id,rol_id) SELECT ?,id FROM roles WHERE codigo='ROLE_ADMIN'",portero);
        var res=login(portero).send(HttpRequest.newBuilder(URI.create(ruta)).GET().build(),HttpResponse.BodyHandlers.ofString());
        assertEquals(200,res.statusCode(),res.body());assertTrue(res.body().contains("\"mes\":12"));assertTrue(res.body().contains("\"pendiente\""));
    }

    @Autowired com.academiacirculo.academia.pagos.ControlAccesoAlumno controlAcceso;
    @Test void deudaRestringePortalYEntradaPeroPermiteSalidaYSeLevantaAlPagar() throws Exception {
        var sec=secretaria();var alumno=login(usuario);UUID cuota=emitirCuota();
        var qr=service.generar(usuario);service.marcar(qr.contenido(),"ENTRADA",portero);
        jdbc.update("UPDATE cuotas_pago SET fecha_vencimiento=? WHERE id=?",LocalDate.now(lima).minusDays(6),cuota);
        assertFalse(controlAcceso.estado(usuario).habilitado());
        assertEquals(403,post(alumno,"/api/estudiante/mi-qr","{}").statusCode());
        assertThrows(ConflictoDeDatosException.class,()->service.marcar(qr.contenido(),"ENTRADA",portero));
        assertNotNull(service.marcar(qr.contenido(),"SALIDA",portero).registro().salidaEn());
        var estado=alumno.send(HttpRequest.newBuilder(URI.create(base()+"/api/estudiante/estado-acceso")).GET().build(),HttpResponse.BodyHandlers.ofString());
        assertEquals(200,estado.statusCode());assertTrue(estado.body().contains("\"deudaVencida\":true"));
        assertEquals(200,post(sec,"/api/secretaria/finanzas/"+cuota+"/cobrar","{\"metodo\":\"EFECTIVO\",\"montoConfirmado\":300,\"version\":0}").statusCode());
        assertTrue(controlAcceso.estado(usuario).habilitado());
        assertEquals(200,post(alumno,"/api/estudiante/mi-qr","{}").statusCode());
    }
    @Test void saldoSoloApoderadoVinculadoSinExponerAlAlumnoNiAOtrosApoderados() throws Exception {
        emitirCuota();UUID tutor=crearUsuario("ROLE_APODERADO"), ajeno=crearUsuario("ROLE_APODERADO"),perfil=UUID.randomUUID();
        jdbc.update("INSERT INTO apoderados(id,usuario_id) VALUES (?,?)",perfil,tutor);
        jdbc.update("INSERT INTO estudiante_apoderados(estudiante_id,apoderado_id,parentesco) VALUES (?,?,'PADRE')",estudiante,perfil);
        try {
            assertFalse(controlAcceso.estado(usuario).mostrarSaldo());assertNull(controlAcceso.estado(usuario).pendiente());
            String url=base()+"/api/apoderado/hijos/"+estudiante+"/saldo";
            var res=login(tutor).send(HttpRequest.newBuilder(URI.create(url)).GET().build(),HttpResponse.BodyHandlers.ofString());
            assertEquals(200,res.statusCode());assertTrue(res.body().contains("300"));
            assertEquals(404,login(ajeno).send(HttpRequest.newBuilder(URI.create(url)).GET().build(),HttpResponse.BodyHandlers.ofString()).statusCode());
            jdbc.update("UPDATE matriculas SET estado='RETIRADA',cerrada_en=CURRENT_TIMESTAMP WHERE id=?",matricula);
            assertFalse(controlAcceso.estado(usuario).habilitado());
            assertEquals(0,new java.math.BigDecimal("300").compareTo(controlAcceso.saldoApoderado(tutor,estudiante)));
        } finally {jdbc.update("DELETE FROM apoderados WHERE id=?",perfil);jdbc.update("DELETE FROM usuarios WHERE id IN (?,?)",tutor,ajeno);}
    }

    @Autowired com.academiacirculo.academia.config.CuentasDemoService demo;
    @Test void demoRechazaServidorRemotoYSeCreaUnaSolaVezConClavesProtegidas() throws Exception {
        assertThrows(IllegalArgumentException.class,()->demo.crear("jdbc:postgresql://servidor.example/db",clave,clave,clave));
        UUID demoEstudiante=null,demoCiclo=null,demoTurno=null;
        try {
            assertTrue(demo.crear("jdbc:postgresql://127.0.0.1:55433/postgres",clave,clave,clave));
            demoEstudiante=jdbc.queryForObject("SELECT id FROM estudiantes WHERE codigo_estudiante='DEMO-LOCAL-001'",UUID.class);
            demoCiclo=jdbc.queryForObject("SELECT id FROM ciclos WHERE codigo='DEMO-LOCAL'",UUID.class);
            demoTurno=jdbc.queryForObject("SELECT id FROM turnos_ciclo WHERE ciclo_id=?",UUID.class,demoCiclo);
            assertFalse(demo.crear("jdbc:postgresql://localhost/postgres","otra-clave-distinta","otra-clave-distinta","otra-clave-distinta"));
            assertEquals(3,jdbc.queryForObject("SELECT count(*) FROM cuentas_demo_local",Integer.class));
            for(var rol:List.of("admin","secretaria","alumno")) {
                UUID id=jdbc.queryForObject("SELECT usuario_id FROM cuentas_demo_local WHERE clave=?",UUID.class,rol);
                assertTrue(encoder.matches(clave,jdbc.queryForObject("SELECT password_hash FROM usuarios WHERE id=?",String.class,id)));
                assertTrue(jdbc.queryForObject("SELECT debe_cambiar_password FROM usuarios WHERE id=?",Boolean.class,id));
                String body=rol.equals("alumno")?"{\"tipoAcceso\":\"ALUMNO\",\"celular\":\"900112233\",\"password\":\""+clave+"\"}":"{\"tipoAcceso\":\"PERSONAL\",\"identificador\":\""+rol+".demo@example.test\",\"password\":\""+clave+"\"}";
                var respuesta=post(cliente(),rol.equals("alumno")?"/api/auth/login-celular":"/api/auth/login",body);
                assertEquals(200,respuesta.statusCode(),respuesta.body());
            }
        } finally {
            if(demoEstudiante!=null) {
                jdbc.update("DELETE FROM mensualidad_historial WHERE cuota_id IN (SELECT id FROM cuotas_pago WHERE estudiante_id=?)",demoEstudiante);
                jdbc.update("DELETE FROM cuotas_pago WHERE estudiante_id=?",demoEstudiante);
                jdbc.update("DELETE FROM planes_pago WHERE matricula_id IN (SELECT id FROM matriculas WHERE estudiante_id=?)",demoEstudiante);
                jdbc.update("DELETE FROM matriculas WHERE estudiante_id=?",demoEstudiante);
                jdbc.update("DELETE FROM estudiantes WHERE id=?",demoEstudiante);
                jdbc.update("DELETE FROM horarios_turno WHERE turno_id=?",demoTurno);jdbc.update("DELETE FROM turnos_ciclo WHERE id=?",demoTurno);jdbc.update("DELETE FROM ciclos WHERE id=?",demoCiclo);
            }
            var ids=jdbc.query("SELECT usuario_id FROM cuentas_demo_local",(r,n)->r.getObject(1,UUID.class));
            jdbc.update("DELETE FROM cuentas_demo_local");
            for(UUID id:ids)jdbc.update("DELETE FROM usuarios WHERE id=?",id);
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

    @Test void notasExigenTodosLosValoresYPublicacionEsDefinitiva() {
        var entrada=new com.academiacirculo.academia.notas.service.NotasService.NotaEntrada(estudiante,null);
        notas.guardarBorrador(ciclo,1,portero,List.of(entrada));
        assertThrows(IllegalArgumentException.class,()->notas.publicar(ciclo,1,portero));
        assertFalse(notas.consultarNotaActual(estudiante).disponible());
        assertThrows(IllegalArgumentException.class,()->notas.guardarBorrador(ciclo,1,portero,List.of(new com.academiacirculo.academia.notas.service.NotasService.NotaEntrada(estudiante,2001))));
        notas.guardarBorrador(ciclo,1,portero,List.of(new com.academiacirculo.academia.notas.service.NotasService.NotaEntrada(estudiante,0)));
        notas.publicar(ciclo,1,portero);
        assertEquals(0,notas.consultarNotaActual(estudiante).nota());
        assertThrows(IllegalArgumentException.class,()->notas.guardarBorrador(ciclo,1,portero,List.of(entrada)));
        assertThrows(IllegalArgumentException.class,()->notas.publicar(ciclo,1,portero));
        assertNull(notas.obtenerBorrador(ciclo,1).alumnos().getFirst().puesto());
    }
    @Test void rankingCompartePuestoConservaHistoriaYExcelSeparaPermisos() throws Exception {
        UUID otro=UUID.randomUUID(),otraMatricula=UUID.randomUUID();
        jdbc.update("INSERT INTO estudiantes(id,usuario_id,codigo_estudiante) VALUES (?,?,?)",otro,portero,"T-"+otro.toString().substring(0,8));
        jdbc.update("INSERT INTO matriculas(id,codigo,estudiante_id,ciclo_id,turno_id,estado,fecha_matricula) VALUES (?,?,?,?,?,'ACTIVA',CURRENT_DATE)",otraMatricula,otraMatricula.toString(),otro,ciclo,turno);
        try {
            notas.guardarBorrador(ciclo,1,portero,List.of(new com.academiacirculo.academia.notas.service.NotasService.NotaEntrada(estudiante,1800),new com.academiacirculo.academia.notas.service.NotasService.NotaEntrada(otro,1800)));
            notas.publicar(ciclo,1,portero);
            assertTrue(notas.rankingPublicado(ciclo,1).alumnos().stream().allMatch(a->a.puesto()==1));
            jdbc.update("UPDATE matriculas SET estado='RETIRADA',cerrada_en=CURRENT_TIMESTAMP WHERE id=?",otraMatricula);
            assertEquals(2,notas.rankingPublicado(ciclo,1).alumnos().size());
            notas.guardarBorrador(ciclo,2,portero,List.of(new com.academiacirculo.academia.notas.service.NotasService.NotaEntrada(estudiante,1500)));
            notas.publicar(ciclo,2,portero);
            assertEquals(1500,notas.consultarNotaActual(estudiante).nota());
            assertEquals(2,notas.historial(ciclo).size());
            try(var wb=new org.apache.poi.xssf.usermodel.XSSFWorkbook(new java.io.ByteArrayInputStream(notasExcel.generar(notas.obtenerBorrador(ciclo,1),false)))){assertEquals("Código",wb.getSheetAt(0).getRow(3).getCell(0).getStringCellValue());}
            try(var wb=new org.apache.poi.xssf.usermodel.XSSFWorkbook(new java.io.ByteArrayInputStream(notasExcel.generar(notas.rankingPublicado(ciclo,1),true)))){assertEquals("Puesto",wb.getSheetAt(0).getRow(3).getCell(0).getStringCellValue());}
        } finally {
            jdbc.update("DELETE FROM notas_semanales WHERE estudiante_id=?",otro);
            jdbc.update("DELETE FROM matriculas WHERE id=?",otraMatricula);
            jdbc.update("DELETE FROM estudiantes WHERE id=?",otro);
        }
    }
    @Test void dosPublicacionesConcurrentesSoloUnaEsAceptada() {
        notas.guardarBorrador(ciclo,1,portero,List.of(new com.academiacirculo.academia.notas.service.NotasService.NotaEntrada(estudiante,1900)));
        java.util.function.Supplier<Boolean> publicar=()->{try{notas.publicar(ciclo,1,portero);return true;}catch(IllegalArgumentException e){return false;}};
        var a=CompletableFuture.supplyAsync(publicar);var b=CompletableFuture.supplyAsync(publicar);
        assertNotEquals(a.join(),b.join());assertEquals(1,notas.historial(ciclo).size());
    }
    @Test void precargaHorarioCompletoYExcepcionesConAuditoria() {
        horarios.clasificar(ciclo,"ANUAL");
        var h=horarios.consultar(ciclo);
        assertEquals(30,h.bloques().size());
        assertTrue(h.bloques().stream().anyMatch(b->b.dia()==5&&b.inicio().equals(LocalTime.of(18,0))&&b.actividad().equals("Examen general semanal")));
        var bloque=h.bloques().getFirst();
        horarios.corregir(ciclo,new com.academiacirculo.academia.ciclos.service.HorarioSemanalService.Bloque(bloque.id(),bloque.dia(),bloque.inicio(),bloque.fin(),"Repaso de Aritmética"),"Repaso previo al examen",portero);
        assertEquals(1,jdbc.queryForObject("SELECT COUNT(*) FROM cambios_horario WHERE ciclo_id=?",Integer.class,ciclo));
        assertThrows(ConflictoDeDatosException.class,()->horarios.clasificar(ciclo,"ESCOLAR"));
        assertEquals(1,jdbc.queryForObject("SELECT COUNT(*) FROM turnos_ciclo WHERE ciclo_id=?",Integer.class,ciclo));
    }
    @Test void cambioMatriculaMismoDiaMantieneUnaEntradaYSalida() {
        var qr=service.generar(usuario);var entrada=service.marcar(qr.contenido(),"ENTRADA",portero);
        jdbc.update("UPDATE matriculas SET estado='FINALIZADA',cerrada_en=CURRENT_TIMESTAMP WHERE id=?",matricula);
        UUID nueva=UUID.randomUUID();
        jdbc.update("INSERT INTO matriculas(id,codigo,estudiante_id,ciclo_id,turno_id,estado,fecha_matricula) VALUES (?,?,?,?,?,'ACTIVA',CURRENT_DATE)",nueva,nueva.toString(),estudiante,ciclo,turno);
        assertEquals(entrada.registro().id(),service.marcar(qr.contenido(),"ENTRADA",portero).registro().id());
        assertEquals(entrada.registro().id(),service.marcar(qr.contenido(),"SALIDA",portero).registro().id());
        assertEquals(1,jdbc.queryForObject("SELECT COUNT(*) FROM asistencias_acceso WHERE estudiante_id=?",Integer.class,estudiante));
    }
    @Test void solicitudAdjuntoPrivadoRevisionAtomicaYNoRepetible() throws Exception {
        var id=service.marcar(service.generar(usuario).contenido(),"ENTRADA",portero).registro().id();
        jdbc.update("UPDATE asistencias_acceso SET estado='TARDANZA' WHERE id=?",id);
        byte[] contenido="%PDF-1.7 documento de prueba".getBytes(java.nio.charset.StandardCharsets.UTF_8);
        var archivo=new org.springframework.mock.web.MockMultipartFile("archivo","constancia.pdf","application/pdf",contenido);
        assertThrows(com.academiacirculo.academia.shared.exception.RecursoNoEncontradoException.class,()->solicitudes.solicitar(id,"Motivo ajeno al alumno",portero,archivo));
        UUID solicitud=solicitudes.solicitar(id,"Consulta médica registrada",usuario,archivo);
        assertArrayEquals(contenido,solicitudes.descargar(solicitud,usuario).contenido());
        assertThrows(com.academiacirculo.academia.shared.exception.RecursoNoEncontradoException.class,()->solicitudes.descargar(solicitud,portero));
        solicitudes.revisar(solicitud,true,"Constancia verificada por secretaría",portero);
        assertTrue(service.propias(usuario).getFirst().justificada());
        assertEquals("APROBADA",solicitudes.listar(usuario).getFirst().estado());
        assertThrows(ConflictoDeDatosException.class,()->solicitudes.revisar(solicitud,false,"Revisión duplicada no permitida",portero));
        assertEquals(1,jdbc.queryForObject("SELECT COUNT(*) FROM asistencia_historial_cambios WHERE asistencia_id=?",Integer.class,id));
    }
    @Test void adjuntoInvalidoNoCreaSolicitudYReportesProducenExcel() throws Exception {
        var id=service.marcar(service.generar(usuario).contenido(),"ENTRADA",portero).registro().id();
        jdbc.update("UPDATE asistencias_acceso SET estado='TARDANZA' WHERE id=?",id);
        assertThrows(IllegalArgumentException.class,()->solicitudes.solicitar(id,"Consulta médica",usuario,new org.springframework.mock.web.MockMultipartFile("archivo","falso.pdf","application/pdf","<script>".getBytes())));
        assertTrue(solicitudes.listar(usuario).isEmpty());
        for(String tipo:List.of("asistencia","matriculas"))try(var wb=new org.apache.poi.xssf.usermodel.XSSFWorkbook(new java.io.ByteArrayInputStream(reportes.excel(tipo,YearMonth.now(lima).toString())))){assertEquals(1,wb.getNumberOfSheets());assertTrue(wb.getSheetAt(0).getLastRowNum()>=1);}
    }
    @Test void reportesSoloAdminQrSecretariaYNotasAlumnoPropias() throws Exception {
        var sec=secretaria();var alumno=login(usuario);
        String mes=YearMonth.now(lima).toString();
        assertEquals(403,sec.send(HttpRequest.newBuilder(URI.create(base()+"/api/admin/reportes/asistencia/excel?mes="+mes)).GET().build(),HttpResponse.BodyHandlers.ofString()).statusCode());
        assertEquals(403,alumno.send(HttpRequest.newBuilder(URI.create(base()+"/api/admin/notas/ciclos/"+ciclo)).GET().build(),HttpResponse.BodyHandlers.ofString()).statusCode());
        assertEquals(200,post(sec,"/api/secretaria/estudiantes/"+estudiante+"/qr","{}").statusCode());
        assertEquals(403,post(alumno,"/api/secretaria/estudiantes/"+estudiante+"/qr","{}").statusCode());
        notas.guardarBorrador(ciclo,1,portero,List.of(new com.academiacirculo.academia.notas.service.NotasService.NotaEntrada(estudiante,1700)));notas.publicar(ciclo,1,portero);
        var respuesta=alumno.send(HttpRequest.newBuilder(URI.create(base()+"/api/estudiante/mi-nota")).GET().build(),HttpResponse.BodyHandlers.ofString());
        assertEquals(200,respuesta.statusCode());assertTrue(respuesta.body().contains("1700"));assertFalse(respuesta.body().contains("alumnos"));
    }
    String base(){return "http://127.0.0.1:"+port;}
    @Test void registroApoderadoCorreoYAlumnoMenorCompleto() throws Exception {
        var sec=secretaria();
        String marca=UUID.randomUUID().toString().substring(0,8);
        String correo="tutor-"+marca+"@example.test";
        String dni=String.format("%08d",new java.security.SecureRandom().nextInt(100000000));
        String celular="9"+dni;
        String cuerpo="""
            {"nombres":"Tutor","apellidos":"Prueba","dni":"%s","celular":"%s","correo":"%s","passwordTemporal":"Temporal!2026Prueba"}
            """.formatted(dni,celular,correo.toUpperCase(Locale.ROOT));
        UUID tutor=null, perfil=null, alumno=null, cuenta=null;
        String codigo="MENOR-"+marca.toUpperCase(Locale.ROOT);
        try {
            assertEquals(400,post(sec,"/api/secretaria/apoderados",cuerpo.replace(correo.toUpperCase(Locale.ROOT),"")).statusCode());
            assertEquals(400,post(sec,"/api/secretaria/apoderados",cuerpo.replace(correo.toUpperCase(Locale.ROOT),"correo-invalido")).statusCode());
            var creado=post(sec,"/api/secretaria/apoderados",cuerpo);
            assertEquals(201,creado.statusCode(),creado.body());
            assertFalse(creado.body().contains("Temporal!2026Prueba"));
            tutor=jdbc.queryForObject("SELECT id FROM usuarios WHERE correo=?",UUID.class,correo);
            perfil=jdbc.queryForObject("SELECT id FROM apoderados WHERE usuario_id=?",UUID.class,tutor);
            var acceso=post(cliente(),"/api/auth/login","""
                {"identificador":"%s","password":"Temporal!2026Prueba"}
                """.formatted(correo));
            assertEquals(200,acceso.statusCode(),acceso.body());
            assertTrue(acceso.body().contains("\"debeCambiarPassword\":true"));
            var duplicado=post(sec,"/api/secretaria/apoderados",cuerpo.replace(dni,"87654321"));
            assertEquals(409,duplicado.statusCode(),duplicado.body());
            String ficha="""
                {"codigoEstudiante":"%s","ficha":{"nombres":"Alumno","apellidos":"Menor","fechaNacimiento":"%s","correo":"alumno-%s@example.test","celular":"%s","direccionReferencial":"Direccion prueba","sigueTratamientoMedico":false}%s}
                """;
            String telefono="9"+String.format("%08d",new java.security.SecureRandom().nextInt(100000000));
            var sinTutor=post(sec,"/api/secretaria/estudiantes",ficha.formatted(codigo,LocalDate.now(lima).minusYears(16),marca,telefono,""));
            assertEquals(409,sinTutor.statusCode(),sinTutor.body());
            assertEquals(0,jdbc.queryForObject("SELECT count(*) FROM estudiantes WHERE codigo_estudiante=?",Integer.class,codigo));
            var conTutor=post(sec,"/api/secretaria/estudiantes",ficha.formatted(codigo,LocalDate.now(lima).minusYears(16),marca,telefono,",\"apoderado\":{\"apoderadoId\":\""+perfil+"\",\"parentesco\":\"MADRE\"}"));
            assertEquals(201,conTutor.statusCode(),conTutor.body());
            alumno=jdbc.queryForObject("SELECT id FROM estudiantes WHERE codigo_estudiante=?",UUID.class,codigo);
            cuenta=jdbc.queryForObject("SELECT usuario_id FROM estudiantes WHERE id=?",UUID.class,alumno);
            assertEquals(perfil,jdbc.queryForObject("SELECT apoderado_id FROM estudiante_apoderados WHERE estudiante_id=?",UUID.class,alumno));
        } finally {
            if(alumno!=null) {jdbc.update("DELETE FROM estudiante_apoderados WHERE estudiante_id=?",alumno);jdbc.update("DELETE FROM estudiantes WHERE id=?",alumno);}
            if(cuenta!=null)jdbc.update("DELETE FROM usuarios WHERE id=?",cuenta);
            if(perfil!=null)jdbc.update("DELETE FROM apoderados WHERE id=?",perfil);
            if(tutor!=null)jdbc.update("DELETE FROM usuarios WHERE id=?",tutor);
        }
    }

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
