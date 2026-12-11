<?php

declare(strict_types=1);

namespace QueAire\Database;

use PDO;

final class MedicionRepositorio implements RepositorioMediciones
{
    private const SIN_DATOS = 'sin_datos';
    private const COLOR_SIN_DATOS = '#95A5A6';

    public function __construct(private PDO $pdo)
    {
    }

    public function puntosMapa(): array
    {
        $stmt = $this->pdo->query(
            'SELECT n.id_nodo, n.nombre,
                    m.latitud, m.longitud, m.valor, m.valor_calibrado, m.fecha_hora,
                    c.nombre AS contaminante, c.unidad_medida AS unidad,
                    u.categoria, u.color
             FROM NODO_SENSOR n
             JOIN CONTAMINANTE c ON c.id_contaminante = n.id_contaminante
             JOIN MEDICION m ON m.id_nodo = n.id_nodo
               AND m.id_contaminante = n.id_contaminante
               AND m.fecha_hora = (
                     SELECT MAX(m2.fecha_hora)
                     FROM MEDICION m2
                     WHERE m2.id_nodo = n.id_nodo
                       AND m2.id_contaminante = n.id_contaminante)
             LEFT JOIN UMBRAL u ON u.id_contaminante = m.id_contaminante
               AND COALESCE(m.valor_calibrado, m.valor) >= u.valor_desde
               AND (u.valor_hasta IS NULL OR COALESCE(m.valor_calibrado, m.valor) < u.valor_hasta)
             WHERE n.activo = TRUE
             ORDER BY n.id_nodo ASC'
        );
        $filas = $stmt === false ? [] : $stmt->fetchAll();

        $puntos = [];
        foreach ($filas as $fila) {
            $puntos[] = [
                'id_nodo' => (int) $fila['id_nodo'],
                'nombre' => (string) ($fila['nombre'] ?? ''),
                'latitud' => (float) $fila['latitud'],
                'longitud' => (float) $fila['longitud'],
                'contaminante' => (string) $fila['contaminante'],
                'unidad' => (string) $fila['unidad'],
                'valor' => $fila['valor_calibrado'] === null
                    ? (float) $fila['valor']
                    : (float) $fila['valor_calibrado'],
                'valor_bruto' => (float) $fila['valor'],
                'categoria' => (string) ($fila['categoria'] ?? self::SIN_DATOS),
                'color' => (string) ($fila['color'] ?? self::COLOR_SIN_DATOS),
                'fecha_hora' => (string) $fila['fecha_hora'],
            ];
        }

        return $puntos;
    }

    public function puntosOficiales(): array
    {
        $stmt = $this->pdo->query(
            'SELECT e.id_estacion, e.nombre, e.fuente, e.latitud, e.longitud,
                    m.valor, m.fecha_hora,
                    c.nombre AS contaminante, c.unidad_medida AS unidad,
                    u.categoria, u.color
             FROM ESTACION_OFICIAL e
             JOIN MEDICION_OFICIAL m ON m.id_medicion_oficial = (
                   SELECT m2.id_medicion_oficial
                   FROM MEDICION_OFICIAL m2
                   WHERE m2.id_estacion = e.id_estacion
                   ORDER BY m2.fecha_hora DESC, m2.id_medicion_oficial DESC
                   LIMIT 1)
             JOIN CONTAMINANTE c ON c.id_contaminante = m.id_contaminante
             LEFT JOIN UMBRAL u ON u.id_contaminante = m.id_contaminante
               AND m.valor >= u.valor_desde
               AND (u.valor_hasta IS NULL OR m.valor < u.valor_hasta)
             WHERE e.activa = TRUE
             ORDER BY e.id_estacion ASC'
        );
        $filas = $stmt === false ? [] : $stmt->fetchAll();

        $puntos = [];
        foreach ($filas as $fila) {
            $puntos[] = [
                'origen' => 'oficial',
                'id_estacion' => (int) $fila['id_estacion'],
                'nombre' => (string) ($fila['nombre'] ?? ''),
                'fuente' => (string) ($fila['fuente'] ?? ''),
                'latitud' => (float) $fila['latitud'],
                'longitud' => (float) $fila['longitud'],
                'contaminante' => (string) $fila['contaminante'],
                'unidad' => (string) $fila['unidad'],
                'valor' => (float) $fila['valor'],
                'categoria' => (string) ($fila['categoria'] ?? self::SIN_DATOS),
                'color' => (string) ($fila['color'] ?? self::COLOR_SIN_DATOS),
                'fecha_hora' => (string) $fila['fecha_hora'],
            ];
        }

        return $puntos;
    }

