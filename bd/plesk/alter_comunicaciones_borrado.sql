-- Ocultación por usuario (borrado lógico solo para ese usuario).
-- El admin borra el hilo de la BD (CASCADE de mensajes y filas ocultas).
SET NAMES utf8mb4;

CREATE TABLE IF NOT EXISTS COMUNICACION_OCULTA (
  id_hilo    INT UNSIGNED NOT NULL,
  id_usuario INT UNSIGNED NOT NULL,
  ocultado_en DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (id_hilo, id_usuario),
  CONSTRAINT fk_oculta_hilo FOREIGN KEY (id_hilo)
    REFERENCES COMUNICACION_HILO (id_hilo) ON DELETE CASCADE ON UPDATE RESTRICT,
  CONSTRAINT fk_oculta_usuario FOREIGN KEY (id_usuario)
    REFERENCES USUARIO (id_usuario) ON DELETE CASCADE ON UPDATE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
