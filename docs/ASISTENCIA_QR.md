# Asistencia con QR — implementación inicial

## Flujo
1. Administrador crea cuentas de secretaría y portero desde «Crear cuenta de personal».
2. Director configura ciclo y turno con horarios. Secretaría registra y matricula al alumno.
3. Alumno abre «Mi QR y asistencia» y genera un QR. Requiere matrícula activa.
4. Portero selecciona entrada o salida, activa la cámara y escanea.
5. La tabla muestra las marcaciones del día. El alumno consulta sus propios registros.

El administrador y el director inicial se crean con los inicializadores existentes. Las cuentas nuevas deben cambiar la contraseña temporal al ingresar.

## Reglas actuales
- Fecha y horarios en America/Lima; el servidor fija la hora, no el dispositivo.
- QR opaco permanente derivado mediante HMAC-SHA256 de la identidad interna del alumno y una clave secreta del servidor. No incluye nombre, DNI ni contraseña.
- El mismo QR se devuelve en cada consulta, incluso tras cerrar sesión o renovar matrícula. En la BD solo se guarda SHA-256; el secreto nunca se almacena en Git.
- Credencial temporal reutilizable para entrada y salida durante su vigencia; no es un token de un solo uso. No compartir su imagen.
- Una entrada y una salida por matrícula y día. No admite múltiples reingresos el mismo día ni turnos nocturnos que crucen medianoche.
- Entrada: día con horario, ciclo dentro de fechas, matrícula activa y alumno/cuenta/turno habilitados. Desde 60 minutos antes hasta antes de finalizar el turno.
- Tardanza: más de 10 minutos después de la entrada programada. Estos márgenes deben validarse con la academia.
- Salida: requiere entrada del mismo día. Las lecturas repetidas conservan las horas originales.
- Concurrencia: bloqueo transaccional y unicidad por matrícula/fecha.
- No se generan ausencias automáticamente ni se registran justificaciones en este bloque.
- La V23 añade tablas de control de acceso por matrícula/turno. Conserva las tablas antiguas por grupo/sesión sin mezclarlas.

## Publicación
El Dockerfile compila React y lo incluye en Spring Boot. Frontend y API comparten origen, para conservar las cookies de sesión y CSRF. Requiere PostgreSQL persistente y HTTPS en el proveedor.

Variables: DB_URL (formato jdbc:postgresql://...), DB_USERNAME, DB_PASSWORD y QR_SECRET (secreto aleatorio de al menos 32 bytes, persistente entre reinicios y común a todas las instancias). Si se cambia, se invalidan todos los QR y deben regenerarse/reasignarse. El puerto acepta PORT o SERVER_PORT. Configurar secretos únicamente en el proveedor. Nunca guardar credenciales ni respaldos con datos personales en Git.

La imagen ejecuta como usuario sin privilegios. La compilación Docker omite pruebas porque necesitan PostgreSQL: ejecutar las pruebas por separado antes de publicar.

## Validación
Con Java 25 y una BD **exclusiva para pruebas** vacía:
- Configurar DB_URL, DB_USERNAME y DB_PASSWORD apuntando a esa BD.
- Ejecutar `./mvnw test` desde backend, o `mvnw.cmd test` en Windows.
- Frontend: `npm ci`, `npm run build`, `npm run lint`.

Las pruebas de integración crean y eliminan sus propios registros. No deben apuntar a la base de producción.

Prueba física pendiente: dos dispositivos, uno con QR del alumno y otro con cámara/usuario portero; verificar permisos, iluminación, entrada, salida y lectura repetida. Usar HTTPS al probar desde otro dispositivo: una IP de red servida por HTTP no equivale a localhost.

## Verificación realizada el 28/11/2026

- Java 25: compilación correcta.
- PostgreSQL 17.6 vacío: 23 migraciones aplicadas.
- Maven: 11 pruebas aprobadas (10 de asistencia y seguridad + 1 de arranque).
- Incluye doble lectura simultánea, QR permanente, salida sin entrada, matrícula cancelada, horario inexistente, ciclo fuera de fechas y acceso por roles.
- Frontend: compilación de producción y lint sin errores ni advertencias.
- Dockerfile preparado; imagen y despliegue remoto aún no verificados.

Prueba de interfaz con respuestas API controladas: QR visible, lectura mediante stream de cámara sintético, envío del token correcto, actualización de tabla y liberación de cámara. No equivale a una prueba física ni a una prueba integrada en producción. Vista móvil revisada a 390 px.