    public function detalleEstacionOficial(int $idEstacion, int $limite): ?array
    {
        $stmt = $this->pdo->prepare(
            'SELECT id_estacion, nombre, fuente, latitud, longitud
             FROM ESTACION_OFICIAL
             WHERE id_estacion = ? AND activa = TRUE
             LIMIT 1'
        );
        $stmt->execute([$idEstacion]);
        $estacion = $stmt->fetch();
        if ($estacion === false) {
            return null;
        }

        $stmt = $this->pdo->prepare(
            'SELECT m.valor, m.fecha_hora, m.id_contaminante,
                    c.nombre AS contaminante, c.unidad_medida AS unidad,
                    u.categoria, u.color
             FROM MEDICION_OFICIAL m
             JOIN CONTAMINANTE c ON c.id_contaminante = m.id_contaminante
             LEFT JOIN UMBRAL u ON u.id_contaminante = m.id_contaminante
               AND m.valor >= u.valor_desde
               AND (u.valor_hasta IS NULL OR m.valor < u.valor_hasta)
             WHERE m.id_estacion = ?
             ORDER BY m.fecha_hora DESC, m.id_medicion_oficial DESC
             LIMIT 1'
        );
        $stmt->execute([$idEstacion]);
        $ultima = $stmt->fetch();

        $actual = null;
        $historial = [];
        $contaminante = '';
        $unidad = '';
        if ($ultima !== false) {
            $contaminante = (string) $ultima['contaminante'];
            $unidad = (string) $ultima['unidad'];
            $actual = [
                'valor' => (float) $ultima['valor'],
                'categoria' => (string) ($ultima['categoria'] ?? self::SIN_DATOS),
                'color' => (string) ($ultima['color'] ?? self::COLOR_SIN_DATOS),
                'fecha_hora' => (string) $ultima['fecha_hora'],
            ];

            $limite = max(1, min($limite, 500));
            $stmt = $this->pdo->prepare(
                'SELECT m.fecha_hora, m.valor,
                        u.categoria, u.color
                 FROM MEDICION_OFICIAL m
                 LEFT JOIN UMBRAL u ON u.id_contaminante = m.id_contaminante
                   AND m.valor >= u.valor_desde
                   AND (u.valor_hasta IS NULL OR m.valor < u.valor_hasta)
                 WHERE m.id_estacion = ? AND m.id_contaminante = ?
                 ORDER BY m.fecha_hora DESC, m.id_medicion_oficial DESC
                 LIMIT ' . $limite
            );
            $stmt->execute([$idEstacion, (int) $ultima['id_contaminante']]);
            $historial = [];
            foreach (array_reverse($stmt->fetchAll()) as $fila) {
                $historial[] = [
                    'fecha_hora' => (string) $fila['fecha_hora'],
                    'valor' => (float) $fila['valor'],
                    'categoria' => (string) ($fila['categoria'] ?? self::SIN_DATOS),
                    'color' => (string) ($fila['color'] ?? self::COLOR_SIN_DATOS),
                ];
            }
        }

        return [
            'id_estacion' => (int) $estacion['id_estacion'],
            'nombre' => (string) $estacion['nombre'],
            'fuente' => (string) ($estacion['fuente'] ?? ''),
            'latitud' => (float) $estacion['latitud'],
            'longitud' => (float) $estacion['longitud'],
            'contaminante' => $contaminante,
            'unidad' => $unidad,
            'actual' => $actual,
            'historial' => $historial,
        ];
    }

