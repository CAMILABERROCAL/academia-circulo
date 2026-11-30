ALTER TABLE asistencias_acceso
    ADD COLUMN metodo_entrada VARCHAR(10) NOT NULL DEFAULT 'QR',
    ADD COLUMN metodo_salida VARCHAR(10);

ALTER TABLE asistencias_acceso
    ADD CONSTRAINT ck_asistencia_metodo_entrada
        CHECK (metodo_entrada IN ('QR', 'MANUAL')),
    ADD CONSTRAINT ck_asistencia_metodo_salida
        CHECK (metodo_salida IS NULL OR metodo_salida IN ('QR', 'MANUAL'));
