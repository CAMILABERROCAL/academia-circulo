# Publicación de Academia Círculo

Preparación técnica disponible; la URL pública y la prueba de cámara física requieren completar el despliegue en las cuentas de la propietaria.

## 1. Base de datos

Crear un proyecto PostgreSQL 17 en Neon con el plan gratuito y una base vacía para Academia Círculo. Elegir conexión directa para Flyway.

Configurar en Render, como variables privadas:

- `DB_URL`: `jdbc:postgresql://HOST_REAL/BASE_REAL?sslmode=require` (sin usuario ni contraseña en la URL).
- `DB_USERNAME`: usuario mostrado en la conexión de Neon.
- `DB_PASSWORD`: contraseña de Neon.

No usar localhost para la base publicada ni enviar contraseñas por GitHub. Los datos de la laptop no se copian con el repositorio: si se quieren conservar, respaldar y restaurar explícitamente antes de ejecutar nuevas migraciones.

## 2. Servicio web

En Render crear un Blueprint conectado a `CAMILABERROCAL/academia-circulo`, rama `main`, archivo `render.yaml`. Revisar que el servicio diga Free antes de crearlo. El Dockerfile empaqueta React y Java en un mismo servicio, sin necesidad de configurar dos dominios.

El archivo solicita las tres variables privadas de PostgreSQL. El puerto lo proporciona Render. Ruta de salud: `/actuator/health`. Esperar a que termine el build y el servicio muestre Live; conservar la URL HTTPS asignada.

## 3. Primera cuenta real

Antes del primer inicio se pueden añadir estas variables privadas al servicio:

- `BOOTSTRAP_ADMIN_ENABLED=true`
- `BOOTSTRAP_ADMIN_USERNAME`: nombre de usuario interno elegido.
- `BOOTSTRAP_ADMIN_EMAIL`: correo de acceso del administrador.
- `BOOTSTRAP_ADMIN_PASSWORD`: clave de 12–64 caracteres; no exceder 72 bytes UTF-8.
- `BOOTSTRAP_ADMIN_NAMES`: nombres.
- `BOOTSTRAP_ADMIN_SURNAMES`: apellidos.

Después de crear la cuenta, desactivar `BOOTSTRAP_ADMIN_ENABLED` y eliminar las demás variables de arranque. No activar las cuentas demo locales en la nube. La administradora crea secretaría y portería; secretaría registra alumnos y apoderados.

## 4. Verificación de entrega

1. Abrir la URL HTTPS en incógnito; ingresar por cada perfil con sus propias credenciales.
2. Crear un ciclo tipificado: el sistema precarga cursos y el turno regular si el ciclo no tiene turnos.
3. Matricular alumno y comprobar beca, mensualidad, horario y QR descargable.
4. Abrir portería en un celular, permitir cámara trasera y escanear el QR desde otra pantalla o papel. Comprobar una entrada y salida definitiva; repetir el escaneo no debe duplicar registros.
5. Registrar pago y comprobar constancia/consulta familiar. Probar con datos de prueba una deuda fuera de tolerancia y su regularización.
6. Publicar notas completas y comprobar puesto personal, empates y Excel sin ranking para secretaría.
7. Justificar una tardanza, descargar el adjunto desde secretaría y comprobar que otra cuenta de alumno no puede consultarlo.
8. Descargar reportes mensuales desde administración y guardar evidencias reales para la exposición.

Los adjuntos (hasta 5 MB cada uno) se guardan en PostgreSQL y están protegidos por sesión y pertenencia. Forman parte del respaldo de la base; no se escriben al disco temporal del servidor. Vigilar la cuota de almacenamiento del plan gratuito.

## Compatibilidad de ramas

Esta entrega continúa V1–V34 de `feature/asistencia-qr`, seguida de V35–V37. Integra la función de solicitudes y adjuntos de `feature/asistencia-definitiva` sobre `asistencias_acceso`, conservando el flujo de aprobación de secretaría.

No combina las dos migraciones V29: aquella rama alternativa utiliza otro V29 y tablas de asistencia por clase. Si esa versión ya se ejecutó en una base, respaldarla e inspeccionar `flyway_schema_history` antes de cambiar de rama. No ejecutar `repair`, borrar historial ni eliminar la base para ocultar la diferencia. Para una demostración nueva puede utilizarse otra base vacía, conservando la anterior.

Si V36 detecta dos asistencias del mismo alumno y fecha en matrículas distintas, requiere revisar esos duplicados históricos; la migración no elimina evidencia automáticamente.

Fuentes de configuración: https://render.com/docs/blueprint-spec y https://neon.com/docs/connect/connect-from-any-app (consultadas el 1/12/2026).
