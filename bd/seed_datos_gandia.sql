-- ============================================================================
-- Datos adicionales de Gandia y Playa de Gandia (H1 + demo del mapa)
-- ----------------------------------------------------------------------------
-- Script ADITIVO e idempotente: no borra usuarios, notificaciones ni
-- comunicaciones. Solo limpia y recrea las estaciones/nodos que él mismo crea.
-- Ejecutar después de bd/plesk/schema.sql, bd/plesk/seed.sql y
-- bd/plesk/estaciones_oficiales.sql.
-- ============================================================================
SET NAMES utf8mb4;
SET time_zone = '+00:00';

SET @id_cliente = (SELECT id_usuario FROM USUARIO WHERE email = 'cliente@email.com');
SET @id_tecnico = (SELECT id_usuario FROM USUARIO WHERE email = 'tecnico@email.com');

-- ----------------------------------------------------------------------------
-- 1) ESTACIONES OFICIALES: Playa de Gandia y centro de Gandia
-- ----------------------------------------------------------------------------
INSERT INTO ESTACION_OFICIAL (nombre, latitud, longitud, fuente) VALUES
  ('Gandia - Playa',  39.000000, -0.165000, 'Generalitat Valenciana'),
  ('Gandia - Centre', 38.967600, -0.180300, 'Generalitat Valenciana')
ON DUPLICATE KEY UPDATE
  latitud  = VALUES(latitud),
  longitud = VALUES(longitud),
  fuente   = VALUES(fuente),
  activa   = TRUE;

SET @est_playa  = (SELECT id_estacion FROM ESTACION_OFICIAL WHERE nombre = 'Gandia - Playa');
SET @est_centre = (SELECT id_estacion FROM ESTACION_OFICIAL WHERE nombre = 'Gandia - Centre');

DELETE FROM MEDICION_OFICIAL
 WHERE id_estacion IN (@est_playa, @est_centre);

-- Series de NO2, PM2.5 y O3: 4 días x 4 franjas horarias.
-- Los valores son una serie de demo realista; la fuente oficial se conserva.
INSERT INTO MEDICION_OFICIAL (id_estacion, id_contaminante, valor, fecha_hora)
SELECT
  e.id_estacion,
  c.id_contaminante,
  ROUND(
    CASE c.nombre
      WHEN 'NO2' THEN
        22 + MOD(DAY(f.fecha), 5) * 3 + (HOUR(f.fecha) - 8)
        + IF(e.nombre = 'Gandia - Playa', -3, 3)
      WHEN 'PM2.5' THEN
        9 + MOD(DAY(f.fecha), 4) * 2 + (HOUR(f.fecha) - 8) * 0.4
        + IF(e.nombre = 'Gandia - Playa', -1, 1)
      ELSE
        40 + (HOUR(f.fecha) - 8) * 3 + MOD(DAY(f.fecha), 3) * 4
        + IF(e.nombre = 'Gandia - Playa', -2, 2)
    END,
    1
  ),
  f.fecha
FROM ESTACION_OFICIAL e
JOIN CONTAMINANTE c ON c.nombre IN ('NO2', 'PM2.5', 'O3')
JOIN (
  SELECT '2026-12-07 08:00:00' AS fecha UNION ALL
  SELECT '2026-12-07 12:00:00' UNION ALL
  SELECT '2026-12-07 16:00:00' UNION ALL
  SELECT '2026-12-07 20:00:00' UNION ALL
  SELECT '2026-12-08 08:00:00' UNION ALL
  SELECT '2026-12-08 12:00:00' UNION ALL
  SELECT '2026-12-08 16:00:00' UNION ALL
  SELECT '2026-12-08 20:00:00' UNION ALL
  SELECT '2026-12-09 08:00:00' UNION ALL
  SELECT '2026-12-09 12:00:00' UNION ALL
  SELECT '2026-12-09 16:00:00' UNION ALL
  SELECT '2026-12-09 20:00:00' UNION ALL
  SELECT '2026-12-10 08:00:00' UNION ALL
  SELECT '2026-12-10 12:00:00' UNION ALL
  SELECT '2026-12-10 16:00:00' UNION ALL
  SELECT '2026-12-10 20:00:00'
) f
WHERE e.nombre IN ('Gandia - Playa', 'Gandia - Centre');

