CREATE TABLE plantillas_horario (
 tipo VARCHAR(20) NOT NULL, dia SMALLINT NOT NULL CHECK(dia BETWEEN 1 AND 5),
 inicio TIME NOT NULL, fin TIME NOT NULL CHECK(fin>inicio), actividad VARCHAR(120) NOT NULL,
 PRIMARY KEY(tipo,dia,inicio));
INSERT INTO plantillas_horario VALUES
('ANUAL',1,'08:00','10:00','Aritmética'),
('ANUAL',2,'08:00','10:00','Álgebra'),
('ANUAL',3,'08:00','10:00','Geometría'),
('ANUAL',4,'08:00','10:00','Trigonometría'),
('ANUAL',5,'08:00','10:00','Razonamiento matemático'),
('ANUAL',1,'10:00','12:00','Física'),
('ANUAL',2,'10:00','12:00','Química'),
('ANUAL',3,'10:00','12:00','Biología'),
('ANUAL',4,'10:00','12:00','Física'),
('ANUAL',5,'10:00','12:00','Química'),
('ANUAL',1,'12:00','13:00','Literatura'),
('ANUAL',2,'12:00','13:00','Historia del Perú'),
('ANUAL',3,'12:00','13:00','Geografía'),
('ANUAL',4,'12:00','13:00','Economía'),
('ANUAL',5,'12:00','13:00','Filosofía'),
('ANUAL',1,'13:00','16:00','Receso / almuerzo'),
('ANUAL',2,'13:00','16:00','Receso / almuerzo'),
('ANUAL',3,'13:00','16:00','Receso / almuerzo'),
('ANUAL',4,'13:00','16:00','Receso / almuerzo'),
('ANUAL',5,'13:00','16:00','Receso / almuerzo'),
('ANUAL',1,'16:00','18:00','Álgebra'),
('ANUAL',2,'16:00','18:00','Geometría'),
('ANUAL',3,'16:00','18:00','Aritmética'),
('ANUAL',4,'16:00','18:00','Biología'),
('ANUAL',5,'16:00','18:00','Trigonometría'),
('ANUAL',1,'18:00','20:00','Lenguaje'),
('ANUAL',2,'18:00','20:00','Razonamiento verbal'),
('ANUAL',3,'18:00','20:00','Psicología'),
('ANUAL',4,'18:00','20:00','Razonamiento matemático'),
('ANUAL',5,'18:00','20:00','Examen general semanal'),
('SEMESTRAL',1,'08:00','10:00','Álgebra'),
('SEMESTRAL',2,'08:00','10:00','Geometría'),
('SEMESTRAL',3,'08:00','10:00','Aritmética'),
('SEMESTRAL',4,'08:00','10:00','Razonamiento matemático'),
('SEMESTRAL',5,'08:00','10:00','Trigonometría'),
('SEMESTRAL',1,'10:00','12:00','Química'),
('SEMESTRAL',2,'10:00','12:00','Física'),
('SEMESTRAL',3,'10:00','12:00','Biología'),
('SEMESTRAL',4,'10:00','12:00','Química'),
('SEMESTRAL',5,'10:00','12:00','Física'),
('SEMESTRAL',1,'12:00','13:00','Literatura'),
('SEMESTRAL',2,'12:00','13:00','Economía'),
('SEMESTRAL',3,'12:00','13:00','Historia del Perú'),
('SEMESTRAL',4,'12:00','13:00','Geografía'),
('SEMESTRAL',5,'12:00','13:00','Psicología'),
('SEMESTRAL',1,'13:00','16:00','Receso / almuerzo'),
('SEMESTRAL',2,'13:00','16:00','Receso / almuerzo'),
('SEMESTRAL',3,'13:00','16:00','Receso / almuerzo'),
('SEMESTRAL',4,'13:00','16:00','Receso / almuerzo'),
('SEMESTRAL',5,'13:00','16:00','Receso / almuerzo'),
('SEMESTRAL',1,'16:00','18:00','Trigonometría'),
('SEMESTRAL',2,'16:00','18:00','Aritmética'),
('SEMESTRAL',3,'16:00','18:00','Geometría'),
('SEMESTRAL',4,'16:00','18:00','Álgebra'),
('SEMESTRAL',5,'16:00','18:00','Biología'),
('SEMESTRAL',1,'18:00','20:00','Razonamiento verbal'),
('SEMESTRAL',2,'18:00','20:00','Lenguaje'),
('SEMESTRAL',3,'18:00','20:00','Razonamiento matemático'),
('SEMESTRAL',4,'18:00','20:00','Filosofía'),
('SEMESTRAL',5,'18:00','20:00','Examen general semanal'),
('ESCOLAR',1,'16:00','18:00','Aritmética'),
('ESCOLAR',2,'16:00','18:00','Álgebra'),
('ESCOLAR',3,'16:00','18:00','Geometría'),
('ESCOLAR',4,'16:00','18:00','Trigonometría'),
('ESCOLAR',5,'16:00','18:00','Razonamiento matemático'),
('ESCOLAR',1,'18:00','20:00','Lenguaje y razonamiento verbal'),
('ESCOLAR',2,'18:00','20:00','Física'),
('ESCOLAR',3,'18:00','20:00','Química'),
('ESCOLAR',4,'18:00','20:00','Biología'),
('ESCOLAR',5,'18:00','20:00','Examen general semanal');
CREATE TABLE bloques_horario (
 id UUID PRIMARY KEY DEFAULT gen_random_uuid(), ciclo_id UUID NOT NULL REFERENCES ciclos(id),
 dia SMALLINT NOT NULL CHECK(dia BETWEEN 1 AND 5), inicio TIME NOT NULL,
 fin TIME NOT NULL CHECK(fin>inicio), actividad VARCHAR(120) NOT NULL,
 UNIQUE(ciclo_id,dia,inicio));
