-- Hilos y mensajes de comunicaciones (Plesk / BD existente)
SET NAMES utf8mb4;

CREATE TABLE IF NOT EXISTS COMUNICACION_HILO (
  id_hilo        INT UNSIGNED  NOT NULL AUTO_INCREMENT,
  asunto         VARCHAR(200)  NOT NULL,
  alcance        VARCHAR(20)   NOT NULL DEFAULT 'usuario',
  id_usuario     INT UNSIGNED  NULL,
  id_creador     INT UNSIGNED  NOT NULL,
  estado         VARCHAR(20)   NOT NULL DEFAULT 'abierto',
  creado_en      DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP,
  actualizado_en DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (id_hilo),
  KEY idx_hilo_usuario_fecha (id_usuario, actualizado_en),
  KEY idx_hilo_alcance_fecha (alcance, actualizado_en),
  CONSTRAINT fk_hilo_usuario FOREIGN KEY (id_usuario)
    REFERENCES USUARIO (id_usuario) ON DELETE SET NULL ON UPDATE RESTRICT,
  CONSTRAINT fk_hilo_creador FOREIGN KEY (id_creador)
    REFERENCES USUARIO (id_usuario) ON DELETE RESTRICT ON UPDATE RESTRICT,
  CONSTRAINT ck_hilo_alcance CHECK (alcance IN ('usuario', 'todos')),
  CONSTRAINT ck_hilo_estado CHECK (estado IN ('abierto', 'cerrado'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS COMUNICACION_MENSAJE (
  id_mensaje INT UNSIGNED NOT NULL AUTO_INCREMENT,
  id_hilo    INT UNSIGNED NOT NULL,
  id_autor   INT UNSIGNED NOT NULL,
  cuerpo     TEXT         NOT NULL,
  creado_en  DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (id_mensaje),
  KEY idx_mensaje_hilo_fecha (id_hilo, creado_en),
  CONSTRAINT fk_mensaje_hilo FOREIGN KEY (id_hilo)
    REFERENCES COMUNICACION_HILO (id_hilo) ON DELETE CASCADE ON UPDATE RESTRICT,
  CONSTRAINT fk_mensaje_autor FOREIGN KEY (id_autor)
    REFERENCES USUARIO (id_usuario) ON DELETE RESTRICT ON UPDATE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- Bandeja: ocultar solo para un usuario/admin (no borra el hilo de la BD).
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
