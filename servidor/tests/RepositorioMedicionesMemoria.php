<?php

declare(strict_types=1);

use QueAire\Database\RepositorioMediciones;

final class RepositorioMedicionesMemoria implements RepositorioMediciones
{
    /**
     * @var array<int, array{id_nodo: int, nombre: string, estado: string, contaminante: string, unidad: string, latitud: ?float, longitud: ?float, activo: bool, id_usuario?: int, ultima_comunicacion?: ?string}>
     */
    public array $nodos = [];

    /**
     * @var list<array{id_nodo: int, valor: float, categoria: string, color: string, fecha_hora: string, latitud: float, longitud: float}>
     */
    public array $mediciones = [];

    public function puntosMapa(): array
    {
        $puntos = [];
        foreach ($this->nodos as $nodo) {
            if (!$nodo['activo']) {
                continue;
            }
            $ultima = $this->ultimaMedicion($nodo['id_nodo']);
            if ($ultima === null) {
                continue;
            }
            $puntos[] = [
                'id_nodo' => $nodo['id_nodo'],
                'nombre' => $nodo['nombre'],
                'latitud' => $this->ultimaUbicacion($nodo['id_nodo'])['latitud'],
                'longitud' => $this->ultimaUbicacion($nodo['id_nodo'])['longitud'],
                'contaminante' => $nodo['contaminante'],
                'unidad' => $nodo['unidad'],
                'valor' => $ultima['valor_calibrado'] ?? $ultima['valor'],
                'valor_bruto' => $ultima['valor'],
                'categoria' => $ultima['categoria'],
                'color' => $ultima['color'],
                'fecha_hora' => $ultima['fecha_hora'],
            ];
        }

        return $puntos;
    }

    /**
     * @var array<int, array{id_estacion: int, nombre: string, fuente: string,
     *   latitud: float, longitud: float, contaminante: string, unidad: string,
     *   valor: float, categoria: string, color: string, fecha_hora: string,
     *   historial: list<array{fecha_hora: string, valor: float, categoria: string, color: string}>}>
     */
    public array $oficiales = [];

    public function puntosOficiales(): array
    {
        $puntos = [];
        foreach ($this->oficiales as $estacion) {
            $puntos[] = [
                'origen' => 'oficial',
                'id_estacion' => (int) $estacion['id_estacion'],
                'nombre' => (string) $estacion['nombre'],
                'fuente' => (string) ($estacion['fuente'] ?? ''),
                'latitud' => (float) $estacion['latitud'],
                'longitud' => (float) $estacion['longitud'],
                'contaminante' => (string) $estacion['contaminante'],
                'unidad' => (string) $estacion['unidad'],
                'valor' => (float) $estacion['valor'],
                'categoria' => (string) ($estacion['categoria'] ?? 'sin_datos'),
                'color' => (string) ($estacion['color'] ?? ''),
                'fecha_hora' => (string) $estacion['fecha_hora'],
            ];
        }

        return $puntos;
    }

    public function detalleEstacionOficial(int $idEstacion, int $limite): ?array
    {
        $estacion = $this->oficiales[$idEstacion] ?? null;
        if ($estacion === null) {
            return null;
        }
        $historial = array_slice($estacion['historial'] ?? [], -max(1, $limite));

        return [
            'id_estacion' => (int) $estacion['id_estacion'],
            'nombre' => (string) $estacion['nombre'],
            'fuente' => (string) ($estacion['fuente'] ?? ''),
            'latitud' => (float) $estacion['latitud'],
            'longitud' => (float) $estacion['longitud'],
            'contaminante' => (string) $estacion['contaminante'],
            'unidad' => (string) $estacion['unidad'],
            'actual' => [
                'valor' => (float) $estacion['valor'],
                'categoria' => (string) ($estacion['categoria'] ?? 'sin_datos'),
                'color' => (string) ($estacion['color'] ?? ''),
                'fecha_hora' => (string) $estacion['fecha_hora'],
            ],
            'historial' => array_values($historial),
        ];
    }

    public function buscarNodo(int $idNodo): ?array
    {
        $nodo = $this->nodos[$idNodo] ?? null;
        if ($nodo === null || !$nodo['activo']) {
            return null;
        }
        $ubicacion = $this->ultimaUbicacion($idNodo);

        return [
            'id_nodo' => $nodo['id_nodo'],
            'nombre' => $nodo['nombre'],
            'estado' => $nodo['estado'],
            'contaminante' => $nodo['contaminante'],
            'unidad' => $nodo['unidad'],
            'latitud' => $ubicacion['latitud'],
            'longitud' => $ubicacion['longitud'],
        ];
    }