    public function buscarNodo(int $idNodo): ?array
    {
        $stmt = $this->pdo->prepare(
            'SELECT n.id_nodo, n.nombre, n.estado,
                    c.nombre AS contaminante, c.unidad_medida AS unidad,
                    m.latitud, m.longitud
             FROM NODO_SENSOR n
             JOIN CONTAMINANTE c ON c.id_contaminante = n.id_contaminante
             LEFT JOIN MEDICION m ON m.id_nodo = n.id_nodo
               AND m.id_contaminante = n.id_contaminante
               AND m.fecha_hora = (
                     SELECT MAX(m2.fecha_hora)
                     FROM MEDICION m2
                     WHERE m2.id_nodo = n.id_nodo
                       AND m2.id_contaminante = n.id_contaminante)
             WHERE n.id_nodo = ? AND n.activo = TRUE
             LIMIT 1'
        );
        $stmt->execute([$idNodo]);
        $fila = $stmt->fetch();
        if ($fila === false) {
            return null;
        }

        return [
            'id_nodo' => (int) $fila['id_nodo'],
            'nombre' => (string) ($fila['nombre'] ?? ''),
            'estado' => (string) $fila['estado'],
            'contaminante' => (string) $fila['contaminante'],
            'unidad' => (string) $fila['unidad'],
            'latitud' => $fila['latitud'] === null ? null : (float) $fila['latitud'],
            'longitud' => $fila['longitud'] === null ? null : (float) $fila['longitud'],
        ];
    }

    public function ultimaMedicion(int $idNodo): ?array
    {
        $stmt = $this->pdo->prepare(
            'SELECT m.valor, m.valor_calibrado, m.fecha_hora, u.categoria, u.color
             FROM MEDICION m
             LEFT JOIN UMBRAL u ON u.id_contaminante = m.id_contaminante
               AND COALESCE(m.valor_calibrado, m.valor) >= u.valor_desde
               AND (u.valor_hasta IS NULL OR COALESCE(m.valor_calibrado, m.valor) < u.valor_hasta)
             WHERE m.id_nodo = ?
             ORDER BY m.fecha_hora DESC
             LIMIT 1'
        );
        $stmt->execute([$idNodo]);
        $fila = $stmt->fetch();
        if ($fila === false) {
            return null;
        }

        return [
            'valor' => $fila['valor_calibrado'] === null
                ? (float) $fila['valor']
                : (float) $fila['valor_calibrado'],
            'valor_bruto' => (float) $fila['valor'],
            'categoria' => (string) ($fila['categoria'] ?? self::SIN_DATOS),
            'color' => (string) ($fila['color'] ?? self::COLOR_SIN_DATOS),
            'fecha_hora' => (string) $fila['fecha_hora'],
        ];
    }

    public function historial(int $idNodo, int $limite): array
    {
        $limite = max(1, min($limite, 500));
        $stmt = $this->pdo->prepare(
            'SELECT m.valor, m.valor_calibrado, m.fecha_hora, u.categoria, u.color
             FROM MEDICION m
             LEFT JOIN UMBRAL u ON u.id_contaminante = m.id_contaminante
               AND COALESCE(m.valor_calibrado, m.valor) >= u.valor_desde
               AND (u.valor_hasta IS NULL OR COALESCE(m.valor_calibrado, m.valor) < u.valor_hasta)
             WHERE m.id_nodo = ?
             ORDER BY m.fecha_hora DESC
             LIMIT ' . $limite
        );
        $stmt->execute([$idNodo]);
        $filas = $stmt->fetchAll();

        $historial = [];
        foreach ($filas as $fila) {
            $historial[] = [
                'fecha_hora' => (string) $fila['fecha_hora'],
                'valor' => $fila['valor_calibrado'] === null
                    ? (float) $fila['valor']
                    : (float) $fila['valor_calibrado'],
                'valor_bruto' => (float) $fila['valor'],
                'categoria' => (string) ($fila['categoria'] ?? self::SIN_DATOS),
                'color' => (string) ($fila['color'] ?? self::COLOR_SIN_DATOS),
            ];
        }

        return array_reverse($historial);
    }