-- ----------------------------------------------------------------------------
-- 2) NODOS PORTADORES: Playa, Paseo Marítimo, Centre y Raval
-- ----------------------------------------------------------------------------
INSERT INTO NODO_SENSOR
  (uuid, major, nombre, id_contaminante, id_usuario, estado, ultima_comunicacion, activo)
VALUES
  ('00000000-0000-4000-d000-000000000301', 301, 'Playa Norte',     4, @id_tecnico, 'activo', UTC_TIMESTAMP(), TRUE),
  ('00000000-0000-4000-d000-000000000302', 302, 'Paseo Marítimo',  2, @id_tecnico, 'activo', UTC_TIMESTAMP(), TRUE),
  ('00000000-0000-4000-d000-000000000303', 303, 'Playa de Gandia', 1, @id_tecnico, 'activo', UTC_TIMESTAMP(), TRUE),
  ('00000000-0000-4000-d000-000000000304', 304, 'Gandia Centre',   3, @id_tecnico, 'activo', UTC_TIMESTAMP(), TRUE),
  ('00000000-0000-4000-d000-000000000305', 305, 'Raval',           2, @id_tecnico, 'activo', UTC_TIMESTAMP(), TRUE),
  ('00000000-0000-4000-d000-000000000306', 306, 'Ruta Playa',      4, @id_tecnico, 'activo', UTC_TIMESTAMP(), TRUE)
ON DUPLICATE KEY UPDATE
  nombre              = VALUES(nombre),
  id_contaminante     = VALUES(id_contaminante),
  id_usuario          = VALUES(id_usuario),
  estado              = 'activo',
  ultima_comunicacion = VALUES(ultima_comunicacion),
  activo              = TRUE;

-- Limpieza idempotente solo de las mediciones de estos nodos.
DELETE m FROM MEDICION m
  JOIN NODO_SENSOR n ON n.id_nodo = m.id_nodo
 WHERE n.uuid IN (
   '00000000-0000-4000-d000-000000000301',
   '00000000-0000-4000-d000-000000000302',
   '00000000-0000-4000-d000-000000000303',
   '00000000-0000-4000-d000-000000000304',
   '00000000-0000-4000-d000-000000000305',
   '00000000-0000-4000-d000-000000000306'
 );

-- 12 lecturas por nodo fijo, una cada 2 h durante las últimas 24 h.
INSERT INTO MEDICION
  (id_nodo, id_contaminante, valor, valor_calibrado, minor_bruto, fecha_hora, latitud, longitud)
SELECT
  n.id_nodo,
  n.id_contaminante,
  ROUND(
    CASE n.id_contaminante
      WHEN 1 THEN 520 + MOD(h.n, 5) * 45 + MOD(h.n, 3) * 5
      WHEN 2 THEN 12 + MOD(h.n, 6) * 2 + MOD(h.n, 2)
      WHEN 3 THEN 35 + MOD(h.n, 7) * 4
      ELSE 30 + MOD(h.n, 8) * 5
    END,
    3
  ),
  NULL,
  NULL,
  DATE_SUB(UTC_TIMESTAMP(), INTERVAL h.n HOUR),
  ROUND(b.lat + (MOD(h.n, 3) - 1) * 0.00025, 6),
  ROUND(b.lon + (MOD(h.n, 4) - 1.5) * 0.00020, 6)
