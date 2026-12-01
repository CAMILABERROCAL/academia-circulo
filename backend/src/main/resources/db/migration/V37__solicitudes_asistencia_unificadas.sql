CREATE TABLE solicitudes_asistencia (
 id UUID PRIMARY KEY DEFAULT gen_random_uuid(), asistencia_id UUID NOT NULL UNIQUE REFERENCES asistencias_acceso(id) ON DELETE CASCADE,
 motivo VARCHAR(500) NOT NULL CHECK(length(btrim(motivo)) BETWEEN 5 AND 500),
 estado VARCHAR(20) NOT NULL DEFAULT 'PENDIENTE' CHECK(estado IN ('PENDIENTE','APROBADA','RECHAZADA')),
 solicitante_id UUID NOT NULL REFERENCES usuarios(id), creado_en TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
 revisor_id UUID REFERENCES usuarios(id), revisado_en TIMESTAMPTZ, observacion VARCHAR(500),
 archivo BYTEA, archivo_nombre VARCHAR(120), archivo_mime VARCHAR(50),
 CHECK(archivo IS NULL OR octet_length(archivo)<=5242880),
 CHECK((archivo IS NULL)=(archivo_nombre IS NULL) AND (archivo IS NULL)=(archivo_mime IS NULL)),
 CHECK((estado='PENDIENTE' AND revisor_id IS NULL AND revisado_en IS NULL) OR (estado<>'PENDIENTE' AND revisor_id IS NOT NULL AND revisado_en IS NOT NULL))
);
COMMENT ON TABLE solicitudes_asistencia IS 'Solicitudes sobre la asistencia diaria unificada. Adjuntos privados persistentes en PostgreSQL, nunca en el directorio público.';
