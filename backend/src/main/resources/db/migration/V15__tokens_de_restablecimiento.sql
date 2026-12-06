-- =====================================================================
-- CRECONF - V15__tokens_de_restablecimiento.sql
-- =====================================================================
-- Recuperacion de contraseña por correo.
--
-- Cada solicitud crea un token al azar que viaja SOLO en el enlace del
-- correo. Aqui se guarda unicamente su hash SHA-256 (64 caracteres
-- hexadecimales): quien lea esta tabla no puede armar un enlace valido.
--
--   fecha_vencimiento  hasta cuando sirve el enlace
--   fecha_uso          NULL = sin usar; con fecha = ya no sirve (se uso, o
--                      se invalido al usar otro o al cambiar la contraseña)
--   tipo               RECUPERACION (lo pidio la persona desde el login) o
--                      INVITACION (lo envio el administrador). Solo las
--                      recuperaciones cuentan para el limite por hora.
-- =====================================================================

CREATE TABLE token_restablecimiento (
    id_token          BIGSERIAL PRIMARY KEY,
    id_usuario        INT NOT NULL,
    token_hash        VARCHAR(64) NOT NULL,
    tipo              VARCHAR(20) NOT NULL DEFAULT 'RECUPERACION',
    fecha_creacion    TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    fecha_vencimiento TIMESTAMPTZ NOT NULL,
    fecha_uso         TIMESTAMPTZ,
    CONSTRAINT fk_token_usuario FOREIGN KEY (id_usuario)
        REFERENCES usuario (id_usuario) ON DELETE CASCADE,
    CONSTRAINT uq_token_hash UNIQUE (token_hash),
    CONSTRAINT chk_token_hash CHECK (token_hash ~ '^[0-9a-f]{64}$'),
    CONSTRAINT chk_token_tipo CHECK (tipo IN ('RECUPERACION', 'INVITACION')),
    CONSTRAINT chk_token_vencimiento CHECK (fecha_vencimiento > fecha_creacion)
);

-- Para contar las solicitudes de la ultima hora y para invalidar los
-- tokens pendientes de un usuario.
CREATE INDEX idx_token_usuario_creacion ON token_restablecimiento (id_usuario, fecha_creacion);
