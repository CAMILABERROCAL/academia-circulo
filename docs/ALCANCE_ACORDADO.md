# Academia Círculo — alcance acordado el 28/11/2026

Este documento describe requisitos, no una declaración de funcionalidad terminada.
Prevalece sobre las reglas anteriores de QR temporal, director y acceso por celular más código.
Entrega prevista: 2/12/2026. Alojamiento exclusivamente gratuito.

## Acceso y actores

- Alumno: celular peruano único y contraseña, sin código adicional. Secretaría puede actualizar el número sin cambiar cuenta, QR o historial.
- Administrador, secretaría, portero y apoderado: correo y contraseña.
- Contraseña temporal generada al registrar alumno, cambio obligatorio al primer ingreso. Secretaría restablece claves de alumnos/apoderados.
- Administrador crea/desactiva cuentas de secretaría y portero. Para datos operativos consulta y exporta; no registra pagos, notas ni horarios.
- Eliminar director del funcionamiento y trasladar gestión académica a secretaría conservando datos anteriores.
- Apoderado con cuenta propia, opcional para alumnos adultos. Puede tener varios hijos y seleccionar cuál consultar; jamás consultar alumnos ajenos.

## Matrícula y horarios

- Una matrícula activa por alumno. Opciones anual, semestral y escolar.
- Secretaría cambia de ciclo conservando pago del mes y porcentaje/motivo de beca; sin segundo cobro.
- Al finalizar: secretaría elige Continúa (selecciona nuevo ciclo) o Se retira. No retirar automáticamente.
- Retiro detiene cargos futuros, conserva deudas e historial. Retorno con misma cuenta y QR.
- Horarios precargados de lunes a viernes según las tablas proporcionadas. Anual/semestral 08–13 y 16–20, receso 13–16. Escolar 16–20. Examen general viernes 18–20.
- Cambios excepcionales de horario por secretaría. Calendario de feriados fuera de esta versión.

## Mensualidades y pagos

- Sin cobro por matrícula. Tarifa mensual inicial S/300, editable sin reescribir meses anteriores.
- Media beca 50%, cuarto de beca 25%. Por economía dura el ciclo; por rendimiento secretaría decide cada mensualidad. Beca se mantiene al cambiar de ciclo.
- Primera mensualidad proporcional: ajuste manual de secretaría con motivo, según días restantes. No pagos parciales.
- Vence fin de mes, tolerancia hasta día 5 del siguiente; mora desde día 6.
- Tabla de alumnos con acción Registrar pago. Efectivo, transferencia bancaria, Yape o Plin. No exigir número de operación bancario.
- Constancia interna PDF con identificador generado, alumno, período, monto, medio, fecha y responsable; no comprobante tributario.
- No devoluciones ni traslado de pagos entre alumnos. Corrección/anulación de registro erróneo con motivo y trazabilidad.
- Secretaría y administrador ven historial completo. Familia solo monto total pendiente: apoderado si existe; alumno si no tiene apoderado. Sin historial, PDF ni pago online en esos portales.
- Mora bloquea registro de entrada y restringe portal del alumno a aviso/regularización. Portero muestra Pago pendiente: acudir a secretaría, no Alumno no encontrado. Desbloqueo al regularizar. Apoderado conserva acceso.

## Asistencia

- QR fijo único, se conserva al renovar matrícula, imprimible por alumno y secretaría. Sin regeneración en panel.
- Portero usa cámara trasera del celular; no foto del alumno. Alternativa búsqueda por celular, con las mismas validaciones y trazabilidad de marcación manual.
- Una entrada inicial y una salida definitiva por día. No escanear almuerzo. Salida anticipada definitiva permitida.
- Tolerancia 15 minutos; tardanza no impide ingreso. Si llega solo por la tarde en anual/semestral, entrada tardía.
- Sin entrada al cierre del día programado: falta. Entrada sin salida: conservar entrada, salida vacía.
- Secretaría corrige/justifica faltas y tardanzas, conservando original, motivo, autor y fecha. Justificación visible para alumno/apoderado.
- Alumno y apoderado solo ven asistencia del mes actual. Historial conservado. Solo administrador exporta asistencia Excel.

## Notas y ranking