    public function diasRecorridos(int $idUsuario): array
    {
        $stmt = $this->pdo->prepare(
            'SELECT DISTINCT DATE(m.fecha_hora) AS dia
             FROM MEDICION m
             JOIN NODO_SENSOR n ON n.id_nodo = m.id_nodo
             WHERE n.id_usuario = ?
             ORDER BY dia DESC'
        );
        $stmt->execute([$idUsuario]);
        $filas = $stmt->fetchAll();

        $dias = [];
        foreach ($filas as $fila) {
            $dias[] = (string) $fila['dia'];
        }

        return $dias;
    }

    public function medicionesRecorridos(int $idUsuario, ?string $desde, ?string $hasta): array
    {
        $sql = 'SELECT m.id_medicion, m.id_nodo, n.nombre AS nombre_nodo,
                       m.valor, m.valor_calibrado, m.fecha_hora, m.latitud, m.longitud,
                       c.nombre AS contaminante, c.unidad_medida AS unidad,
                       u.categoria, u.color
                FROM MEDICION m
                JOIN NODO_SENSOR n ON n.id_nodo = m.id_nodo
                JOIN CONTAMINANTE c ON c.id_contaminante = m.id_contaminante
                LEFT JOIN UMBRAL u ON u.id_contaminante = m.id_contaminante
                  AND COALESCE(m.valor_calibrado, m.valor) >= u.valor_desde
                  AND (u.valor_hasta IS NULL OR COALESCE(m.valor_calibrado, m.valor) < u.valor_hasta)
                WHERE n.id_usuario = ?';
        $params = [$idUsuario];
        if ($desde !== null) {
            $sql .= ' AND m.fecha_hora >= ?';
            $params[] = $desde;
        }
        if ($hasta !== null) {
            $sql .= ' AND m.fecha_hora <= ?';
            $params[] = $hasta;
        }
        $sql .= ' ORDER BY m.fecha_hora ASC, m.id_medicion ASC';

        $stmt = $this->pdo->prepare($sql);
        $stmt->execute($params);
        $filas = $stmt->fetchAll();

        $puntos = [];
        foreach ($filas as $fila) {
            $puntos[] = [
                'id_medicion' => (int) $fila['id_medicion'],
                'id_nodo' => (int) $fila['id_nodo'],
                'nombre_nodo' => (string) ($fila['nombre_nodo'] ?? ''),
                'valor' => $fila['valor_calibrado'] === null
                    ? (float) $fila['valor']
                    : (float) $fila['valor_calibrado'],
                'valor_bruto' => (float) $fila['valor'],
                'fecha_hora' => (string) $fila['fecha_hora'],
                'latitud' => (float) $fila['latitud'],
                'longitud' => (float) $fila['longitud'],
                'contaminante' => (string) $fila['contaminante'],
                'unidad' => (string) $fila['unidad'],
                'categoria' => (string) ($fila['categoria'] ?? self::SIN_DATOS),
                'color' => (string) ($fila['color'] ?? self::COLOR_SIN_DATOS),
            ];
        }

        return $puntos;
    }

    public function sensorDelUsuario(int $idUsuario): ?array
    {
        $stmt = $this->pdo->prepare(
            'SELECT n.id_nodo, n.uuid, n.major, n.nombre, n.estado, n.ultima_comunicacion,
                    c.nombre AS contaminante, c.unidad_medida AS unidad
             FROM NODO_SENSOR n
             JOIN CONTAMINANTE c ON c.id_contaminante = n.id_contaminante
             WHERE n.id_usuario = ? AND n.activo = TRUE
             ORDER BY (n.ultima_comunicacion IS NULL) ASC,
                      n.ultima_comunicacion DESC,
                      n.id_nodo DESC
             LIMIT 1'
        );
        $stmt->execute([$idUsuario]);
        $fila = $stmt->fetch();
        if ($fila === false) {
            return null;
        }

        return [
            'id_nodo' => (int) $fila['id_nodo'],
            'uuid' => (string) $fila['uuid'],
            'major' => (int) $fila['major'],
            'nombre' => (string) ($fila['nombre'] ?? ''),
            'estado' => (string) ($fila['estado'] ?? ''),
            'ultima_comunicacion' => $fila['ultima_comunicacion'] === null
                ? null
                : (string) $fila['ultima_comunicacion'],
            'contaminante' => (string) $fila['contaminante'],
            'unidad' => (string) $fila['unidad'],
        ];
    }