    public function ultimaMedicion(int $idNodo): ?array
    {
        $ultima = null;
        foreach ($this->mediciones as $m) {
            if ($m['id_nodo'] !== $idNodo) {
                continue;
            }
            if ($ultima === null || $m['fecha_hora'] > $ultima['fecha_hora']) {
                $ultima = $m;
            }
        }
        if ($ultima === null) {
            return null;
        }

        return [
            'valor' => $ultima['valor_calibrado'] ?? $ultima['valor'],
            'valor_bruto' => $ultima['valor'],
            'categoria' => $ultima['categoria'],
            'color' => $ultima['color'],
            'fecha_hora' => $ultima['fecha_hora'],
        ];
    }

    public function historial(int $idNodo, int $limite): array
    {
        $propias = array_values(array_filter(
            $this->mediciones,
            static fn (array $m): bool => $m['id_nodo'] === $idNodo
        ));
        usort($propias, static fn (array $a, array $b): int => $a['fecha_hora'] <=> $b['fecha_hora']);
        $propias = array_slice($propias, -max(1, $limite));

        return array_map(
            static fn (array $m): array => [
                'fecha_hora' => $m['fecha_hora'],
                'valor' => $m['valor_calibrado'] ?? $m['valor'],
                'valor_bruto' => $m['valor'],
                'categoria' => $m['categoria'],
                'color' => $m['color'],
            ],
            $propias
        );
    }

    public function diasRecorridos(int $idUsuario): array
    {
        $dias = [];
        foreach ($this->medicionesRecorridos($idUsuario, null, null) as $m) {
            $dia = substr($m['fecha_hora'], 0, 10);
            if (!in_array($dia, $dias, true)) {
                $dias[] = $dia;
            }
        }
        rsort($dias);

        return $dias;
    }

    public function medicionesRecorridos(int $idUsuario, ?string $desde, ?string $hasta): array
    {
        $propias = array_values(array_filter(
            $this->mediciones,
            function (array $m) use ($idUsuario, $desde, $hasta): bool {
                $nodo = $this->nodos[$m['id_nodo']] ?? null;
                if ($nodo === null || (int) ($nodo['id_usuario'] ?? 0) !== $idUsuario) {
                    return false;
                }
                if ($desde !== null && $m['fecha_hora'] < $desde) {
                    return false;
                }
                if ($hasta !== null && $m['fecha_hora'] > $hasta) {
                    return false;
                }
                return true;
            }
        ));
        usort($propias, static fn (array $a, array $b): int => $a['fecha_hora'] <=> $b['fecha_hora']);

        return array_map(
            fn (array $m, int $i): array => [
                'id_medicion' => $i + 1,
                'id_nodo' => $m['id_nodo'],
                'nombre_nodo' => $this->nodos[$m['id_nodo']]['nombre'] ?? '',
                'valor' => $m['valor_calibrado'] ?? $m['valor'],
                'valor_bruto' => $m['valor'],
                'fecha_hora' => $m['fecha_hora'],
                'latitud' => $m['latitud'],
                'longitud' => $m['longitud'],
                'contaminante' => $m['contaminante'],
                'unidad' => $m['unidad'],
                'categoria' => $m['categoria'],
                'color' => $m['color'],
            ],
            $propias,
            array_keys($propias)
        );
    }

    public function sensorDelUsuario(int $idUsuario): ?array
    {
        $candidatos = [];
        foreach ($this->nodos as $nodo) {
            if (!$nodo['activo'] || (int) ($nodo['id_usuario'] ?? 0) !== $idUsuario) {
                continue;
            }
            $candidatos[] = $nodo;
        }
        if ($candidatos === []) {
            return null;
        }
        usort(
            $candidatos,
            static function (array $a, array $b): int {
                $ca = $a['ultima_comunicacion'] ?? null;
                $cb = $b['ultima_comunicacion'] ?? null;
                if ($ca === null && $cb === null) {
                    return $b['id_nodo'] <=> $a['id_nodo'];
                }
                if ($ca === null) {
                    return 1;
                }
                if ($cb === null) {
                    return -1;
                }
                $cmp = strcmp((string) $cb, (string) $ca);
                return $cmp !== 0 ? $cmp : ($b['id_nodo'] <=> $a['id_nodo']);
            }
        );
        $nodo = $candidatos[0];

        return [
            'id_nodo' => $nodo['id_nodo'],
            'uuid' => (string) ($nodo['uuid'] ?? ''),
            'major' => (int) ($nodo['major'] ?? 0),
            'nombre' => $nodo['nombre'],
            'estado' => $nodo['estado'],
            'ultima_comunicacion' => $nodo['ultima_comunicacion'] ?? null,
            'contaminante' => $nodo['contaminante'],
            'unidad' => $nodo['unidad'],
        ];
    }

