-- Extiende las tablas originales sin eliminar pagos ni modificar migraciones aplicadas.
CREATE TABLE tarifas_mensuales (
 id UUID PRIMARY KEY DEFAULT gen_random_uuid(), desde DATE NOT NULL UNIQUE,
 monto NUMERIC(12,2) NOT NULL CHECK(monto>0), responsable_id UUID REFERENCES usuarios(id),
 motivo VARCHAR(500) NOT NULL, creado_en TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
 CHECK(EXTRACT(DAY FROM desde)=1)
);
INSERT INTO tarifas_mensuales(desde,monto,motivo) VALUES ('2000-01-01',300,'Tarifa inicial acordada');
CREATE TABLE inicio_finanzas (id BOOLEAN PRIMARY KEY DEFAULT TRUE CHECK(id), mes DATE NOT NULL);
INSERT INTO inicio_finanzas(mes) VALUES (date_trunc('month',CURRENT_TIMESTAMP AT TIME ZONE 'America/Lima')::date);
ALTER TABLE matriculas ADD COLUMN beca_tipo VARCHAR(20) NOT NULL DEFAULT 'NINGUNA',
 ADD COLUMN beca_porcentaje SMALLINT NOT NULL DEFAULT 0,
 ADD COLUMN beca_mes DATE;
ALTER TABLE matriculas ADD CONSTRAINT ck_matricula_beca CHECK (
 (beca_tipo='NINGUNA' AND beca_porcentaje=0) OR
 (beca_tipo IN ('ECONOMICA','RENDIMIENTO') AND beca_porcentaje IN (25,50))
);
ALTER TABLE planes_pago ALTER COLUMN creado_por_usuario_id DROP NOT NULL;
ALTER TABLE cuotas_pago ADD COLUMN estudiante_id UUID REFERENCES estudiantes(id),
 ADD COLUMN mes DATE, ADD COLUMN tarifa_base NUMERIC(12,2),
 ADD COLUMN beca_tipo VARCHAR(20), ADD COLUMN beca_porcentaje SMALLINT,
 ADD COLUMN ajuste_motivo VARCHAR(500);
ALTER TABLE cuotas_pago ADD CONSTRAINT ck_cuota_mensual CHECK (
 (estudiante_id IS NULL AND mes IS NULL) OR
 (estudiante_id IS NOT NULL AND mes IS NOT NULL AND EXTRACT(DAY FROM mes)=1
  AND tarifa_base>0 AND beca_tipo IN ('NINGUNA','ECONOMICA','RENDIMIENTO')
  AND ((beca_tipo='NINGUNA' AND beca_porcentaje=0) OR (beca_tipo<>'NINGUNA' AND beca_porcentaje IN (25,50))))
);
CREATE UNIQUE INDEX ux_cuota_alumno_mes ON cuotas_pago(estudiante_id,mes) WHERE mes IS NOT NULL;
ALTER TABLE pagos DROP CONSTRAINT ck_pagos_numero_operacion;
ALTER TABLE pagos DROP CONSTRAINT ck_pagos_metodo;
ALTER TABLE pagos ADD CONSTRAINT ck_pagos_metodo CHECK(metodo IN ('EFECTIVO','YAPE','PLIN','TRANSFERENCIA','POS'));
ALTER TABLE pagos DROP CONSTRAINT ck_pagos_origen;
ALTER TABLE pagos ADD CONSTRAINT ck_pagos_origen CHECK(origen IN ('PORTAL_ESTUDIANTE','PORTAL_APODERADO','ADMINISTRADOR','IMPORTACION','SECRETARIA'));
CREATE TABLE mensualidad_historial (
 id UUID PRIMARY KEY DEFAULT gen_random_uuid(), cuota_id UUID NOT NULL REFERENCES cuotas_pago(id),
 responsable_id UUID REFERENCES usuarios(id), accion VARCHAR(40) NOT NULL, motivo VARCHAR(500) NOT NULL,
 monto_anterior NUMERIC(12,2), monto_nuevo NUMERIC(12,2), creado_en TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);
CREATE INDEX ix_mensualidad_historial ON mensualidad_historial(cuota_id,creado_en);
