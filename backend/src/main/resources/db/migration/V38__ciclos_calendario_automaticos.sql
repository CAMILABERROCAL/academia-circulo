-- Los períodos se presentan por meses. Se conservan fechas completas internamente
-- para delimitar asistencia, matrícula y mensualidades.
ALTER TABLE ciclos ADD COLUMN automatico BOOLEAN NOT NULL DEFAULT FALSE;

CREATE FUNCTION asegurar_ciclos_calendario(hoy DATE) RETURNS void LANGUAGE plpgsql AS $$
DECLARE anio INTEGER; periodo RECORD; inicio DATE; fin DATE;
BEGIN
 PERFORM pg_advisory_xact_lock(20261203);
 FOR anio IN EXTRACT(YEAR FROM hoy)::INTEGER..EXTRACT(YEAR FROM hoy)::INTEGER + 1 LOOP
  FOR periodo IN
   SELECT 'ANUAL' AS tipo, 1 AS mes_inicio, 12 AS mes_fin, 'Anual' AS nombre, 'ANUAL' AS sufijo
   UNION ALL SELECT 'SEMESTRAL',1,6,'Semestral I · enero a junio','SEM-1'
   UNION ALL SELECT 'SEMESTRAL',7,11,'Semestral II · julio a noviembre','SEM-2'
   UNION ALL SELECT 'ESCOLAR',m,m,'Escolar · ' ||
    (ARRAY['enero','febrero','marzo','abril','mayo','junio','julio','agosto','septiembre','octubre','noviembre','diciembre'])[m],
    'ESC-' || LPAD(m::TEXT,2,'0') FROM generate_series(1,12) m
  LOOP
   inicio := make_date(anio,periodo.mes_inicio,1);
   fin := (make_date(anio,periodo.mes_fin,1) + INTERVAL '1 month - 1 day')::DATE;
   INSERT INTO ciclos(codigo,nombre,tipo_ciclo,fecha_inicio,fecha_fin,duracion_meses,estado,automatico)
    SELECT 'AUTO-' || anio || '-' || periodo.sufijo, periodo.nombre || ' ' || anio,
     periodo.tipo,inicio,fin,periodo.mes_fin-periodo.mes_inicio+1,
     CASE WHEN fin<hoy THEN 'FINALIZADO' WHEN inicio>hoy THEN 'PLANIFICADO' ELSE 'ACTIVO' END,TRUE
    WHERE NOT EXISTS(SELECT 1 FROM ciclos WHERE tipo_ciclo=periodo.tipo AND fecha_inicio=inicio AND fecha_fin=fin)
    ON CONFLICT DO NOTHING;
  END LOOP;
 END LOOP;
 -- No se modifica el contenido ni el estado de los ciclos manuales existentes.
 UPDATE ciclos SET estado=CASE WHEN fecha_fin<hoy THEN 'FINALIZADO'
    WHEN fecha_inicio>hoy THEN 'PLANIFICADO' ELSE 'ACTIVO' END,
    actualizado_en=CURRENT_TIMESTAMP,version=version+1
 WHERE automatico AND estado<>'CANCELADO' AND estado IS DISTINCT FROM
    CASE WHEN fecha_fin<hoy THEN 'FINALIZADO' WHEN fecha_inicio>hoy THEN 'PLANIFICADO' ELSE 'ACTIVO' END;
END $$;

SELECT asegurar_ciclos_calendario((CURRENT_TIMESTAMP AT TIME ZONE 'America/Lima')::DATE);
