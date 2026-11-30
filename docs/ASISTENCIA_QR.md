# Asistencia con QR — estado de implementación

## Flujo
1. Administrador crea cuentas de secretaría y portero desde «Crear cuenta de personal».
2. Secretaría configura el ciclo y el turno, registra al alumno y gestiona su matrícula.
3. El alumno abre «Mi QR y asistencia». El servidor entrega su QR fijo y único; el alumno puede descargarlo para imprimir. Requiere matrícula activa para obtenerlo.
4. Portero selecciona entrada o salida, activa la cámara y escanea el QR.
5. La tabla muestra las marcaciones del día. El alumno consulta su asistencia mensual.

El administrador y el director inicial se crean con los inicializadores existentes. Las cuentas nuevas deben cambiar la contraseña temporal al ingresar.

## Reglas actuales
- Fecha y horarios en America/Lima; el servidor fija la hora, no el dispositivo.
- QR opaco aleatorio de 256 bits, válido 5 minutos. No incluye nombre, DNI ni contraseña.
- Un QR vigente por alumno. Generar otro invalida el anterior. En la BD solo se guarda SHA-256.
- Credencial temporal reutilizable para entrada y salida durante su vigencia; no es un token de un solo uso. No compartir su imagen.
- Una entrada y una salida por matrícula y día. No admite múltiples reingresos el mismo día ni turnos nocturnos que crucen medianoche.
- Entrada: día con horario, ciclo dentro de fechas, matrícula activa y alumno/cuenta/turno habilitados. Desde 60 minutos antes hasta antes de finalizar el turno.
- Tardanza: más de 15 minutos después de la entrada programada. Una tardanza no impide el ingreso.
- Salida: requiere entrada del mismo día. Las lecturas repetidas conservan las horas originales.
- Concurrencia: bloqueo transaccional y unicidad por matrícula/fecha.
- La búsqueda manual por celular, las correcciones/justificaciones de secretaría y la generación automática de faltas siguen pendientes de implementar en este bloque.
- La V23 añade tablas de control de acceso por matrícula/turno. Conserva las tablas antiguas por grupo/sesión sin mezclarlas.

## Publicación
El Dockerfile compila React y lo incluye en Spring Boot. Frontend y API comparten origen, para conservar las cookies de sesión y CSRF. Requiere PostgreSQL persistente y HTTPS en el proveedor.

Variables: DB_URL (formato jdbc:postgresql://...), DB_USERNAME, DB_PASSWORD. El puerto acepta PORT o SERVER_PORT. Configurar secretos únicamente en el proveedor. Nunca guardar credenciales ni respaldos con datos personales en Git.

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
- Incluye doble lectura simultánea, expiración, renovación, salida sin entrada, matrícula cancelada, horario inexistente, ciclo fuera de fechas y acceso por roles.
- Frontend: compilación de producción y lint sin errores ni advertencias.
- Dockerfile preparado; imagen y despliegue remoto aún no verificados.

Prueba de interfaz con respuestas API controladas: QR visible, lectura mediante stream de cámara sintético, envío del token correcto, actualización de tabla y liberación de cámara. No equivale a una prueba física ni a una prueba integrada en producción. Vista móvil revisada a 390 px.


## Actualización de QR fijo (30/11/2026)

- La rama `feature/asistencia-qr` incorpora el formato AC2, estable por estudiante y sin vencimiento.
- La migración V29 permite guardar credenciales fijas sin fecha de expiración; no modifica migraciones anteriores.
- El servicio conserva la huella SHA-256 y valida matrícula, ciclo, turno y deuda al registrar una marcación.
- El panel del alumno carga el QR al entrar y permite descargarlo; ya no muestra un botón para regenerarlo.
- Las pruebas de integración fueron actualizadas para comprobar estabilidad, ausencia de vencimiento y almacenamiento mediante hash. Deben ejecutarse contra una base exclusiva de pruebas antes de dar el bloque por validado.
