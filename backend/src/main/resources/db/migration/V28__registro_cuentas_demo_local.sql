-- Solo identifica cuentas creadas explícitamente para una demostración local.
-- Esta migración no crea usuarios ni contraseñas.
CREATE TABLE cuentas_demo_local (
 clave VARCHAR(30) PRIMARY KEY,
 usuario_id UUID NOT NULL UNIQUE REFERENCES usuarios(id) ON DELETE RESTRICT,
 creado_en TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);