CREATE TABLE cambios_horario (
 id UUID PRIMARY KEY DEFAULT gen_random_uuid(), ciclo_id UUID NOT NULL REFERENCES ciclos(id),
 responsable_id UUID NOT NULL REFERENCES usuarios(id), motivo TEXT NOT NULL,
 anterior JSONB NOT NULL, nuevo JSONB NOT NULL, creado_en TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP);
CREATE FUNCTION precargar_horario_ciclo() RETURNS trigger LANGUAGE plpgsql AS $$
DECLARE turno UUID;
BEGIN
 IF NEW.tipo_ciclo IS NOT NULL AND NOT EXISTS(SELECT 1 FROM bloques_horario WHERE ciclo_id=NEW.id) THEN
  INSERT INTO bloques_horario(ciclo_id,dia,inicio,fin,actividad)
   SELECT NEW.id,dia,inicio,fin,actividad FROM plantillas_horario WHERE tipo=NEW.tipo_ciclo;
  IF NOT EXISTS(SELECT 1 FROM turnos_ciclo WHERE ciclo_id=NEW.id) THEN
   INSERT INTO turnos_ciclo(ciclo_id,codigo,nombre) VALUES(NEW.id,'REGULAR','Horario regular') RETURNING id INTO turno;
   INSERT INTO horarios_turno(turno_id,dia_semana,hora_entrada,hora_salida)
    SELECT turno,d,CASE WHEN NEW.tipo_ciclo='ESCOLAR' THEN TIME '16:00' ELSE TIME '08:00' END,TIME '20:00'
    FROM generate_series(1,5) d;
  END IF;
 END IF;
 RETURN NEW;
END $$;
CREATE TRIGGER tr_precargar_horario AFTER INSERT OR UPDATE OF tipo_ciclo ON ciclos
FOR EACH ROW EXECUTE FUNCTION precargar_horario_ciclo();
UPDATE ciclos SET tipo_ciclo=tipo_ciclo WHERE tipo_ciclo IS NOT NULL;
