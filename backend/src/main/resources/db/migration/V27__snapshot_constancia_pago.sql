ALTER TABLE pagos ADD COLUMN datos_constancia JSONB NOT NULL DEFAULT '{}'::jsonb;
