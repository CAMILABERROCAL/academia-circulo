ALTER TABLE ciclos
    ADD COLUMN tipo_ciclo VARCHAR(20);

ALTER TABLE ciclos
    ADD CONSTRAINT ck_ciclos_tipo_ciclo
    CHECK (
        tipo_ciclo IS NULL
        OR tipo_ciclo IN ('ANUAL', 'SEMESTRAL', 'ESCOLAR')
    );

COMMENT ON COLUMN ciclos.tipo_ciclo IS
    'Tipo de oferta académica: ANUAL, SEMESTRAL o ESCOLAR. Los ciclos históricos permanecen NULL hasta su clasificación por secretaría.';
