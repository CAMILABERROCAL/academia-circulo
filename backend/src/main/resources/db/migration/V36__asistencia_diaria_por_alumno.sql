ALTER TABLE asistencias_acceso ADD COLUMN estudiante_id UUID REFERENCES estudiantes(id);
UPDATE asistencias_acceso a SET estudiante_id=m.estudiante_id FROM matriculas m WHERE m.id=a.matricula_id;
ALTER TABLE asistencias_acceso ALTER COLUMN estudiante_id SET NOT NULL;
-- Si existen duplicados históricos, deben revisarse; no se eliminan evidencias automáticamente.
CREATE UNIQUE INDEX uq_asistencia_alumno_dia ON asistencias_acceso(estudiante_id,fecha);
CREATE FUNCTION asignar_alumno_asistencia() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
 SELECT estudiante_id INTO NEW.estudiante_id FROM matriculas WHERE id=NEW.matricula_id;
 RETURN NEW;
END $$;
CREATE TRIGGER tr_alumno_asistencia BEFORE INSERT OR UPDATE OF matricula_id,estudiante_id
ON asistencias_acceso FOR EACH ROW EXECUTE FUNCTION asignar_alumno_asistencia();
