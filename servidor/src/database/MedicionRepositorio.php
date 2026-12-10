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
                    m.latitud, m.longitud, m.valor, m.fecha_hora,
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
               AND m.valor >= u.valor_desde
               AND (u.valor_hasta IS NULL OR m.valor < u.valor_hasta)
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
                'valor' => (float) $fila['valor'],
                'categoria' => (string) ($fila['categoria'] ?? self::SIN_DATOS),
                'color' => (string) ($fila['color'] ?? self::COLOR_SIN_DATOS),
                'fecha_hora' => (string) $fila['fecha_hora'],
            ];
        }

        return $puntos;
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
            'SELECT m.valor, m.fecha_hora, u.categoria, u.color
             FROM MEDICION m
             LEFT JOIN UMBRAL u ON u.id_contaminante = m.id_contaminante
               AND m.valor >= u.valor_desde
               AND (u.valor_hasta IS NULL OR m.valor < u.valor_hasta)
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
            'valor' => (float) $fila['valor'],
            'categoria' => (string) ($fila['categoria'] ?? self::SIN_DATOS),
            'color' => (string) ($fila['color'] ?? self::COLOR_SIN_DATOS),
            'fecha_hora' => (string) $fila['fecha_hora'],
        ];
    }

    public function historial(int $idNodo, int $limite): array
    {
        $limite = max(1, min($limite, 500));
        $stmt = $this->pdo->prepare(
            'SELECT m.valor, m.fecha_hora, u.categoria, u.color
             FROM MEDICION m
             LEFT JOIN UMBRAL u ON u.id_contaminante = m.id_contaminante
               AND m.valor >= u.valor_desde
               AND (u.valor_hasta IS NULL OR m.valor < u.valor_hasta)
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
                'valor' => (float) $fila['valor'],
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
                       m.valor, m.fecha_hora, m.latitud, m.longitud,
                       c.nombre AS contaminante, c.unidad_medida AS unidad,
                       u.categoria, u.color
                FROM MEDICION m
                JOIN NODO_SENSOR n ON n.id_nodo = m.id_nodo
                JOIN CONTAMINANTE c ON c.id_contaminante = m.id_contaminante
                LEFT JOIN UMBRAL u ON u.id_contaminante = m.id_contaminante
                  AND m.valor >= u.valor_desde
                  AND (u.valor_hasta IS NULL OR m.valor < u.valor_hasta)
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
                'valor' => (float) $fila['valor'],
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
            'SELECT n.id_nodo, n.nombre, n.estado, n.ultima_comunicacion,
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

    public function listarEstadoNodos(): array
    {
        $stmt = $this->pdo->query(
            'SELECT n.id_nodo, n.nombre, n.estado, n.ultima_comunicacion,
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
                'nombre' => (string) ($fila['nombre'] ?? ''),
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

        $sql = 'SELECT m.id_medicion, m.id_nodo, n.nombre AS nombre_nodo,
                       m.valor, m.fecha_hora, m.latitud, m.longitud,
                       c.nombre AS contaminante, c.unidad_medida AS unidad,
                       u.categoria, u.color,
                       (6371 * ACOS(LEAST(1, GREATEST(-1,
                         COS(RADIANS(?)) * COS(RADIANS(m.latitud)) * COS(RADIANS(m.longitud) - RADIANS(?))
                         + SIN(RADIANS(?)) * SIN(RADIANS(m.latitud))
                       )))) AS distancia_km
                FROM MEDICION m
                JOIN NODO_SENSOR n ON n.id_nodo = m.id_nodo
                JOIN CONTAMINANTE c ON c.id_contaminante = m.id_contaminante
                LEFT JOIN UMBRAL u ON u.id_contaminante = m.id_contaminante
                  AND m.valor >= u.valor_desde
                  AND (u.valor_hasta IS NULL OR m.valor < u.valor_hasta)
                WHERE n.activo = TRUE
                  AND m.latitud BETWEEN ? AND ?
                  AND m.longitud BETWEEN ? AND ?';
        $params = [$latitud, $longitud, $latitud, $latitud - $deltaLat, $latitud + $deltaLat, $longitud - $deltaLon, $longitud + $deltaLon];
        if ($desde !== null) {
            $sql .= ' AND m.fecha_hora >= ?';
            $params[] = $desde;
        }
        if ($hasta !== null) {
            $sql .= ' AND m.fecha_hora <= ?';
            $params[] = $hasta;
        }
        $sql .= ' HAVING distancia_km <= ? ORDER BY m.fecha_hora DESC, m.id_medicion DESC LIMIT ' . $limite;
        $params[] = $radioKm;

        $stmt = $this->pdo->prepare($sql);
        $stmt->execute($params);
        $filas = $stmt->fetchAll();

        $mediciones = [];
        foreach ($filas as $fila) {
            $mediciones[] = [
                'id_medicion' => (int) $fila['id_medicion'],
                'id_nodo' => (int) $fila['id_nodo'],
                'nombre_nodo' => (string) ($fila['nombre_nodo'] ?? ''),
                'contaminante' => (string) $fila['contaminante'],
                'unidad' => (string) $fila['unidad'],
                'valor' => (float) $fila['valor'],
                'categoria' => (string) ($fila['categoria'] ?? self::SIN_DATOS),
                'color' => (string) ($fila['color'] ?? self::COLOR_SIN_DATOS),
                'fecha_hora' => (string) $fila['fecha_hora'],
                'latitud' => (float) $fila['latitud'],
                'longitud' => (float) $fila['longitud'],
                'distancia_m' => round(((float) $fila['distancia_km']) * 1000.0, 1),
            ];
        }

        return $mediciones;
    }
}
