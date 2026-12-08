-- Usuarios del sistema (personal del gimnasio que opera la aplicación)
CREATE TABLE users (
    id             BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    username       VARCHAR(50)  NOT NULL,
    password_hash  VARCHAR(100) NOT NULL,
    full_name      VARCHAR(120) NOT NULL,
    role           VARCHAR(20)  NOT NULL,
    active         BOOLEAN      NOT NULL DEFAULT TRUE,
    created_at     TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at     TIMESTAMPTZ  NOT NULL DEFAULT now(),

    CONSTRAINT ck_users_role          CHECK (role IN ('ADMIN', 'EMPLOYEE')),
    CONSTRAINT ck_users_username_fmt  CHECK (username ~ '^[a-z0-9._-]{3,50}$'),
    CONSTRAINT ck_users_full_name     CHECK (btrim(full_name) <> '')
);

-- El formato ya obliga a minúsculas, por lo que el índice único evita duplicados.
CREATE UNIQUE INDEX uq_users_username ON users (username);
