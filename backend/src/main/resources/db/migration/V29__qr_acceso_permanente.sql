-- El QR de acceso pasa a ser permanente. NULL representa una credencial sin vencimiento.
ALTER TABLE credenciales_qr_acceso ALTER COLUMN expira_en DROP NOT NULL;