FROM NODO_SENSOR n
JOIN (
  SELECT '00000000-0000-4000-d000-000000000301' AS uuid, 39.001000 AS lat, -0.159000 AS lon UNION ALL
  SELECT '00000000-0000-4000-d000-000000000302', 38.997000, -0.158000 UNION ALL
  SELECT '00000000-0000-4000-d000-000000000303', 38.994000, -0.157000 UNION ALL
  SELECT '00000000-0000-4000-d000-000000000304', 38.967600, -0.180300 UNION ALL
  SELECT '00000000-0000-4000-d000-000000000305', 38.965000, -0.185000
) b ON b.uuid = n.uuid
JOIN (
  SELECT 2 AS n UNION ALL SELECT 4 UNION ALL SELECT 6 UNION ALL SELECT 8
  UNION ALL SELECT 10 UNION ALL SELECT 12 UNION ALL SELECT 14 UNION ALL SELECT 16
  UNION ALL SELECT 18 UNION ALL SELECT 20 UNION ALL SELECT 22 UNION ALL SELECT 24
) h;

-- ----------------------------------------------------------------------------
-- 3) RUTA REALISTA: 30 puntos por el paseo marítimo, cada 2 minutos.
--    Sirve para que «Mis recorridos» muestre un trazado continuo y creíble.
-- ----------------------------------------------------------------------------
INSERT INTO MEDICION
  (id_nodo, id_contaminante, valor, valor_calibrado, minor_bruto, fecha_hora, latitud, longitud)
SELECT
  n.id_nodo,
  n.id_contaminante,
  ROUND(36 + MOD(i.n, 7) * 3 + (i.n / 29.0) * 8, 3),
  NULL,
  NULL,
  DATE_ADD(DATE_SUB(UTC_TIMESTAMP(), INTERVAL 6 HOUR), INTERVAL (i.n * 2) MINUTE),
  ROUND(38.974800 + i.n * 0.000840, 6),
  ROUND(-0.161000 - i.n * 0.000130, 6)
FROM NODO_SENSOR n
JOIN (
  SELECT 0 AS n UNION ALL SELECT 1 UNION ALL SELECT 2 UNION ALL SELECT 3
  UNION ALL SELECT 4 UNION ALL SELECT 5 UNION ALL SELECT 6 UNION ALL SELECT 7
  UNION ALL SELECT 8 UNION ALL SELECT 9 UNION ALL SELECT 10 UNION ALL SELECT 11
  UNION ALL SELECT 12 UNION ALL SELECT 13 UNION ALL SELECT 14 UNION ALL SELECT 15
  UNION ALL SELECT 16 UNION ALL SELECT 17 UNION ALL SELECT 18 UNION ALL SELECT 19
  UNION ALL SELECT 20 UNION ALL SELECT 21 UNION ALL SELECT 22 UNION ALL SELECT 23
  UNION ALL SELECT 24 UNION ALL SELECT 25 UNION ALL SELECT 26 UNION ALL SELECT 27
  UNION ALL SELECT 28 UNION ALL SELECT 29
) i
WHERE n.uuid = '00000000-0000-4000-d000-000000000306';

-- ----------------------------------------------------------------------------
-- 4) Última comunicación coherente con la última medición de cada nodo nuevo.
-- ----------------------------------------------------------------------------
UPDATE NODO_SENSOR n
  JOIN (
    SELECT id_nodo, MAX(fecha_hora) AS ultima
      FROM MEDICION
     GROUP BY id_nodo
  ) m ON m.id_nodo = n.id_nodo
   SET n.ultima_comunicacion = m.ultima
 WHERE n.uuid IN (
   '00000000-0000-4000-d000-000000000301',
   '00000000-0000-4000-d000-000000000302',
   '00000000-0000-4000-d000-000000000303',
   '00000000-0000-4000-d000-000000000304',
   '00000000-0000-4000-d000-000000000305'
 );

-- La ruta es un nodo de demostración del recorrido, no el sensor activo del
-- portador: se deja sin última comunicación para que «Mi sensor» siga mostrando
-- el nodo real del usuario.
UPDATE NODO_SENSOR
   SET ultima_comunicacion = NULL
 WHERE uuid = '00000000-0000-4000-d000-000000000306';

