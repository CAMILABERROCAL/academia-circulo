package com.academiacirculo.academia.notas.service;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.academiacirculo.academia.notas.repository.NotasRepository;
import com.academiacirculo.academia.notas.repository.NotasRepository.AlumnoFila;
import com.academiacirculo.academia.notas.repository.NotasRepository.NotaGuardada;
import com.academiacirculo.academia.notas.repository.NotasRepository.NotaPersonalFila;
import com.academiacirculo.academia.notas.repository.NotasRepository.PublicacionFila;
import com.academiacirculo.academia.notas.repository.NotasRepository.PublicacionResumenFila;

@Service
public class NotasService {

    private final NotasRepository repository;

    public NotasService(NotasRepository repository) {
        this.repository = repository;
    }

    @Transactional(readOnly = true)
    public PublicacionResponse obtenerBorrador(UUID cicloId, int semana) {
        validarSemana(semana);
        validarCiclo(cicloId);
        return repository.buscarPublicacion(cicloId, semana)
                .map(this::construirRespuesta)
                .orElseGet(() -> new PublicacionResponse(
                        null,
                        cicloId,
                        repository.buscarNombreCiclo(cicloId),
                        semana,
                        "BORRADOR",
                        null,
                        repository.listarAlumnosActivos(cicloId).stream()
                                .map(alumno -> mapearAlumno(alumno, false))
                                .toList()));
    }

    @Transactional
    public PublicacionResponse guardarBorrador(
            UUID cicloId, int semana, UUID usuarioId, List<NotaEntrada> entradas) {
        validarSemana(semana);
        validarCiclo(cicloId);
        if (entradas == null) {
            throw new IllegalArgumentException("Debes enviar la tabla de notas.");
        }

        repository.bloquearGestionAcademica();
        repository.crearBorradorSiNoExiste(cicloId, semana, usuarioId);
        PublicacionFila publicacion = bloquear(cicloId, semana);
        validarBorrador(publicacion);
        repository.bloquearMatriculasActivas(cicloId);

        Map<UUID, AlumnoFila> activos = new HashMap<>();
        for (AlumnoFila alumno : repository.listarAlumnosActivos(cicloId)) {
            activos.put(alumno.estudianteId(), alumno);
        }

        Set<UUID> recibidos = new HashSet<>();
        List<NotaGuardada> notas = new ArrayList<>();

        for (NotaEntrada entrada : entradas) {
            if (entrada == null || entrada.estudianteId() == null) {
                throw new IllegalArgumentException("Cada fila debe identificar a un alumno.");
            }
            if (!recibidos.add(entrada.estudianteId())) {
                throw new IllegalArgumentException("No puedes enviar dos notas para el mismo alumno.");
            }
            AlumnoFila alumno = activos.get(entrada.estudianteId());
            if (alumno == null) {
                throw new IllegalArgumentException(
                        "La lista incluye un alumno que ya no tiene matrícula activa en este ciclo.");
            }
            Integer nota = entrada.nota();
            if (nota != null) {
                if (nota < 0 || nota > 2000) {
                    throw new IllegalArgumentException("La nota debe estar entre 0 y 2000.");
                }
                notas.add(new NotaGuardada(
                        alumno.estudianteId(), alumno.matriculaId(), nota));
            }
        }

        repository.reemplazarNotas(publicacion.id(), notas);
        return construirRespuesta(publicacion);
    }

    @Transactional
    public PublicacionResponse publicar(
            UUID cicloId, int semana, UUID usuarioId) {
        validarSemana(semana);
        repository.bloquearGestionAcademica();
        PublicacionFila publicacion = bloquear(cicloId, semana);
        validarBorrador(publicacion);
        repository.bloquearMatriculasActivas(cicloId);
        repository.eliminarNotasDeMatriculasNoActivas(publicacion.id());

        int alumnosActivos = repository.contarAlumnosActivos(cicloId);
        if (alumnosActivos == 0) {
            throw new IllegalArgumentException(
                    "No se puede publicar porque el ciclo no tiene alumnos con matrícula activa.");
        }

        int faltantes = repository.contarNotasFaltantes(publicacion.id());
        if (faltantes > 0) {
            throw new IllegalArgumentException(
                    "Faltan notas de " + faltantes
                    + " alumno(s). Registra una nota para todos; si no rindieron, ingresa 0.");
        }

        if (!repository.publicar(publicacion.id(), usuarioId)) {
            throw new IllegalStateException(
                    "La publicación cambió mientras se procesaba. Actualiza la pantalla.");
        }
        return construirRespuesta(bloquear(cicloId, semana));
    }

