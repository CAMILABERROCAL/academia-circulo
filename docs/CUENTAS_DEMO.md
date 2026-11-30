# Cuentas de prueba locales

El inicializador está desactivado por defecto. La migración V28 no crea cuentas: solo registra su procedencia.

Para activarlo una vez, configurar en la terminal del backend `APP_DEMO_ENABLED=true` y tres variables: `DEMO_ADMIN_PASSWORD`, `DEMO_SECRETARIA_PASSWORD`, `DEMO_ALUMNO_PASSWORD` (12–64 caracteres, máximo 72 bytes). Iniciar con Maven como de costumbre. Solo admite conexiones PostgreSQL de localhost/127.0.0.1/::1 y no acepta destinos remotos. No publicar estas cuentas ni sus claves.

| Perfil | Opción de acceso | Identificador |
|---|---|---|
| Administrador | Personal | admin.demo@example.test |
| Secretaría | Personal | secretaria.demo@example.test |
| Alumno | Alumno | 900112233 |

Cada cuenta debe cambiar su contraseña en el primer ingreso. Se crea una matrícula de prueba local activa durante tres meses, horario de lunes a viernes de 08:00 a 20:00, y su mensualidad. Son datos demostrativos, no los horarios definitivos de la academia. El alumno no tiene apoderado.

Después del mensaje de creación, detener el servidor, retirar las cuatro variables demo y reiniciar normalmente. Repetir el inicializador no modifica contraseñas ni duplica registros. Si un correo, celular o código ya está usado por otros registros, la transacción falla sin modificar las cuentas existentes. Los registros demo permanecen en la BD y se incluyen en los indicadores; no son para una BD productiva.

No borrar la base existente para usar esta función. Conservar el cambio local de puerto en `frontend/vite.config.ts` al actualizar Git.