- Una nota general semanal 0–2000, sin notas por curso.
- Secretaría ingresa en tabla, primero borrador. Exigir nota de TODOS antes de publicar; ausencia al examen = cero explícito, pendiente no equivale a cero.
- Publicación conjunta por ciclo, definitiva sin edición posterior. Siguiente semana nuevo borrador, no reutilizar notas anteriores.
- Ranking por ciclo, empates comparten puesto. Cambios de ciclo aplican desde próxima publicación, sin alterar ranking publicado.
- Alumno/apoderado ven solo nota y puesto propios actuales. Secretaría no ve ranking. Administrador ve ranking completo e historial.
- Conservar notas y ranking históricos para administrador aunque el portal muestre la semana vigente.
- Excel de notas para secretaría sin puestos; administrador con ranking.

## Reportes y despliegue

- Dashboard administrador: alumnos, matrículas, ingresos por medio, deudas, asistencia y ranking. Gráficos y filtros mensuales/año. No borrar historia al cambiar mes.
- Reportes Excel de pagos, deudas, matrícula y asistencia solo administrador; notas también secretaría. Apache POI.
- Render para web/backend y Neon para PostgreSQL: propuesta gratuita, aún no desplegada. HTTPS y pruebas de cámara física pendientes.

## Plan de entrega y estado

1. Acceso: ajuste celular/correo implementado en rama; validación registrada en el commit correspondiente. Unicidad de celulares y gestión de cuentas implementadas en el tercer bloque.
2. Roles y matrícula: trasladar director a secretaría, altas/bajas personal, restablecer claves, cambiar/renovar/retirar matrícula.
3. Pagos: mensualidades, becas, cobros, restricciones, constancia PDF.
4. Asistencia: adaptar implementación inicial de QR temporal a fijo; 15 minutos, permisos, deuda, marcación manual, justificaciones y consulta mensual.
5. Notas y ranking: publicación, historial y exportación.
6. Dashboard/exportaciones, pruebas integradas de todos los perfiles, despliegue y cámara física.
7. Actualizar Word y PPT únicamente con comportamiento implementado y evidencias reales.

La base original tiene autenticación, ficha de alumno, vínculos de apoderados, ciclos/turnos/horarios y registro/consulta de matrícula. La rama de asistencia añade escáner y marcación básica, pero aún usa reglas anteriores. Tener tablas de pagos/notas no equivale a tener esos módulos implementados.

## Validación del primer bloque: acceso (28/11/2026)

- Backend: 16 pruebas aprobadas, cero errores, con Java 25 y PostgreSQL 17.6; incluye 5 casos nuevos de acceso y los casos previos de asistencia.
- Verificado por HTTP: alumno sin código adicional, prefijo +51, rechazo de correo/usuario para alumno, acceso por correo de los otros cuatro roles, rechazo de celular para esos roles, contraseña incorrecta y rechazo de celulares duplicados antiguos.
- Frontend: `npm run build` y `npm run lint` aprobados.
- Este bloque no migra cuentas existentes sin correo ni resuelve celulares duplicados; esos datos requieren regularización. No elimina los datos existentes ni altera V1–V23.
- No desplegado, no comprobado aún en celular físico.

## Segundo bloque: permisos académicos y movimientos de matrícula

- Secretaría crea ciclos, turnos y horarios desde su panel. Administrador conserva consulta de ciclos y creación de personal.
- Retirados panel, endpoints y arranque automático de director. El código de rol histórico sigue disponible para leer datos antiguos; no se convierten esas cuentas automáticamente en administradores.
- Gestión de matrícula: cambio, continuidad en otro ciclo y retiro, con motivo, responsable e historial visible. Cada cambio crea una nueva matrícula enlazada a la anterior, no reescribe la historia académica.
- Retorno al mismo ciclo tras retiro permitido. Índice único garantiza una sola matrícula activa. Bloqueo por estudiante y comprobación de matrícula anterior evitan aplicar dos movimientos sobre una pantalla desactualizada.
- Migración V24 nueva, sin modificar V1–V23. Si existen matrículas activas duplicadas previas, la migración falla sin borrarlas: requiere revisar esos registros.
- Pruebas backend: 21 aprobadas con PostgreSQL, incluyendo retiro y retorno, cambio/continuidad, rechazo de solicitudes desactualizadas, rollback ante destino inválido y restricción del administrador.
- Frontend: build y lint aprobados. Prueba de interfaz en Chromium con API simulada: apertura de gestión, motivo obligatorio y paso a selección del nuevo ciclo. Esta prueba no se presenta como evidencia de datos reales.
- Pendiente: unir estos movimientos al módulo financiero para conservar becas/pago mensual y detener cargos tras retiro; ese módulo aún no está implementado. También quedan gestión de cuentas, claves, horarios precargados completos y módulos siguientes.

