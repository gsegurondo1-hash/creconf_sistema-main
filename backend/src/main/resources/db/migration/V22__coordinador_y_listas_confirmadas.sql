-- =====================================================================
-- CRECONF - V22__coordinador_y_listas_confirmadas.sql
-- =====================================================================
-- Fase 3.5 (Coordinador de listas):
--
--  La personalizacion (nombre, talla y numero de cada jugador) se sigue
--  haciendo en Excel y NO entra al sistema. Aqui se guarda solo el
--  RESUMEN de la lista confirmada: cuantas prendas de cada tipo
--  (Conjunto, Solo polera...) por molde (Hombre, Mujer, Niño) y talla.
--
--  1. Rol nuevo "Coordinador de listas" (su usuario lo crea el Administrador).
--  2. pedido.nro_hoja_trabajo: Nº de hoja de trabajo, automatico y unico,
--     se asigna al confirmar la primera lista (HT-2026-0001...).
--  3. tipo_prenda_lista: columnas de la lista (se pueden agregar mas).
--  4. lista_confirmada (+ detalle y observaciones por talla): cada
--     correccion es una VERSION nueva; las anteriores no se cambian ni se
--     borran (trigger), asi queda quien y cuando cambio cada una.
-- =====================================================================

-- 1) Rol --------------------------------------------------------------
INSERT INTO rol (nombre, descripcion)
VALUES ('Coordinador de listas',
        'Carga el resumen de la lista confirmada de cada pedido (tallas por molde y tipo de prenda) y la hoja de trabajo')
ON CONFLICT (nombre) DO NOTHING;

-- 2) Nº de hoja de trabajo -------------------------------------------
ALTER TABLE pedido ADD COLUMN nro_hoja_trabajo VARCHAR(30) UNIQUE;

-- 3) Tipos de prenda de la lista -------------------------------------
CREATE TABLE tipo_prenda_lista (
    id_tipo_prenda SERIAL PRIMARY KEY,
    nombre         VARCHAR(60) NOT NULL CHECK (btrim(nombre) <> ''),
    orden          INT         NOT NULL DEFAULT 100,
    habilitado     BOOLEAN     NOT NULL DEFAULT true
);
CREATE UNIQUE INDEX uq_tipo_prenda_lista_nombre ON tipo_prenda_lista (lower(nombre));

INSERT INTO tipo_prenda_lista (nombre, orden) VALUES
    ('Conjunto', 1),
    ('Solo polera', 2),
    ('Solo short', 3);

-- 4) Lista confirmada con versiones ----------------------------------
CREATE TABLE lista_confirmada (
    id_lista            SERIAL PRIMARY KEY,
    id_pedido           INT          NOT NULL REFERENCES pedido (id_pedido) ON DELETE CASCADE,
    version             INT          NOT NULL CHECK (version > 0),
    id_coordinador      INT          NOT NULL REFERENCES usuario (id_usuario),
    fecha               TIMESTAMPTZ  NOT NULL DEFAULT now(),
    tela                VARCHAR(150),
    modelo              VARCHAR(150),
    observacion_general TEXT,
    motivo_cambio       TEXT,                       -- obligatorio desde la version 2 (lo exige el servicio)
    total_unidades      INT          NOT NULL CHECK (total_unidades > 0),
    id_archivo_respaldo INT REFERENCES archivo (id_archivo),   -- Excel de personalizacion (no se procesa)
    CONSTRAINT uq_lista_confirmada_version UNIQUE (id_pedido, version)
);
CREATE INDEX idx_lista_confirmada_fecha ON lista_confirmada (fecha);

CREATE TABLE lista_confirmada_detalle (
    id_detalle     SERIAL PRIMARY KEY,
    id_lista       INT         NOT NULL REFERENCES lista_confirmada (id_lista) ON DELETE CASCADE,
    id_tipo_prenda INT         NOT NULL REFERENCES tipo_prenda_lista (id_tipo_prenda),
    molde          VARCHAR(10) NOT NULL CHECK (molde IN ('Hombre', 'Mujer', 'Niño')),
    talla          VARCHAR(10) NOT NULL,
    cantidad       INT         NOT NULL CHECK (cantidad > 0),
    CONSTRAINT uq_lista_detalle_celda UNIQUE (id_lista, id_tipo_prenda, molde, talla)
);
CREATE INDEX idx_lista_detalle_lista ON lista_confirmada_detalle (id_lista);

CREATE TABLE lista_confirmada_observacion (
    id_observacion SERIAL PRIMARY KEY,
    id_lista       INT         NOT NULL REFERENCES lista_confirmada (id_lista) ON DELETE CASCADE,
    molde          VARCHAR(10) NOT NULL CHECK (molde IN ('Hombre', 'Mujer', 'Niño')),
    talla          VARCHAR(10) NOT NULL,
    texto          TEXT        NOT NULL CHECK (btrim(texto) <> ''),
    CONSTRAINT uq_lista_observacion UNIQUE (id_lista, molde, talla)
);

-- Una version confirmada es historial: no se modifica. Para corregir se
-- guarda una version nueva. (Borrar solo pasa si se borra el pedido.)
CREATE OR REPLACE FUNCTION fn_lista_confirmada_inmutable()
RETURNS TRIGGER AS $$
BEGIN
    RAISE EXCEPTION 'Una lista confirmada no se modifica: guarda una versión nueva con la corrección';
END;
$$ LANGUAGE plpgsql;

CREATE TRIGGER trg_lista_confirmada_inmutable
    BEFORE UPDATE ON lista_confirmada
    FOR EACH ROW EXECUTE FUNCTION fn_lista_confirmada_inmutable();
CREATE TRIGGER trg_lista_detalle_inmutable
    BEFORE UPDATE ON lista_confirmada_detalle
    FOR EACH ROW EXECUTE FUNCTION fn_lista_confirmada_inmutable();
CREATE TRIGGER trg_lista_observacion_inmutable
    BEFORE UPDATE ON lista_confirmada_observacion
    FOR EACH ROW EXECUTE FUNCTION fn_lista_confirmada_inmutable();
