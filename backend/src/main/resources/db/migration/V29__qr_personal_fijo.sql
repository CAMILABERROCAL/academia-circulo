-- Los QR AC2 son identificadores opacos permanentes por estudiante.
-- Los QR temporales AC1 existentes conservan su vencimiento durante la transición.
ALTER TABLE credenciales_qr_acceso
    ALTER COLUMN expira_en DROP NOT NULL;