    public function sensorLibre(int $idNodo): ?array
    {
        if ($idNodo < 1) {
            return null;
        }
        $stmt = $this->pdo->prepare(
            'SELECT id_nodo, nombre, estado, activo, id_usuario
             FROM NODO_SENSOR
             WHERE id_nodo = ?
             LIMIT 1'
        );
        $stmt->execute([$idNodo]);
        $fila = $stmt->fetch();
        if ($fila === false) {
            return null;
        }
        if (!(bool) $fila['activo']) {
            return ['id_nodo' => (int) $fila['id_nodo'], 'error' => 'inactivo'];
        }
        if ($fila['id_usuario'] !== null && (int) $fila['id_usuario'] > 0) {
            return ['id_nodo' => (int) $fila['id_nodo'], 'error' => 'ocupado'];
        }

        return [
            'id_nodo' => (int) $fila['id_nodo'],
            'nombre' => (string) ($fila['nombre'] ?? ''),
            'estado' => (string) ($fila['estado'] ?? ''),
        ];
    }

    public function asignarSensor(int $idNodo, int $idUsuario): bool
    {
        if ($idNodo < 1 || $idUsuario < 1) {
            return false;
        }
        $stmt = $this->pdo->prepare(
            'UPDATE NODO_SENSOR
             SET id_usuario = ?
             WHERE id_nodo = ? AND activo = TRUE AND id_usuario IS NULL'
        );
        $stmt->execute([$idUsuario, $idNodo]);

        return $stmt->rowCount() > 0;
    }

    public function buscarNodoPorIdentidad(string $uuid, int $major): ?array
    {
        $uuid = strtolower(trim($uuid));
        if ($uuid === '' || $major < 1) {
            return null;
        }
        $stmt = $this->pdo->prepare(
            'SELECT n.id_nodo, n.nombre, n.estado, n.activo, n.id_usuario,
                    n.id_contaminante, n.ultima_comunicacion,
                    c.nombre AS contaminante, c.unidad_medida AS unidad
             FROM NODO_SENSOR n
             JOIN CONTAMINANTE c ON c.id_contaminante = n.id_contaminante
             WHERE LOWER(n.uuid) = ? AND n.major = ?
             LIMIT 1'
        );
        $stmt->execute([$uuid, $major]);
        $fila = $stmt->fetch();
        if ($fila === false) {
            return null;
        }

        return [
            'id_nodo' => (int) $fila['id_nodo'],
            'nombre' => (string) ($fila['nombre'] ?? ''),
            'estado' => (string) ($fila['estado'] ?? ''),
            'activo' => (bool) $fila['activo'],
            'id_usuario' => $fila['id_usuario'] === null ? null : (int) $fila['id_usuario'],
            'id_contaminante' => (int) $fila['id_contaminante'],
            'ultima_comunicacion' => $fila['ultima_comunicacion'] === null
                ? null
                : (string) $fila['ultima_comunicacion'],
            'contaminante' => (string) $fila['contaminante'],
            'unidad' => (string) $fila['unidad'],
        ];
    }

    public function insertarMedicion(
        int $idNodo,
        int $idContaminante,
        float $valor,
        ?float $valorCalibrado,
        ?int $minorBruto,
        string $fechaHora,
        float $latitud,
        float $longitud
    ): int {
        $stmt = $this->pdo->prepare(
            'INSERT INTO MEDICION
                (id_nodo, id_contaminante, valor, valor_calibrado, minor_bruto,
                 fecha_hora, latitud, longitud)
             VALUES (?, ?, ?, ?, ?, ?, ?, ?)'
        );
        $stmt->execute([
            $idNodo,
            $idContaminante,
            $valor,
            $valorCalibrado,
            $minorBruto,
            $fechaHora,
            $latitud,
            $longitud,
        ]);

        return (int) $this->pdo->lastInsertId();
    }

    public function ultimaCalibrada(int $idNodo, int $idContaminante): ?float
    {
        $stmt = $this->pdo->prepare(
            'SELECT valor_calibrado FROM MEDICION
             WHERE id_nodo = ? AND id_contaminante = ?
             ORDER BY fecha_hora DESC, id_medicion DESC
             LIMIT 1'
        );
        $stmt->execute([$idNodo, $idContaminante]);
        $valor = $stmt->fetchColumn();

        return $valor === false || $valor === null ? null : (float) $valor;
    }

