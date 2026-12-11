-- Nodo del beacon físico del proyecto (Arduino HolaMundoIBeacon).
-- UUID = bytes 'E','P','S','G','-','G','T','I',' ','-','O','3',' ',' ',' ',' '
-- Major = 1. El minor es la medición (O3 x100), no la identidad.
SET NAMES utf8mb4;

INSERT INTO NODO_SENSOR (uuid, major, nombre, id_contaminante, id_usuario, estado, activo)
SELECT '45505347-2D47-5449-202D-4F3320202020', 1, 'Beacon-Mari', c.id_contaminante, NULL, 'activo', 1
FROM CONTAMINANTE c
WHERE c.nombre = 'O3'
  AND NOT EXISTS (
    SELECT 1 FROM NODO_SENSOR n
    WHERE LOWER(n.uuid) = '45505347-2d47-5449-202d-4f3320202020'
      AND n.major = 1
  )
LIMIT 1;
