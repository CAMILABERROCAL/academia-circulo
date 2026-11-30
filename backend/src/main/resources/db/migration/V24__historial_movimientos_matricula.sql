-- Una nueva matrícula conserva la anterior: volver al mismo ciclo no borra su historia.
ALTER TABLE matriculas DROP CONSTRAINT uq_matriculas_estudiante_ciclo;
CREATE UNIQUE INDEX ux_matriculas_una_activa ON matriculas(estudiante_id) WHERE estado='ACTIVA';
ALTER TABLE matriculas ADD COLUMN cerrada_en TIMESTAMPTZ;
ALTER TABLE matriculas ADD COLUMN matricula_anterior_id UUID REFERENCES matriculas(id);
CREATE TABLE movimientos_matricula (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    estudiante_id UUID NOT NULL REFERENCES estudiantes(id),
    matricula_anterior_id UUID NOT NULL REFERENCES matriculas(id),
    matricula_nueva_id UUID REFERENCES matriculas(id),
    accion VARCHAR(20) NOT NULL CHECK (accion IN ('CAMBIO','CONTINUIDAD','RETIRO')),
    motivo VARCHAR(500) NOT NULL CHECK (btrim(motivo) <> ''),
    responsable_id UUID NOT NULL REFERENCES usuarios(id),
    creado_en TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);
CREATE INDEX ix_movimientos_estudiante ON movimientos_matricula(estudiante_id,creado_en);
-- El rol histórico no concede funciones; se preserva para auditoría, no se promociona a nadie.