    @Transactional(readOnly = true)
    public NotaPersonalResponse consultarNotaActual(UUID estudianteId) {
        return repository.buscarNotaActual(estudianteId)
                .map(this::mapearNotaPersonal)
                .orElseGet(() -> new NotaPersonalResponse(
                        false, null, null, null, null, null, null));
    }

    @Transactional(readOnly = true)
    public List<PublicacionResumen> historial(UUID cicloId) {
        validarCiclo(cicloId);
        return repository.listarPublicaciones(cicloId).stream()
                .map(this::mapearPublicacionResumen)
                .toList();
    }

    @Transactional(readOnly = true)
    public PublicacionResponse rankingPublicado(UUID cicloId, int semana) {
        validarSemana(semana);
        PublicacionResumenFila resumen = repository
                .buscarPublicacionPublicada(cicloId, semana)
                .orElseThrow(() -> new IllegalArgumentException(
                        "No existe una publicación definitiva para ese ciclo y semana."));
        return new PublicacionResponse(
                resumen.id(), resumen.cicloId(), resumen.cicloNombre(),
                resumen.semana(), "PUBLICADA", resumen.publicadoEn(),
                repository.listarNotas(resumen.id()).stream()
                        .map(alumno -> mapearAlumno(alumno, true))
                        .toList());
    }

    private PublicacionResponse construirRespuesta(PublicacionFila publicacion) {
        List<AlumnoFila> alumnos = repository.listarNotas(publicacion.id());
        return new PublicacionResponse(
                publicacion.id(),
                publicacion.cicloId(),
                repository.buscarNombreCiclo(publicacion.cicloId()),
                publicacion.semana(),
                publicacion.estado(),
                publicacion.publicadoEn(),
                alumnos.stream().map(alumno -> mapearAlumno(alumno, false)).toList());
    }

    private AlumnoNota mapearAlumno(AlumnoFila alumno, boolean incluirPuesto) {
        return new AlumnoNota(
                alumno.estudianteId(), alumno.codigoEstudiante(),
                alumno.nombres(), alumno.apellidos(),
                alumno.nota(), incluirPuesto ? alumno.puesto() : null);
    }

    private NotaPersonalResponse mapearNotaPersonal(NotaPersonalFila nota) {
        return new NotaPersonalResponse(
                true, nota.cicloId(), nota.cicloNombre(), nota.semana(),
                nota.nota(), nota.puesto(), nota.publicadoEn());
    }

    private PublicacionResumen mapearPublicacionResumen(PublicacionResumenFila fila) {
        return new PublicacionResumen(
                fila.cicloId(), fila.cicloNombre(), fila.semana(), fila.publicadoEn());
    }

    private PublicacionFila bloquear(UUID cicloId, int semana) {
        return repository.bloquearPublicacion(cicloId, semana)
                .orElseThrow(() -> new IllegalArgumentException(
                        "No se encontró la publicación solicitada."));
    }

    private void validarCiclo(UUID cicloId) {
        if (cicloId == null || !repository.existeCiclo(cicloId)) {
            throw new IllegalArgumentException("El ciclo seleccionado no existe.");
        }
    }

    private void validarSemana(int semana) {
        if (semana < 1) {
            throw new IllegalArgumentException("La semana debe ser mayor que cero.");
        }
    }

    private void validarBorrador(PublicacionFila publicacion) {
        if (!"BORRADOR".equals(publicacion.estado())) {
            throw new IllegalArgumentException(
                    "La publicación es definitiva y no permite modificaciones.");
        }
    }

    public record NotaEntrada(UUID estudianteId, Integer nota) {}

    public record PublicacionResponse(
            UUID publicacionId, UUID cicloId, String cicloNombre,
            int semana, String estado, java.time.OffsetDateTime publicadoEn,
            List<AlumnoNota> alumnos) {}

    public record AlumnoNota(
            UUID estudianteId, String codigoEstudiante, String nombres,
            String apellidos, Integer nota, Long puesto) {}

    public record NotaPersonalResponse(
            boolean disponible, UUID cicloId, String cicloNombre,
            Integer semana, Integer nota, Long puesto,
            java.time.OffsetDateTime publicadoEn) {}

    public record PublicacionResumen(
            UUID cicloId, String cicloNombre, int semana,
            java.time.OffsetDateTime publicadoEn) {}
}
