-- Permitir ausencias automáticas sin inventar horas de entrada ni responsable de marcación.
ALTER TABLE asistencias_acceso
    ALTER COLUMN entrada_en DROP NOT NULL,
    ALTER COLUMN entrada_por DROP NOT NULL,
    ALTER COLUMN metodo_entrada DROP NOT NULL;

ALTER TABLE asistencias_acceso
    DROP CONSTRAINT asistencias_acceso_estado_check;

ALTER TABLE asistencias_acceso
    ADD CONSTRAINT ck_asistencias_acceso_estado
        CHECK (estado IN ('PUNTUAL', 'TARDANZA', 'FALTA')),
    ADD CONSTRAINT ck_asistencia_entrada_y_responsable
        CHECK ((entrada_en IS NULL) = (entrada_por IS NULL)),
    ADD CONSTRAINT ck_asistencia_falta_sin_entrada
        CHECK (estado <> 'FALTA' OR (entrada_en IS NULL AND entrada_por IS NULL AND metodo_entrada IS NULL));