## Tercer bloque: cuentas y recuperación de acceso

- Administrador consulta/busca hasta 100 coincidencias de personal, crea exclusivamente secretarias/porteros con correo obligatorio y activa/desactiva esas cuentas. No puede usar esta operación sobre alumnos, administradores o cuentas de roles mezclados.
- Cambios de estado conservan datos y cierran sesiones existentes. Cuenta inactiva no puede iniciar sesión.
- Secretaría restablece claves desde ficha de alumno y listado de apoderados. Clave aleatoria temporal de 24 caracteres, guardada como hash BCrypt, respuesta no-store, cambio obligatorio y cierre de sesiones anteriores. Auditoría sin contraseñas.
- V25 garantiza celular único entre alumnos, normalizando prefijo +51; funciona en altas, cambios y asignaciones de rol. No impide que apoderado/personal comparta el número. Duplicados anteriores requieren regularización antes de migrar, no se borran automáticamente.
- 25 pruebas backend aprobadas con PostgreSQL 17.6, incluida invalidación real de sesiones, restricción por rol, restablecimiento de alumno/apoderado y unicidad en base de datos. Frontend build/lint aprobados; flujo de activación revisado en navegador con API simulada.
- Pendiente: módulos de pagos/becas, asistencia definitiva, notas/ranking, reportes y publicación.


## Cuarto bloque: clave inicial automática del alumno

- Registro genera una clave aleatoria de 24 caracteres en el servidor y guarda únicamente su hash BCrypt. Secretaría recibe la clave al confirmar el alta; consultas posteriores de la ficha no la exponen.
- Formulario ya no solicita una clave manual. El alumno debe cambiar la contraseña al ingresar; si secretaría cierra la confirmación antes de entregarla, puede restablecerla desde la ficha.
- Respuesta de alta con Cache-Control no-store. Respuesta nueva: ficha y passwordTemporal; frontend y backend deben actualizarse juntos.
- 26 pruebas backend aprobadas con PostgreSQL 17.6 y Java 25, incluyendo alta por HTTP, verificación del hash, ingreso con clave generada, cambio obligatorio y ausencia de clave en consultas de ficha.
- Frontend build/lint aprobados; flujo de alta y entrega de clave revisado en Chromium con API simulada. Sin despliegue ni pruebas en cámara física todavía.


## Quinto bloque: mensualidades, becas, cobros y acceso por deuda (28/11/2026)

- V26 extiende planes, cuotas y pagos originales; V27 conserva los datos del alumno/responsable al emitir cada constancia. Las migraciones previas permanecen intactas.
- Emisión al matricular y tarea horaria de recuperación de meses desde la activación financiera. Secretaría puede verificar/generar un mes manualmente. No se inventan deudas de meses anteriores a la activación. El retiro detiene cargos posteriores, sin borrar los anteriores.
- Una cuota por alumno y mes, incluso con cambio/continuidad de matrícula. Tarifa inicial S/300, nuevas tarifas solo para meses futuros. Sin cobro de matrícula ni pagos parciales.
- Beca en la matrícula: económica 25/50 % persistente; rendimiento 25/50 % para el primer mes del ciclo, reajustable por mensualidad. Cambio de ciclo conserva condiciones. Ajuste proporcional del primer mes con motivo, sin superar el importe descontado.
- Secretaría registra efectivo, transferencia, Yape o Plin desde una tabla; sin número externo de operación. Bloqueos transaccionales y versión de cuota impiden cobros duplicados o solicitudes sobre montos desactualizados.
- Anulación de registro incorrecto con motivo, responsable e historial; no devolución de dinero. Se conservan los pagos anulados y sus constancias.
- PDF interno con código de pago, alumno, mensualidad, importe, medio, hora Lima y responsable; muestra estado actual, incluido ANULADO. No es comprobante tributario. Usa Apache PDFBox 3.0.8.
- Excel financiero solo administrador, con hojas de mensualidades y cobros por fecha efectiva de recepción. Apache POI 6.0.0. Celdas de texto sin fórmulas procedentes de entradas de usuarios.
- Dashboard administrador: ingresos por mes/año y medio, alumnos activos, matrículas y deuda actual; conserva consulta histórica. Asistencia y ranking aún pendientes en este dashboard.
- Cinco días calendario de tolerancia; desde el sexto se bloquean las APIs académicas del alumno y una nueva entrada. La salida física no se bloquea por deuda. El registro de pago habilita el acceso; la pantalla revisa cada 30 segundos y permite actualización manual.
- Alumno sin apoderado consulta solo saldo pendiente; con apoderado se oculta el importe al alumno y se muestra exclusivamente al apoderado vinculado. Un apoderado ajeno recibe 404. El apoderado conserva acceso aunque exista deuda.
- Tolerancia de tardanza ajustada a 15 minutos. QR aún temporal: pendiente conversión a credencial fija, descarga, búsqueda manual, faltas automáticas, justificaciones y reportes de asistencia.
- Validación: 36 pruebas backend aprobadas con Java 25/PostgreSQL 17.6, incluyendo concurrencia de cobro, becas, anulaciones, conservación al cambiar matrícula, lectura real de PDF/Excel, permisos, saldo vinculado y desbloqueo después de pago. Frontend build/lint; interfaz revisada con API simulada, no evidencia de producción.
- Pendientes principales: asistencia definitiva, horarios precargados, notas/ranking/publicación semanal y sus exportaciones, despliegue gratuito, cámara física y pruebas integradas finales. No está publicado ni instalado automáticamente en la laptop.