    public function buscarMedicionIdPorClave(
        int $idNodo,
        int $idContaminante,
        string $fechaHora
    ): ?int {
        $stmt = $this->pdo->prepare(
            'SELECT id_medicion FROM MEDICION
             WHERE id_nodo = ? AND id_contaminante = ? AND fecha_hora = ?
             LIMIT 1'
        );
        $stmt->execute([$idNodo, $idContaminante, $fechaHora]);
        $id = $stmt->fetchColumn();

        return $id === false ? null : (int) $id;
    }

    public function actualizarUltimaComunicacion(int $idNodo, string $fechaHora): void
    {
        $stmt = $this->pdo->prepare(
            'UPDATE NODO_SENSOR
                SET ultima_comunicacion = ?
              WHERE id_nodo = ?'
        );
        $stmt->execute([$fechaHora, $idNodo]);
    }

    public function desasignarSensor(int $idNodo, int $idUsuario): bool
    {
        if ($idNodo < 1 || $idUsuario < 1) {
            return false;
        }
        $stmt = $this->pdo->prepare(
            'UPDATE NODO_SENSOR
             SET id_usuario = NULL
             WHERE id_nodo = ? AND id_usuario = ? AND activo = TRUE'
        );
        $stmt->execute([$idNodo, $idUsuario]);

        return $stmt->rowCount() > 0;
    }

    public function buscarNodoAdmin(int $idNodo): ?array
    {
        $stmt = $this->pdo->prepare(
            'SELECT id_nodo, uuid, major, nombre, id_contaminante, id_usuario,
                    estado, activo, ultima_comunicacion
             FROM NODO_SENSOR
             WHERE id_nodo = ?
             LIMIT 1'
        );
        $stmt->execute([$idNodo]);
        $fila = $stmt->fetch();
        if ($fila === false) {
            return null;
        }

        return [
            'id_nodo' => (int) $fila['id_nodo'],
            'uuid' => (string) $fila['uuid'],
            'major' => (int) $fila['major'],
            'nombre' => (string) ($fila['nombre'] ?? ''),
            'id_contaminante' => (int) $fila['id_contaminante'],
            'id_usuario' => $fila['id_usuario'] === null ? null : (int) $fila['id_usuario'],
            'estado' => (string) $fila['estado'],
            'activo' => (bool) $fila['activo'],
            'ultima_comunicacion' => $fila['ultima_comunicacion'] === null
                ? null
                : (string) $fila['ultima_comunicacion'],
        ];
    }

    public function crearNodo(
        string $uuid,
        int $major,
        string $nombre,
        int $idContaminante,
        ?int $idUsuario,
        string $estado,
        bool $activo
    ): int {
        $stmt = $this->pdo->prepare(
            'INSERT INTO NODO_SENSOR
                (uuid, major, nombre, id_contaminante, id_usuario, estado, activo)
             VALUES (?, ?, ?, ?, ?, ?, ?)'
        );
        $stmt->execute([
            strtolower(trim($uuid)),
            $major,
            $nombre,
            $idContaminante,
            $idUsuario,
            $estado,
            $activo ? 1 : 0,
        ]);

        return (int) $this->pdo->lastInsertId();
    }

    public function actualizarNodo(
        int $idNodo,
        string $nombre,
        int $idContaminante,
        ?int $idUsuario,
        string $estado,
        bool $activo
    ): bool {
        $stmt = $this->pdo->prepare(
            'UPDATE NODO_SENSOR
                SET nombre = ?, id_contaminante = ?, id_usuario = ?,
                    estado = ?, activo = ?
              WHERE id_nodo = ?'
        );
        $stmt->execute([
            $nombre,
            $idContaminante,
            $idUsuario,
            $estado,
            $activo ? 1 : 0,
            $idNodo,
        ]);

        return $stmt->rowCount() > 0;
    }

