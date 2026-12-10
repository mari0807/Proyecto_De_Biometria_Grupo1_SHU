-- Asegura sensores 1..100 y deja libres solo los no asignados.

ALTER TABLE NODO_SENSOR MODIFY COLUMN id_usuario INT UNSIGNED NULL;

INSERT INTO NODO_SENSOR (id_nodo, uuid, major, nombre, id_contaminante, id_usuario, estado, activo)
SELECT
  nums.n,
  CONCAT('00000000-0000-4000-9000-', LPAD(HEX(nums.n), 12, '0')),
  nums.n,
  CONCAT('Sensor ', nums.n),
  1 + ((nums.n - 1) % 4),
  NULL,
  'activo',
  1
FROM (
  SELECT (u.n + t.n * 10) + 1 AS n
  FROM (
    SELECT 0 AS n UNION ALL SELECT 1 UNION ALL SELECT 2 UNION ALL SELECT 3 UNION ALL SELECT 4
    UNION ALL SELECT 5 UNION ALL SELECT 6 UNION ALL SELECT 7 UNION ALL SELECT 8 UNION ALL SELECT 9
  ) u
  CROSS JOIN (
    SELECT 0 AS n UNION ALL SELECT 1 UNION ALL SELECT 2 UNION ALL SELECT 3 UNION ALL SELECT 4
    UNION ALL SELECT 5 UNION ALL SELECT 6 UNION ALL SELECT 7 UNION ALL SELECT 8 UNION ALL SELECT 9
  ) t
) nums
WHERE nums.n BETWEEN 1 AND 100
  AND NOT EXISTS (SELECT 1 FROM NODO_SENSOR x WHERE x.id_nodo = nums.n);

UPDATE NODO_SENSOR
   SET activo = 1, estado = 'activo'
 WHERE id_usuario IS NULL;

SELECT
  COUNT(*) AS total_1_100,
  SUM(id_usuario IS NULL) AS libres,
  SUM(id_usuario IS NOT NULL) AS asignados
FROM NODO_SENSOR
WHERE id_nodo BETWEEN 1 AND 100;
