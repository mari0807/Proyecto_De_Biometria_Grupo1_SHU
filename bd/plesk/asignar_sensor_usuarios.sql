-- Vincula sensores libres de NODO_SENSOR a no-admins sin sensor.
-- No crea tablas ni sensores nuevos: solo UPDATE de id_usuario.
-- Ejecutar en Plesk después de alter_nodo_sin_usuario.sql si aplica.

UPDATE NODO_SENSOR n
INNER JOIN (
  SELECT libres.id_nodo, usuarios.id_usuario
  FROM (
    SELECT id_nodo,
           ROW_NUMBER() OVER (ORDER BY id_nodo) AS rn
      FROM NODO_SENSOR
     WHERE id_usuario IS NULL
       AND activo = TRUE
  ) libres
  INNER JOIN (
    SELECT u.id_usuario,
           ROW_NUMBER() OVER (ORDER BY u.id_usuario) AS rn
      FROM USUARIO u
      JOIN ROLES r ON r.id_rol = u.id_rol
      LEFT JOIN NODO_SENSOR nx
        ON nx.id_usuario = u.id_usuario AND nx.activo = TRUE
     WHERE r.nombre <> 'admin'
       AND u.activo = TRUE
       AND nx.id_nodo IS NULL
  ) usuarios ON usuarios.rn = libres.rn
) mapa ON mapa.id_nodo = n.id_nodo
SET n.id_usuario = mapa.id_usuario;
