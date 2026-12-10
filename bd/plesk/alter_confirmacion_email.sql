-- Ejecutar en la BD de Plesk si ya existía sin estas columnas (phpMyAdmin).
-- Confirmación de correo + recuperación de contraseña.

ALTER TABLE USUARIO
  ADD COLUMN email_confirmado BOOLEAN NOT NULL DEFAULT FALSE AFTER activo;

ALTER TABLE USUARIO
  ADD COLUMN token_confirmacion CHAR(64) NULL AFTER email_confirmado;

ALTER TABLE USUARIO
  ADD COLUMN token_confirmacion_expira DATETIME NULL AFTER token_confirmacion;

ALTER TABLE USUARIO
  ADD COLUMN token_recuperacion CHAR(64) NULL AFTER token_confirmacion_expira;

ALTER TABLE USUARIO
  ADD COLUMN token_recuperacion_expira DATETIME NULL AFTER token_recuperacion;

-- Si alguna columna ya existía, ignora el error de "Duplicate column" y sigue.

UPDATE USUARIO SET email_confirmado = TRUE WHERE email_confirmado = FALSE AND token_confirmacion IS NULL;

-- Índices únicos (si ya existen, ignora el error).
ALTER TABLE USUARIO ADD UNIQUE KEY uq_usuario_token_confirmacion (token_confirmacion);
ALTER TABLE USUARIO ADD UNIQUE KEY uq_usuario_token_recuperacion (token_recuperacion);
