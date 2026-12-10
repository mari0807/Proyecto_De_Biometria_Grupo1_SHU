-- Sensores sin asignar: id_usuario NULL hasta el registro del portador.
-- Ejecutar en Plesk antes de exigir ID de sensor en /api/registro.

ALTER TABLE NODO_SENSOR
  MODIFY COLUMN id_usuario INT UNSIGNED NULL;

-- Quitar FK antigua (nombre típico) y recrearla con ON DELETE SET NULL.
-- Si el nombre difiere en tu BD, ajústalo con SHOW CREATE TABLE NODO_SENSOR;
ALTER TABLE NODO_SENSOR DROP FOREIGN KEY fk_nodo_usuario;
ALTER TABLE NODO_SENSOR
  ADD CONSTRAINT fk_nodo_usuario FOREIGN KEY (id_usuario)
    REFERENCES USUARIO (id_usuario) ON DELETE SET NULL ON UPDATE RESTRICT;
