-- =====================================================================
-- CRECONF - V23__tallas_editables_por_molde.sql
-- =====================================================================
-- Las tallas de la lista confirmada dejan de ser fijas: cada molde
-- (Hombre, Mujer, Niño) tiene su catalogo de tallas que el Administrador
-- y el Coordinador de listas pueden agregar, renombrar, ordenar y ocultar.
--
-- lista_confirmada_detalle / _observacion guardan el TEXTO de la talla
-- (foto del momento): si una talla se renombra despues, las listas ya
-- confirmadas conservan el nombre con el que se confirmaron.
-- =====================================================================

CREATE TABLE talla_lista (
    id_talla   SERIAL PRIMARY KEY,
    molde      VARCHAR(10) NOT NULL CHECK (molde IN ('Hombre', 'Mujer', 'Niño')),
    nombre     VARCHAR(10) NOT NULL CHECK (btrim(nombre) <> '' AND nombre NOT LIKE '%|%'),
    orden      INT         NOT NULL DEFAULT 100,
    habilitado BOOLEAN     NOT NULL DEFAULT true
);
CREATE UNIQUE INDEX uq_talla_lista_molde_nombre ON talla_lista (molde, lower(nombre));

-- Las tallas que habia en V22 (las mismas de antes, en el mismo orden)
INSERT INTO talla_lista (molde, nombre, orden)
SELECT m.molde, t.nombre, t.orden
FROM (VALUES ('Hombre'), ('Mujer')) AS m (molde)
CROSS JOIN (VALUES ('XS', 1), ('S', 2), ('M', 3), ('L', 4), ('XL', 5), ('2XL', 6), ('3XL', 7), ('4XL', 8)) AS t (nombre, orden);

INSERT INTO talla_lista (molde, nombre, orden) VALUES
    ('Niño', '0', 1), ('Niño', '2', 2), ('Niño', '4', 3), ('Niño', '6', 4), ('Niño', '8', 5),
    ('Niño', '10', 6), ('Niño', '12', 7), ('Niño', '14', 8), ('Niño', '16', 9);
