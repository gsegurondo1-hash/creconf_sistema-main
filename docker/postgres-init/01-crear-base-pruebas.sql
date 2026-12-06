-- Se ejecuta SOLO la primera vez que Docker crea el volumen de datos.
-- Crea la base aparte que usan las pruebas de integracion (*IT.java),
-- para que las pruebas nunca toquen los datos de desarrollo (creconf).
CREATE DATABASE creconf_test OWNER creconf_user;
