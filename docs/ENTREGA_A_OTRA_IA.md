# Continuación del trabajo — 1 de diciembre de 2026

## Base de trabajo

Usar `feature/cierre-entrega`, basada en `feature/asistencia-qr` (149698e). No empezar desde main ni fusionar directamente `feature/asistencia-definitiva`: esa rama tiene otra V29. Se integraron sus solicitudes/adjuntos sobre la asistencia diaria unificada mediante V37. No se migraron registros de aquella rama alternativa.

## Implementado en esta entrega

- V35: plantillas exactas de cursos ANUAL/SEMESTRAL/ESCOLAR, copia por ciclo, turno regular automático cuando no existen turnos; clasificación de ciclos históricos desde secretaría y cambios excepcionales de bloques con motivo/auditoría.
- Horarios de cursos visibles en matrícula del alumno/apoderado, ficha de secretaría y consulta de administración. Los horarios de acceso existentes se conservan.
- V36: unicidad por alumno/fecha, también al cambiar matrícula dentro del día; la salida continúa el registro original.
- Secretaría puede mostrar y descargar el QR fijo desde la ficha.
- Administración: asistencia mensual de solo lectura, Excel de asistencia y matrículas, resumen mensual de estados de asistencia y publicaciones académicas.
- V37: solicitudes del alumno para falta/tardanza del mes actual, adjuntos opcionales PDF/JPG/PNG/WEBP hasta 5 MB, revisión definitiva por secretaría y descarga privada. La aprobación actualiza la asistencia diaria con auditoría. Adjuntos persistidos en PostgreSQL.
- Publicación de notas y movimientos de matrícula serializados para evitar cambios simultáneos de participantes.
- Scripts INICIAR_BACKEND.ps1 / INICIAR_FRONTEND.ps1 (8082 por defecto). Proxy configurable sin editar el código.
- render.yaml y docs/PUBLICACION.md preparados; la propietaria hará la publicación manualmente.

## Validación realizada

- 48 pruebas backend aprobadas, cero fallos/errores, Java 25 y PostgreSQL 17.6. Incluyen notas incompletas, cero explícito, publicación definitiva, empates, conservación de ranking tras retiro, dos publicaciones concurrentes, Excel, permisos, horarios y auditoría, asistencia al cambiar matrícula, adjuntos privados y aprobación no repetible.
- Frontend: TypeScript y build aprobados. Lint sin errores; quedan cinco advertencias de set-state-in-effect en componentes existentes.
- Chromium con API simulada: administrador sin botones de edición de asistencia, enlaces de Excel, cambio de bloque por secretaría, tabla semanal y enlace de adjunto. No confundir estas comprobaciones con evidencia de producción.
- No se completó la prueba del JAR empaquetado: faltó descargar maven-jar-plugin 3.5.1 y el proxy de esta ejecución rechazó la conexión. No se detectó un error de compilación; repetir `mvn verify` y Docker build en entorno con acceso a Maven Central.
- No desplegado. Cámara física, reinicio del servicio publicado y flujos con datos reales pendientes.

## Pendientes de implementación o integración

1. Secretaría: permitir editar excepcionalmente horas de entrada/salida de un turno existente, con motivo, responsable y fecha. El editor nuevo cambia asignaturas y bloques; NO modifica `horarios_turno`. Validar coherencia y conservar registros históricos existentes.
2. Secretaría: completar correcciones de asistencia cuando falta una entrada/salida o su hora es incorrecta. Hoy puede corregir PUNTUAL/TARDANZA y justificar, pero no reparar las horas. Debe preservar valores originales, motivo, autor, hora Lima y no permitir salida anterior a entrada ni más de un registro diario.
3. Administración: completar consulta de alumnos/ficha/matrícula/apoderado de solo lectura si se mantiene el requisito de consultar toda la gestión. Hoy tiene indicadores, finanzas, ciclos/horarios, asistencia y ranking, pero no un listado general con ficha equivalente a secretaría. Crear DTO de consulta sin secretos; nunca reutilizar permisos de escritura.
4. Consultar/revisar detalle de auditoría desde secretaría: se guardan los cambios, pero no existe una vista completa que muestre el historial de correcciones de asistencia y cambios de horario. Reutilizar tablas existentes.
5. Validar migración desde la base real de la laptop. No borrar/editar V1–V37 aplicadas. Si se aplicó V29 de la rama alternativa, respaldar y planificar migración explícita; no usar repair para ocultar diferencias. V36 rechaza duplicados históricos en vez de borrarlos.
6. Completar pruebas HTTP de las rutas nuevas: upload multipart y tamaño, CSRF, autorización de descarga, apoderado ajeno, horarios/ficha reales y flujo completo de secretaría. Hay pruebas de servicio y algunas HTTP; no declarar cobertura completa.
7. Construir y probar el paquete Docker con frontend y backend juntos. Comprobar salud, recursos estáticos, cookies, CORS y conexión TLS a la base externa. No desplegar automáticamente: la usuaria lo hará.
8. Después de publicación manual: validar cámara trasera real por HTTPS, permisos denegados, reintento, QR impreso, duplicados, búsqueda por celular, deuda y salida. No afirmar que el hardware funciona solo por pasar el build.
9. Actualizar README/documentos de alcance que conservan estados históricos desactualizados, Word y PPT a partir de archivos vigentes. No inventar capturas ni resultados.

## Reglas que deben conservarse

Roles: ADMIN, SECRETARIA, ESTUDIANTE, APODERADO, PORTERO. Sin DIRECTOR ni COORDINADOR nuevos. Apoderado con cuenta propia y vínculo opcional para adultos.
Alumno ingresa con celular único; los demás con correo. Administración consulta y exporta datos operativos; secretaría los gestiona.
Mensualidad base S/300 editable, sin matrícula, becas 25/50%, vencimiento fin de mes más cinco días, pago completo por efectivo/transferencia/Yape/Plin, sin devolución. Con apoderado el saldo lo ve este; sin apoderado lo ve el alumno.
QR fijo; una entrada y una salida definitiva; no marcar almuerzo; tolerancia 15 minutos; tardanza permite entrada. Deuda bloquea nueva entrada/portal según reglas existentes pero nunca la salida.
Nota general semanal 0–2000, todos deben tener nota antes de publicar; cero explícito; publicación definitiva. Ranking del mismo ciclo con empates; alumno/apoderado solo propio; secretaría no ve puestos. Historial conservado. Excel notas secretaría sin puestos y administrador con ranking.
La usuaria solicita trabajar solo lo necesario y publicar manualmente en Render. No rehacer módulos completos ni cambiar arquitectura, roles o reglas sin necesidad.
