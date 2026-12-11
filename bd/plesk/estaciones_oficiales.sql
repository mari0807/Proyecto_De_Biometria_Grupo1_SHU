-- H1: estaciones oficiales y sus mediciones (datos de ejemplo realistas).
-- Ejecutar entero en phpMyAdmin. Es idempotente.
SET NAMES utf8mb4;

CREATE TABLE IF NOT EXISTS ESTACION_OFICIAL (
  id_estacion INT UNSIGNED AUTO_INCREMENT,
  nombre      VARCHAR(100) NOT NULL,
  latitud     DECIMAL(9,6) NOT NULL,
  longitud    DECIMAL(9,6) NOT NULL,
  fuente      VARCHAR(120) NULL,
  activa      BOOLEAN      NOT NULL DEFAULT TRUE,
  fecha_alta  DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (id_estacion),
  UNIQUE KEY uq_estacion_nombre (nombre),
  CONSTRAINT ck_estacion_latitud CHECK (latitud BETWEEN -90 AND 90),
  CONSTRAINT ck_estacion_longitud CHECK (longitud BETWEEN -180 AND 180)
) ENGINE=InnoDB;

CREATE TABLE IF NOT EXISTS MEDICION_OFICIAL (
  id_medicion_oficial BIGINT UNSIGNED AUTO_INCREMENT,
  id_estacion         INT UNSIGNED    NOT NULL,
  id_contaminante     INT UNSIGNED    NOT NULL,
  valor               DECIMAL(10,3)   NOT NULL,
  fecha_hora          DATETIME        NOT NULL,
  PRIMARY KEY (id_medicion_oficial),
  UNIQUE KEY uq_oficial_estacion_cont_fecha (id_estacion, id_contaminante, fecha_hora),
  KEY idx_oficial_estacion_fecha (id_estacion, fecha_hora),
  KEY idx_oficial_contaminante_fecha (id_contaminante, fecha_hora),
  CONSTRAINT fk_oficial_estacion FOREIGN KEY (id_estacion)
    REFERENCES ESTACION_OFICIAL (id_estacion) ON DELETE CASCADE ON UPDATE RESTRICT,
  CONSTRAINT fk_oficial_contaminante FOREIGN KEY (id_contaminante)
    REFERENCES CONTAMINANTE (id_contaminante) ON DELETE RESTRICT ON UPDATE RESTRICT,
  CONSTRAINT ck_oficial_valor CHECK (valor >= 0)
) ENGINE=InnoDB;

INSERT INTO ESTACION_OFICIAL (nombre, latitud, longitud, fuente)
SELECT * FROM (
  SELECT 'Gandia - Av. de la Mar' AS nombre, 38.974500 AS latitud, -0.161000 AS longitud,
         'Generalitat Valenciana' AS fuente
  UNION ALL SELECT 'Gandia - Grau', 38.980200, -0.157500, 'Generalitat Valenciana'
  UNION ALL SELECT 'Valencia - Viveros', 39.479000, -0.369000, 'Generalitat Valenciana'
) AS nuevas
WHERE NOT EXISTS (SELECT 1 FROM ESTACION_OFICIAL e WHERE e.nombre = nuevas.nombre);

INSERT IGNORE INTO MEDICION_OFICIAL (id_estacion, id_contaminante, valor, fecha_hora)
SELECT e.id_estacion, c.id_contaminante, v.valor, v.fecha
FROM ESTACION_OFICIAL e
JOIN CONTAMINANTE c ON c.nombre = 'NO2'
CROSS JOIN (
  SELECT 24 AS valor, '2026-12-10 08:00:00' AS fecha UNION ALL
  SELECT 28, '2026-12-10 10:00:00' UNION ALL
  SELECT 35, '2026-12-10 12:00:00' UNION ALL
  SELECT 42, '2026-12-10 14:00:00' UNION ALL
  SELECT 38, '2026-12-10 16:00:00' UNION ALL
  SELECT 31, '2026-12-10 18:00:00' UNION ALL
  SELECT 26, '2026-12-10 20:00:00' UNION ALL
  SELECT 22, '2026-12-10 22:00:00'
) v
WHERE e.nombre = 'Gandia - Av. de la Mar';

INSERT IGNORE INTO MEDICION_OFICIAL (id_estacion, id_contaminante, valor, fecha_hora)
SELECT e.id_estacion, c.id_contaminante, v.valor, v.fecha
FROM ESTACION_OFICIAL e
JOIN CONTAMINANTE c ON c.nombre = 'PM2.5'
CROSS JOIN (
  SELECT 12 AS valor, '2026-12-10 08:00:00' AS fecha UNION ALL
  SELECT 15, '2026-12-10 10:00:00' UNION ALL
  SELECT 18, '2026-12-10 12:00:00' UNION ALL
  SELECT 22, '2026-12-10 14:00:00' UNION ALL
  SELECT 20, '2026-12-10 16:00:00' UNION ALL
  SELECT 17, '2026-12-10 18:00:00' UNION ALL
  SELECT 14, '2026-12-10 20:00:00' UNION ALL
  SELECT 11, '2026-12-10 22:00:00'
) v
WHERE e.nombre = 'Gandia - Grau';

INSERT IGNORE INTO MEDICION_OFICIAL (id_estacion, id_contaminante, valor, fecha_hora)
SELECT e.id_estacion, c.id_contaminante, v.valor, v.fecha
FROM ESTACION_OFICIAL e
JOIN CONTAMINANTE c ON c.nombre = 'O3'
CROSS JOIN (
  SELECT 45 AS valor, '2026-12-10 08:00:00' AS fecha UNION ALL
  SELECT 52, '2026-12-10 10:00:00' UNION ALL
  SELECT 61, '2026-12-10 12:00:00' UNION ALL
  SELECT 70, '2026-12-10 14:00:00' UNION ALL
  SELECT 74, '2026-12-10 16:00:00' UNION ALL
  SELECT 66, '2026-12-10 18:00:00' UNION ALL
  SELECT 55, '2026-12-10 20:00:00' UNION ALL
  SELECT 48, '2026-12-10 22:00:00'
) v
WHERE e.nombre = 'Valencia - Viveros';