    public function sensorLibre(int $idNodo): ?array
    {
        $nodo = $this->nodos[$idNodo] ?? null;
        if ($nodo === null) {
            return null;
        }
        if (!$nodo['activo']) {
            return ['id_nodo' => $nodo['id_nodo'], 'error' => 'inactivo'];
        }
        if (($nodo['id_usuario'] ?? null) !== null && (int) $nodo['id_usuario'] > 0) {
            return ['id_nodo' => $nodo['id_nodo'], 'error' => 'ocupado'];
        }

        return [
            'id_nodo' => $nodo['id_nodo'],
            'nombre' => $nodo['nombre'],
            'estado' => $nodo['estado'],
        ];
    }

    public function asignarSensor(int $idNodo, int $idUsuario): bool
    {
        $libre = $this->sensorLibre($idNodo);
        if ($libre === null || isset($libre['error'])) {
            return false;
        }
        $this->nodos[$idNodo]['id_usuario'] = $idUsuario;

        return true;
    }

    public function buscarNodoPorIdentidad(string $uuid, int $major): ?array
    {
        foreach ($this->nodos as $nodo) {
            $uuidNodo = strtolower((string) ($nodo['uuid'] ?? ''));
            if ($uuidNodo === strtolower(trim($uuid)) && (int) ($nodo['major'] ?? 0) === $major) {
                return [
                    'id_nodo' => (int) $nodo['id_nodo'],
                    'nombre' => (string) ($nodo['nombre'] ?? ''),
                    'estado' => (string) ($nodo['estado'] ?? ''),
                    'activo' => (bool) ($nodo['activo'] ?? false),
                    'id_usuario' => isset($nodo['id_usuario']) ? (int) $nodo['id_usuario'] : null,
                    'id_contaminante' => (int) ($nodo['id_contaminante'] ?? 0),
                    'ultima_comunicacion' => $nodo['ultima_comunicacion'] ?? null,
                    'contaminante' => (string) ($nodo['contaminante'] ?? ''),
                    'unidad' => (string) ($nodo['unidad'] ?? ''),
                ];
            }
        }

        return null;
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
        $id = 1;
        foreach ($this->mediciones as $medicion) {
            $id = max($id, (int) ($medicion['id_medicion'] ?? 0) + 1);
        }
        $nodo = $this->nodos[$idNodo] ?? [];
        $this->mediciones[] = [
            'id_medicion' => $id,
            'id_nodo' => $idNodo,
            'id_contaminante' => $idContaminante,
            'valor' => $valor,
            'valor_calibrado' => $valorCalibrado,
            'minor_bruto' => $minorBruto,
            'fecha_hora' => $fechaHora,
            'latitud' => $latitud,
            'longitud' => $longitud,
            'contaminante' => (string) ($nodo['contaminante'] ?? ''),
            'unidad' => (string) ($nodo['unidad'] ?? ''),
            'categoria' => 'sin_datos',
            'color' => '',
        ];

        return $id;
    }

    public function ultimaCalibrada(int $idNodo, int $idContaminante): ?float
    {
        $ultima = null;
        foreach ($this->mediciones as $medicion) {
            $contaminante = (int) ($medicion['id_contaminante']
                ?? ($this->nodos[$idNodo]['id_contaminante'] ?? 0));
            if ((int) ($medicion['id_nodo'] ?? 0) !== $idNodo
                || $contaminante !== $idContaminante) {
                continue;
            }
            if ($ultima === null
                || (string) $medicion['fecha_hora'] >= (string) $ultima['fecha_hora']) {
                $ultima = $medicion;
            }
        }
        if ($ultima === null) {
            return null;
        }
        $valor = $ultima['valor_calibrado'] ?? $ultima['valor'];

        return $valor === null ? null : (float) $valor;
    }

