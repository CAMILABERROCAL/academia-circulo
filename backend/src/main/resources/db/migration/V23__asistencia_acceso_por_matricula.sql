-- Control de acceso a la academia por turno. No reemplaza la asistencia por curso.
CREATE TABLE credenciales_qr_acceso (
    estudiante_id UUID PRIMARY KEY REFERENCES estudiantes(id),
    token_hash CHAR(64) NOT NULL UNIQUE,
    expira_en TIMESTAMPTZ NOT NULL
);
CREATE TABLE asistencias_acceso (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    matricula_id UUID NOT NULL REFERENCES matriculas(id),
    fecha DATE NOT NULL,
    entrada_en TIMESTAMPTZ NOT NULL,
    salida_en TIMESTAMPTZ,
    entrada_por UUID NOT NULL REFERENCES usuarios(id),
    salida_por UUID REFERENCES usuarios(id),
    hora_programada TIME NOT NULL,
    estado VARCHAR(10) NOT NULL CHECK (estado IN ('PUNTUAL', 'TARDANZA')),
    UNIQUE (matricula_id, fecha),
    CHECK (salida_en IS NULL OR salida_en >= entrada_en),
    CHECK ((salida_en IS NULL) = (salida_por IS NULL))
);
CREATE INDEX ix_asistencias_acceso_fecha ON asistencias_acceso(fecha, entrada_en DESC);
COMMENT ON TABLE asistencias_acceso IS 'Entrada y salida diaria por matrícula. Fecha calculada en America/Lima.';
