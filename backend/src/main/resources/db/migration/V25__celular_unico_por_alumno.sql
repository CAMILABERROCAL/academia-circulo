-- Marca técnica mantenida desde roles; permite compartir teléfono con un apoderado,
-- pero nunca entre dos alumnos, incluso si uno está inactivo.
ALTER TABLE usuarios ADD COLUMN acceso_alumno BOOLEAN NOT NULL DEFAULT FALSE;
UPDATE usuarios u SET acceso_alumno=EXISTS (
    SELECT 1 FROM usuario_roles ur JOIN roles r ON r.id=ur.rol_id
    WHERE ur.usuario_id=u.id AND r.codigo='ROLE_ESTUDIANTE'
);
CREATE UNIQUE INDEX ux_usuarios_celular_alumno ON usuarios
    ((regexp_replace(btrim(telefono), '^\+51', '')))
    WHERE acceso_alumno AND telefono IS NOT NULL AND btrim(telefono)<>'';
CREATE FUNCTION sincronizar_acceso_alumno() RETURNS TRIGGER LANGUAGE plpgsql AS $$
DECLARE anterior UUID; siguiente UUID;
BEGIN
    IF TG_OP <> 'INSERT' THEN anterior := OLD.usuario_id; END IF;
    IF TG_OP <> 'DELETE' THEN siguiente := NEW.usuario_id; END IF;
    UPDATE usuarios u SET acceso_alumno=EXISTS (
        SELECT 1 FROM usuario_roles ur JOIN roles r ON r.id=ur.rol_id
        WHERE ur.usuario_id=u.id AND r.codigo='ROLE_ESTUDIANTE'
    ) WHERE u.id=anterior OR u.id=siguiente;
    RETURN NULL;
END $$;
CREATE TRIGGER tr_usuario_roles_celular AFTER INSERT OR UPDATE OR DELETE ON usuario_roles
    FOR EACH ROW EXECUTE FUNCTION sincronizar_acceso_alumno();