    public function desactivarNodo(int $idNodo): bool
    {
        $stmt = $this->pdo->prepare(
            'UPDATE NODO_SENSOR SET activo = FALSE WHERE id_nodo = ? AND activo = TRUE'
        );
        $stmt->execute([$idNodo]);

        return $stmt->rowCount() > 0;
    }

    public function listarContaminantes(): array
    {
        $stmt = $this->pdo->query(
            'SELECT id_contaminante, nombre, unidad_medida
             FROM CONTAMINANTE
             ORDER BY id_contaminante'
        );

        $salida = [];
        foreach ($stmt->fetchAll() as $fila) {
            $salida[] = [
                'id_contaminante' => (int) $fila['id_contaminante'],
                'nombre' => (string) $fila['nombre'],
                'unidad_medida' => (string) $fila['unidad_medida'],
            ];
        }

        return $salida;
    }

    public function eliminarMedicion(int $idMedicion): bool
    {
        if ($idMedicion < 1) {
            return false;
        }
        $stmt = $this->pdo->prepare('DELETE FROM MEDICION WHERE id_medicion = ?');
        $stmt->execute([$idMedicion]);

        return $stmt->rowCount() > 0;
    }

    public function listarEstadoNodos(): array
    {
        $stmt = $this->pdo->query(
            'SELECT n.id_nodo, n.uuid, n.major, n.nombre, n.id_contaminante, n.id_usuario,
                    n.estado, n.activo, n.ultima_comunicacion,
                    m.latitud, m.longitud,
                    u.nombre AS portador_nombre, u.apellidos AS portador_apellidos, u.email AS portador_email
             FROM NODO_SENSOR n
             LEFT JOIN USUARIO u ON u.id_usuario = n.id_usuario
             LEFT JOIN MEDICION m ON m.id_nodo = n.id_nodo
               AND m.fecha_hora = (
                     SELECT MAX(m2.fecha_hora)
                     FROM MEDICION m2
                     WHERE m2.id_nodo = n.id_nodo)
             WHERE n.activo = TRUE
             ORDER BY n.id_nodo ASC'
        );
        $filas = $stmt === false ? [] : $stmt->fetchAll();

        $nodos = [];
        foreach ($filas as $fila) {
            $nombre = trim((string) ($fila['portador_nombre'] ?? ''));
            $apellidos = trim((string) ($fila['portador_apellidos'] ?? ''));
            $email = trim((string) ($fila['portador_email'] ?? ''));
            $portador = trim($nombre . ' ' . $apellidos);
            if ($portador === '') {
                $portador = $email !== '' ? $email : 'Sin portador';
            }

            $nodos[] = [
                'id_nodo' => (int) $fila['id_nodo'],
                'uuid' => (string) $fila['uuid'],
                'major' => (int) $fila['major'],
                'nombre' => (string) ($fila['nombre'] ?? ''),
                'id_contaminante' => (int) $fila['id_contaminante'],
                'id_usuario' => $fila['id_usuario'] === null ? null : (int) $fila['id_usuario'],
                'activo' => (bool) $fila['activo'],
                'estado' => (string) ($fila['estado'] ?? ''),
                'ultima_comunicacion' => $fila['ultima_comunicacion'] === null
                    ? null
                    : (string) $fila['ultima_comunicacion'],
                'latitud' => $fila['latitud'] === null ? null : (float) $fila['latitud'],
                'longitud' => $fila['longitud'] === null ? null : (float) $fila['longitud'],
                'portador' => $portador,
            ];
        }

        return $nodos;
    }

