CREATE TABLE publicaciones_notas (
    id UUID NOT NULL DEFAULT gen_random_uuid(),
    ciclo_id UUID NOT NULL,
    semana INTEGER NOT NULL,
    estado VARCHAR(20) NOT NULL DEFAULT 'BORRADOR',
    creado_por UUID NOT NULL,
    creado_en TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    publicado_por UUID,
    publicado_en TIMESTAMP WITH TIME ZONE,
    CONSTRAINT pk_publicaciones_notas PRIMARY KEY (id),
    CONSTRAINT fk_publicaciones_notas_ciclo FOREIGN KEY (ciclo_id)
        REFERENCES ciclos (id) ON DELETE RESTRICT,
    CONSTRAINT fk_publicaciones_notas_creado_por FOREIGN KEY (creado_por)
        REFERENCES usuarios (id) ON DELETE RESTRICT,
    CONSTRAINT fk_publicaciones_notas_publicado_por FOREIGN KEY (publicado_por)
        REFERENCES usuarios (id) ON DELETE RESTRICT,
    CONSTRAINT uq_publicaciones_notas_ciclo_semana UNIQUE (ciclo_id, semana),
    CONSTRAINT ck_publicaciones_notas_semana CHECK (semana > 0),
    CONSTRAINT ck_publicaciones_notas_estado CHECK (estado IN ('BORRADOR', 'PUBLICADA')),
    CONSTRAINT ck_publicaciones_notas_publicacion CHECK (
        (estado = 'BORRADOR' AND publicado_por IS NULL AND publicado_en IS NULL)
        OR (estado = 'PUBLICADA' AND publicado_por IS NOT NULL AND publicado_en IS NOT NULL)
    )
);

CREATE TABLE notas_semanales (
    id UUID NOT NULL DEFAULT gen_random_uuid(),
    publicacion_id UUID NOT NULL,
    estudiante_id UUID NOT NULL,
    matricula_id UUID NOT NULL,
    nota SMALLINT NOT NULL,
    creado_en TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT pk_notas_semanales PRIMARY KEY (id),
    CONSTRAINT fk_notas_semanales_publicacion FOREIGN KEY (publicacion_id)
        REFERENCES publicaciones_notas (id) ON DELETE RESTRICT,
    CONSTRAINT fk_notas_semanales_estudiante FOREIGN KEY (estudiante_id)
        REFERENCES estudiantes (id) ON DELETE RESTRICT,
    CONSTRAINT fk_notas_semanales_matricula FOREIGN KEY (matricula_id)
        REFERENCES matriculas (id) ON DELETE RESTRICT,
    CONSTRAINT uq_notas_semanales_publicacion_estudiante UNIQUE (publicacion_id, estudiante_id),
    CONSTRAINT ck_notas_semanales_rango CHECK (nota BETWEEN 0 AND 2000)
);

CREATE INDEX ix_publicaciones_notas_ciclo_estado
    ON publicaciones_notas (ciclo_id, estado, semana DESC);

CREATE INDEX ix_notas_semanales_ranking
    ON notas_semanales (publicacion_id, nota DESC);

COMMENT ON TABLE publicaciones_notas IS
    'Una publicación semanal por ciclo. Las publicaciones definitivas no se editan.';
COMMENT ON TABLE notas_semanales IS
    'Nota general semanal por estudiante; cero es una nota explícita y no equivale a pendiente.';
