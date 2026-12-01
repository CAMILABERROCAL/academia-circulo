# Academia Círculo

**Estado de la continuación (1/12/2026):** consultar [entrega a otra IA](docs/ENTREGA_A_OTRA_IA.md) para funciones implementadas, pruebas y pendientes actuales, y [publicación manual](docs/PUBLICACION.md). Los apartados antiguos siguientes describen hitos previos y no deben usarse como inventario de pendientes.

Sistema académico en desarrollo. Esta rama amplía la base del Avance 3 con cuentas, matrículas, pagos y asistencia. El estado detallado está en [docs/ALCANCE_ACORDADO.md](docs/ALCANCE_ACORDADO.md).

## Estructura

- `backend/`: API Java con Spring Boot, Spring Security y migraciones Flyway.
- `frontend/`: interfaz React con TypeScript y Vite.
- `backend/src/main/resources/db/migration/`: scripts versionados de PostgreSQL.

## Requisitos

Java 25, PostgreSQL 17 y Node.js compatible con las dependencias del frontend. El backend incluye Maven Wrapper.

## Ejecución local en Windows

Crear una base PostgreSQL vacía llamada `academia_circulo_v3`. En una terminal PowerShell, dentro de `backend`, configurar:

```powershell
$env:DB_URL = 'jdbc:postgresql://localhost:5432/academia_circulo_v3'
$env:DB_USERNAME = 'postgres'
$clave = Read-Host 'Contraseña de PostgreSQL' -AsSecureString
$env:DB_PASSWORD = [System.Net.NetworkCredential]::new('', $clave).Password
Remove-Variable clave
.\mvnw.cmd spring-boot:run
```

Flyway aplica las migraciones pendientes al iniciar. Las credenciales deben configurarse localmente, sin incluirlas en Git.

En otra terminal, dentro de `frontend`:

```powershell
npm.cmd install
npm.cmd run dev
```

Abrir `http://localhost:5173`. El ZIP usa el puerto **8080** para el backend y el proxy de Vite. Si se cambia a 8081, también debe ajustarse el destino del proxy en `frontend/vite.config.ts`.

## Alcance del avance

Incluye autenticación, roles y permisos, registro y consulta de alumnos y apoderados, vinculación, ciclos, turnos, horarios y matrículas. La rama de asistencia añade QR temporal del alumno, cámara y panel del portero, entrada/salida por matrícula y creación de cuentas de personal desde administración. Consulta `docs/ASISTENCIA_QR.md` para reglas y pruebas. Mensualidades, becas, cobros, constancia PDF y Excel financiero están implementados. Notas, ranking y asistencia definitiva siguen pendientes. La publicación y la prueba con cámara física siguen pendientes.

Spring Security y Logback están presentes. Apache POI genera el Excel financiero y Apache PDFBox genera constancias internas de pago.

## Cuentas de prueba locales

Ver [docs/CUENTAS_DEMO.md](docs/CUENTAS_DEMO.md). El inicializador está desactivado por defecto y requiere contraseñas proporcionadas localmente; no incluye claves fijas en Git.

El repositorio contiene código y migraciones, no los registros de PostgreSQL de otra computadora. Compartir datos existentes requiere una copia y restauración separada de la base de datos.

## Preparación para publicación gratuita

El Dockerfile de la raíz empaqueta frontend y backend en un mismo servicio. Se prevé Render Free para la aplicación y Neon Free para PostgreSQL. Aún no existe una URL de esta versión publicada.

- Configurar `DB_URL`, `DB_USERNAME`, `DB_PASSWORD` en el proveedor. `DB_URL` debe usar formato JDBC; para Neon añadir `sslmode=require`.
- Usar conexión directa de PostgreSQL para las migraciones iniciales.
- Configurar `DB_POOL_MAX_SIZE=3` y `DB_POOL_MIN_IDLE=0` para una demostración pequeña.
- El puerto lo proporciona `PORT`; también se admite `SERVER_PORT` para desarrollo.
- Configurar el inicializador de administrador solo para el primer arranque y desactivarlo después. Director ya no es un perfil del sistema. No guardar sus claves en Git.
- Activar HTTPS; la cámara desde un celular necesita un contexto seguro.
- Render Free puede suspender el servicio tras 15 minutos inactivo y tardar al reactivarlo. Abrir y comprobar la web antes de exponer.

Límites y precios consultados el 28/11/2026: https://render.com/docs/free y https://neon.com/pricing. Son servicios gratuitos sujetos a cuotas, adecuados aquí para la demostración académica.
