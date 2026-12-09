-- Tipo de documento del cliente y formatos estrictos de documento y teléfono.
ALTER TABLE clients ADD COLUMN document_type VARCHAR(20) NOT NULL DEFAULT 'DUI';
ALTER TABLE clients ADD CONSTRAINT ck_clients_document_type
    CHECK (document_type IN ('DUI', 'PASSPORT', 'RESIDENT_CARD'));

-- Registros existentes que no tienen formato de DUI: se clasifican como pasaporte y su número
-- se normaliza a letras y números en mayúsculas (el formato que exige ahora la aplicación).
UPDATE clients
SET document_type = 'PASSPORT',
    document_number = upper(regexp_replace(document_number, '[^A-Za-z0-9]', '', 'g'))
WHERE document_number !~ '^[0-9]{8}-[0-9]$';

-- Teléfonos existentes de El Salvador escritos sin guion, con espacios o con +503: se normalizan a ####-####
UPDATE clients
SET phone = substr(regexp_replace(phone, '[^0-9]', '', 'g'), length(regexp_replace(phone, '[^0-9]', '', 'g')) - 7, 4)
         || '-' || right(regexp_replace(phone, '[^0-9]', '', 'g'), 4)
WHERE phone IS NOT NULL
  AND regexp_replace(phone, '[^0-9]', '', 'g') ~ '^(503)?[267][0-9]{7}$';

-- NOT VALID: las reglas se aplican a todo registro nuevo o modificado, sin impedir la migración
-- de bases que tengan datos antiguos que no puedan normalizarse automáticamente.
ALTER TABLE clients ADD CONSTRAINT ck_clients_document_format CHECK (
    (document_type = 'DUI' AND document_number ~ '^[0-9]{8}-[0-9]$')
    OR (document_type IN ('PASSPORT', 'RESIDENT_CARD') AND document_number ~ '^[A-Z0-9]{6,20}$')
) NOT VALID;

ALTER TABLE clients ADD CONSTRAINT ck_clients_phone_format
    CHECK (phone IS NULL OR phone ~ '^[267][0-9]{3}-[0-9]{4}$') NOT VALID;
