# Calendario académico automático

Los ciclos se generan con sus turnos y horarios, sin que secretaría deba crearlos.

- Anual: enero a diciembre, 12 meses.
- Semestral I: enero a junio, 6 meses.
- Semestral II: julio a noviembre, 5 meses según el período solicitado.
- Escolar: un ciclo independiente para cada mes, de enero a diciembre.

La migración V38 prepara el año actual y el siguiente según America/Lima. Las consultas del catálogo aseguran los períodos del año vigente y el siguiente, sin duplicarlos. Los ciclos equivalentes existentes se conservan. No se renuevan matrículas automáticamente: secretaría decide la continuidad del alumno.

La interfaz muestra mes y año; PostgreSQL conserva el primer y último día de cada período para limitar asistencia y mensualidades, incluyendo años bisiestos. El horario regular se selecciona automáticamente cuando es el único disponible. Los cursos y horas proceden de las plantillas de V35.

No se borran matrículas ni ciclos previos. Los ciclos automáticos pasan a planificados, activos o finalizados según la fecha; los cancelados y los ciclos manuales no se reactivan. En diciembre el Semestral II ya está finalizado: el cierre solicitado es noviembre.

Validación: pruebas de generación repetida, límites mensuales y anuales, febrero bisiesto, conservación de identidades e históricos y horarios automáticos; compilación frontend y comprobación del formulario con respuestas de API controladas.