    public function buscarMedicionIdPorClave(
        int $idNodo,
        int $idContaminante,
        string $fechaHora
    ): ?int {
        foreach ($this->mediciones as $medicion) {
            $contaminante = (int) ($medicion['id_contaminante']
                ?? ($this->nodos[$idNodo]['id_contaminante'] ?? 0));
            if ((int) ($medicion['id_nodo'] ?? 0) === $idNodo
                && $contaminante === $idContaminante
                && (string) ($medicion['fecha_hora'] ?? '') === $fechaHora) {
                return (int) ($medicion['id_medicion'] ?? 0);
            }
        }

        return null;
    }

    public function actualizarUltimaComunicacion(int $idNodo, string $fechaHora): void
    {
        if (isset($this->nodos[$idNodo])) {
            $this->nodos[$idNodo]['ultima_comunicacion'] = $fechaHora;
        }
    }

    public function desasignarSensor(int $idNodo, int $idUsuario): bool
    {
        $nodo = $this->nodos[$idNodo] ?? null;
        if ($nodo === null || (int) ($nodo['id_usuario'] ?? 0) !== $idUsuario) {
            return false;
        }
        $this->nodos[$idNodo]['id_usuario'] = null;

        return true;
    }

    public function buscarNodoAdmin(int $idNodo): ?array
    {
        $nodo = $this->nodos[$idNodo] ?? null;
        if ($nodo === null) {
            return null;
        }

        return [
            'id_nodo' => (int) $nodo['id_nodo'],
            'uuid' => (string) ($nodo['uuid'] ?? ''),
            'major' => (int) ($nodo['major'] ?? 0),
            'nombre' => (string) ($nodo['nombre'] ?? ''),
            'id_contaminante' => (int) ($nodo['id_contaminante'] ?? 1),
            'id_usuario' => isset($nodo['id_usuario']) ? (int) $nodo['id_usuario'] : null,
            'estado' => (string) ($nodo['estado'] ?? 'activo'),
            'activo' => (bool) ($nodo['activo'] ?? false),
            'ultima_comunicacion' => $nodo['ultima_comunicacion'] ?? null,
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
        foreach ($this->nodos as $nodo) {
            if (strcasecmp((string) ($nodo['uuid'] ?? ''), $uuid) === 0
                && (int) ($nodo['major'] ?? 0) === $major) {
                throw new \RuntimeException('Ya existe un sensor con ese UUID y major.');
            }
        }
        $id = $this->nodos === [] ? 1 : (max(array_keys($this->nodos)) + 1);
        $this->nodos[$id] = [
            'id_nodo' => $id,
            'uuid' => strtolower(trim($uuid)),
            'major' => $major,
            'nombre' => $nombre,
            'id_contaminante' => $idContaminante,
            'id_usuario' => $idUsuario,
            'estado' => $estado,
            'activo' => $activo,
            'contaminante' => '',
            'unidad' => '',
            'latitud' => null,
            'longitud' => null,
        ];

        return $id;
    }

    public function actualizarNodo(
        int $idNodo,
        string $nombre,
        int $idContaminante,
        ?int $idUsuario,
        string $estado,
        bool $activo
    ): bool {
        if (!isset($this->nodos[$idNodo])) {
            return false;
        }
        $this->nodos[$idNodo]['nombre'] = $nombre;
        $this->nodos[$idNodo]['id_contaminante'] = $idContaminante;
        $this->nodos[$idNodo]['id_usuario'] = $idUsuario;
        $this->nodos[$idNodo]['estado'] = $estado;
        $this->nodos[$idNodo]['activo'] = $activo;

        return true;
    }

    public function desactivarNodo(int $idNodo): bool
    {
        if (!isset($this->nodos[$idNodo]) || !$this->nodos[$idNodo]['activo']) {
            return false;
        }
        $this->nodos[$idNodo]['activo'] = false;

        return true;
    }

    public function listarContaminantes(): array
    {
        return [
            ['id_contaminante' => 1, 'nombre' => 'CO2', 'unidad_medida' => 'ppm'],
            ['id_contaminante' => 2, 'nombre' => 'NO2', 'unidad_medida' => 'ppb'],
            ['id_contaminante' => 3, 'nombre' => 'PM2.5', 'unidad_medida' => 'µg/m³'],
            ['id_contaminante' => 4, 'nombre' => 'O3', 'unidad_medida' => 'ppb'],
        ];
    }

    public function eliminarMedicion(int $idMedicion): bool
    {
        foreach ($this->mediciones as $indice => $medicion) {
            $id = (int) ($medicion['id_medicion'] ?? ($indice + 1));
            if ($id === $idMedicion) {
                unset($this->mediciones[$indice]);
                $this->mediciones = array_values($this->mediciones);
                return true;
            }
        }

        return false;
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

        $salida = [];
        foreach ($this->mediciones as $indice => $m) {
            if ($desde !== null && $m['fecha_hora'] < $desde) {
                continue;
            }
            if ($hasta !== null && $m['fecha_hora'] > $hasta) {
                continue;
            }

            $distanciaKm = $this->distanciaKm(
                $latitud,
                $longitud,
                (float) $m['latitud'],
                (float) $m['longitud']
            );
            if ($distanciaKm > $radioKm) {
                continue;
            }

            $nodo = $this->nodos[$m['id_nodo']] ?? null;
            $idUsuario = $nodo['id_usuario'] ?? null;
            $salida[] = [
                'id_medicion' => $indice + 1,
                'id_nodo' => $m['id_nodo'],
                'nombre_nodo' => $nodo['nombre'] ?? '',
                'id_usuario' => $idUsuario === null ? null : (int) $idUsuario,
                'nombre_usuario' => $idUsuario === null ? 'Sin usuario' : 'Usuario ' . (int) $idUsuario,
                'contaminante' => $m['contaminante'] ?? ($nodo['contaminante'] ?? ''),
                'unidad' => $m['unidad'] ?? ($nodo['unidad'] ?? ''),
                'valor' => $m['valor_calibrado'] ?? $m['valor'],
                'valor_bruto' => $m['valor'],
                'categoria' => $m['categoria'],
                'color' => $m['color'],
                'fecha_hora' => $m['fecha_hora'],
                'latitud' => (float) $m['latitud'],
                'longitud' => (float) $m['longitud'],
                'distancia_m' => round($distanciaKm * 1000.0, 1),
            ];
        }

        usort(
            $salida,
            static fn (array $a, array $b): int =>
                [$b['fecha_hora'], $b['id_medicion']] <=> [$a['fecha_hora'], $a['id_medicion']]
        );

        return array_slice($salida, 0, $limite);
    }

    private function distanciaKm(float $lat1, float $lon1, float $lat2, float $lon2): float
    {
        $radioTierra = 6371.0;
        $dLat = deg2rad($lat2 - $lat1);
        $dLon = deg2rad($lon2 - $lon1);
        $a = sin($dLat / 2) ** 2
            + cos(deg2rad($lat1)) * cos(deg2rad($lat2)) * sin($dLon / 2) ** 2;

        return $radioTierra * 2 * atan2(sqrt($a), sqrt(max(0.0, 1 - $a)));
    }

    public function listarEstadoNodos(): array
    {
        $salida = [];
        foreach ($this->nodos as $nodo) {
            if (!$nodo['activo']) {
                continue;
            }
            $ubicacion = $this->ultimaUbicacion($nodo['id_nodo']);
            $salida[] = [
                'id_nodo' => $nodo['id_nodo'],
                'uuid' => (string) ($nodo['uuid'] ?? ''),
                'major' => (int) ($nodo['major'] ?? 0),
                'nombre' => $nodo['nombre'],
                'id_contaminante' => (int) ($nodo['id_contaminante'] ?? 0),
                'id_usuario' => isset($nodo['id_usuario']) ? (int) $nodo['id_usuario'] : null,
                'activo' => (bool) ($nodo['activo'] ?? false),
                'estado_bd' => (string) ($nodo['estado'] ?? ''),
                'estado' => $nodo['estado'],
                'ultima_comunicacion' => $nodo['ultima_comunicacion'] ?? null,
                'latitud' => $ubicacion['latitud'],
                'longitud' => $ubicacion['longitud'],
                'portador' => 'Usuario ' . (int) ($nodo['id_usuario'] ?? 0),
            ];
        }

        return $salida;
    }

    /**
     * @return array{latitud: ?float, longitud: ?float}
     */
    private function ultimaUbicacion(int $idNodo): array
    {
        $ultima = null;
        foreach ($this->mediciones as $m) {
            if ($m['id_nodo'] !== $idNodo) {
                continue;
            }
            if ($ultima === null || $m['fecha_hora'] > $ultima['fecha_hora']) {
                $ultima = $m;
            }
        }

        return $ultima === null
            ? ['latitud' => null, 'longitud' => null]
            : ['latitud' => $ultima['latitud'], 'longitud' => $ultima['longitud']];
    }
}