## Sexto bloque: notas semanales y ranking (implementación inicial en rama)

- V33 agrega publicaciones semanales por ciclo y notas generales por alumno; no modifica migraciones anteriores.
- Secretaría dispone de captura por ciclo/semana en borrador. El valor vacío representa pendiente; 0 es una nota válida y explícita.
- La publicación valida que todos los alumnos con matrícula activa en ese ciclo tengan una nota. Si no rindieron, secretaría registra 0. La operación es transaccional y la publicación pasa a estado definitivo, sin endpoint de edición posterior.
- Las matrículas activas del ciclo se bloquean durante el guardado/publicación para evitar cambios concurrentes sobre los registros que forman parte de esa operación.
- El ranking se calcula sobre las notas publicadas con función RANK; los empates comparten puesto y la siguiente posición conserva el salto correspondiente.
- Alumno y apoderado consultan únicamente la última nota y el puesto propios. La consulta de apoderado valida el vínculo del alumno. Secretaría no recibe posiciones en la consulta de borrador.
- Administrador dispone de historial de publicaciones y consulta del ranking completo por ciclo/semana desde su panel.
- Estado de validación: código y migración añadidos a la rama; todavía no se han ejecutado pruebas backend, migraciones en PostgreSQL, build ni lint para este bloque. No se debe considerar listo para producción.
- Pendiente: pruebas de integración y concurrencia, validar el flujo completo con PostgreSQL e integrar el ranking al dashboard. La descarga Excel está implementada: secretaría recibe notas sin puestos y administrador recibe el ranking completo. La numeración de semana se registra como semana del ciclo; no se ha definido una fecha de examen semanal en el alcance.


## Séptimo bloque: clasificación del ciclo académico y base de horarios (30/11/2026)

- V34 agrega `tipo_ciclo` con valores ANUAL, SEMESTRAL y ESCOLAR. Los ciclos históricos quedan NULL, sin asignarles una modalidad por suposición; secretaría podrá identificarlos antes de precargar horarios.
- La creación de nuevos ciclos exige seleccionar su tipo. El listado administrativo muestra el tipo y señala los ciclos históricos pendientes de clasificación.
- Se conserva la separación entre los horarios de acceso/turno (entrada y salida para asistencia) y el futuro detalle de asignaturas por bloque.
- La distribución semanal de asignaturas se tomará de las imágenes aprobadas por el usuario: ciclos anual y semestral con mañana 08:00–13:00, receso 13:00–16:00 y tarde 16:00–20:00; escolar solo 16:00–20:00; viernes 18:00–20:00 examen general semanal.
- Aulas y docentes permanecen sin asignar porque no se proporcionó esa distribución.
- Validación pendiente: ejecutar migración V34, pruebas backend, build y lint. Este bloque no está validado ni listo para producción.
