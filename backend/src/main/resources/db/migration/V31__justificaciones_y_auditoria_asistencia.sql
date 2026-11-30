ALTER TABLE asistencias_acceso
    ADD COLUMN justificada BOOLEAN NOT NULL DEFAULT FALSE,
    ADD COLUMN motivo_revision VARCHAR(500),
    ADD COLUMN revision_por UUID REFERENCES usuarios(id),
    ADD COLUMN revision_en TIMESTAMPTZ;

ALTER TABLE asistencias_acceso
    ADD CONSTRAINT ck_asistencia_revision_completa
    CHECK (
        (motivo_revision IS NULL AND revision_por IS NULL AND revision_en IS NULL AND justificada = FALSE)
        OR
        (motivo_revision IS NOT NULL AND revision_por IS NOT NULL AND revision_en IS NOT NULL)
    );

CREATE TABLE asistencia_historial_cambios (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    asistencia_id UUID NOT NULL REFERENCES asistencias_acceso(id) ON DELETE CASCADE,
    accion VARCHAR(20) NOT NULL CHECK (accion IN ('JUSTIFICACION', 'CORRECCION')),
    estado_anterior VARCHAR(10) NOT NULL,
    estado_nuevo VARCHAR(10) NOT NULL,
    motivo VARCHAR(500) NOT NULL CHECK (length(btrim(motivo)) >= 5),
    responsable_id UUID NOT NULL REFERENCES usuarios(id),
    creado_en TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX ix_asistencia_historial_registro
    ON asistencia_historial_cambios(asistencia_id, creado_en DESC);
