-- Enlace opcional al hilo de comunicación/incidencia (avisos clicables).
SET NAMES utf8mb4;

ALTER TABLE NOTIFICACION
  ADD COLUMN id_referencia INT UNSIGNED NULL DEFAULT NULL AFTER mensaje,
  ADD KEY idx_notificacion_referencia (id_referencia);