    public function medicionesInforme(
        float $latitud,
        float $longitud,
        float $radioKm,
        ?string $desde,
        ?string $hasta,
        int $limite
    ): array {
        $limite = max(1, min($limite, 5000));
        $radioKm = max(0.1, min($radioKm, 50.0));
        $deltaLat = $radioKm / 111.0;
        $deltaLon = $radioKm / (111.0 * max(cos(deg2rad($latitud)), 0.2));

        // Distancia haversine en km. Se calcula en PHP tras un prefiltro por bounding box
        // (más compatible con MySQL/MariaDB de Plesk que HAVING + alias).
        $sql = 'SELECT m.id_medicion, m.id_nodo, n.nombre AS nombre_nodo,
                       n.id_usuario,
                       TRIM(CONCAT(COALESCE(usr.nombre, \'\'), \' \', COALESCE(usr.apellidos, \'\'))) AS nombre_usuario,
                       m.valor, m.valor_calibrado, m.fecha_hora, m.latitud, m.longitud,
                       c.nombre AS contaminante, c.unidad_medida AS unidad,
                       um.categoria, um.color
                FROM MEDICION m
                JOIN NODO_SENSOR n ON n.id_nodo = m.id_nodo
                JOIN CONTAMINANTE c ON c.id_contaminante = m.id_contaminante
                LEFT JOIN USUARIO usr ON usr.id_usuario = n.id_usuario
                LEFT JOIN UMBRAL um ON um.id_contaminante = m.id_contaminante
                  AND COALESCE(m.valor_calibrado, m.valor) >= um.valor_desde
                  AND (um.valor_hasta IS NULL OR COALESCE(m.valor_calibrado, m.valor) < um.valor_hasta)
                WHERE m.latitud BETWEEN ? AND ?
                  AND m.longitud BETWEEN ? AND ?';
        $params = [
            $latitud - $deltaLat, $latitud + $deltaLat,
            $longitud - $deltaLon, $longitud + $deltaLon,
        ];
        if ($desde !== null) {
            $sql .= ' AND m.fecha_hora >= ?';
            $params[] = $desde;
        }
        if ($hasta !== null) {
            $sql .= ' AND m.fecha_hora <= ?';
            $params[] = $hasta;
        }
        // Candidatos de más; el radio exacto se aplica abajo en PHP.
        $sql .= ' ORDER BY m.fecha_hora DESC, m.id_medicion DESC LIMIT ' . min(5000, $limite * 5);

        try {
            $stmt = $this->pdo->prepare($sql);
            $stmt->execute($params);
            $filas = $stmt->fetchAll();
        } catch (\PDOException $e) {
            throw new \RuntimeException('No se han podido consultar las mediciones del informe.', 0, $e);
        }

        $mediciones = [];
        foreach ($filas as $fila) {
            $latM = (float) $fila['latitud'];
            $lonM = (float) $fila['longitud'];
            $distanciaKm = $this->distanciaKm($latitud, $longitud, $latM, $lonM);
            if ($distanciaKm > $radioKm) {
                continue;
            }
            $nombreUsuario = trim((string) ($fila['nombre_usuario'] ?? ''));
            $mediciones[] = [
                'id_medicion' => (int) $fila['id_medicion'],
                'id_nodo' => (int) $fila['id_nodo'],
                'nombre_nodo' => (string) ($fila['nombre_nodo'] ?? ''),
                'id_usuario' => $fila['id_usuario'] === null ? null : (int) $fila['id_usuario'],
                'nombre_usuario' => $nombreUsuario !== '' ? $nombreUsuario : 'Sin usuario',
                'contaminante' => (string) $fila['contaminante'],
                'unidad' => (string) $fila['unidad'],
                'valor' => $fila['valor_calibrado'] === null
                    ? (float) $fila['valor']
                    : (float) $fila['valor_calibrado'],
                'valor_bruto' => (float) $fila['valor'],
                'categoria' => (string) ($fila['categoria'] ?? self::SIN_DATOS),
                'color' => (string) ($fila['color'] ?? self::COLOR_SIN_DATOS),
                'fecha_hora' => (string) $fila['fecha_hora'],
                'latitud' => $latM,
                'longitud' => $lonM,
                'distancia_m' => round($distanciaKm * 1000.0, 1),
            ];
            if (count($mediciones) >= $limite) {
                break;
            }
        }

        return $mediciones;
    }

    private function distanciaKm(float $lat1, float $lon1, float $lat2, float $lon2): float
    {
        $r = 6371.0;
        $p1 = deg2rad($lat1);
        $p2 = deg2rad($lat2);
        $dLat = deg2rad($lat2 - $lat1);
        $dLon = deg2rad($lon2 - $lon1);
        $a = sin($dLat / 2) ** 2 + cos($p1) * cos($p2) * sin($dLon / 2) ** 2;

        return 2 * $r * asin(min(1.0, sqrt($a)));
    }
}
