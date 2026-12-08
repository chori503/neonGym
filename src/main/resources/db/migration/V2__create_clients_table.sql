-- Clientes (socios) del gimnasio
CREATE TABLE clients (
    id                 BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    first_name         VARCHAR(80)  NOT NULL,
    last_name          VARCHAR(80)  NOT NULL,
    document_number    VARCHAR(20)  NOT NULL,
    phone              VARCHAR(20),
    email              VARCHAR(120),
    address            VARCHAR(255),
    registration_date  DATE         NOT NULL DEFAULT CURRENT_DATE,
    active             BOOLEAN      NOT NULL DEFAULT TRUE,
    created_at         TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at         TIMESTAMPTZ  NOT NULL DEFAULT now(),

    CONSTRAINT ck_clients_first_name CHECK (btrim(first_name) <> ''),
    CONSTRAINT ck_clients_last_name  CHECK (btrim(last_name) <> ''),
    CONSTRAINT ck_clients_document   CHECK (btrim(document_number) <> ''),
    CONSTRAINT ck_clients_email      CHECK (email IS NULL OR email ~ '^[^@\s]+@[^@\s]+\.[^@\s]+$')
);

-- Sin duplicados de documento ni de correo (ignorando mayúsculas en el correo)
CREATE UNIQUE INDEX uq_clients_document ON clients (document_number);
CREATE UNIQUE INDEX uq_clients_email    ON clients (lower(email)) WHERE email IS NOT NULL;

-- Búsqueda por nombre y apellido sin distinguir mayúsculas
CREATE INDEX ix_clients_last_first ON clients (lower(last_name), lower(first_name));
CREATE INDEX ix_clients_active     ON clients (active);
