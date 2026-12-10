<?php

declare(strict_types=1);

namespace QueAire\Communication;

use QueAire\BusinessLogic\Logica;

final class ApiRecorridos
{
    public function __construct(private Logica $logica)
    {
    }

    /**
     * @param array<string, mixed>|null $cuerpo
     * @return array{0: int, 1: array<string, mixed>|null}
     */
    public function manejar(string $metodo, string $ruta, ?array $cuerpo, ?string $autorizacion): array
    {
        $consulta = [];
        $interrogacion = strpos($ruta, '?');
        if ($interrogacion !== false) {
            parse_str(substr($ruta, $interrogacion + 1), $consulta);
            $ruta = substr($ruta, 0, $interrogacion);
        }
        $ruta = rtrim($ruta, '/') ?: '/';

        if ($metodo === 'GET' && $ruta === '/api/recorridos') {
            return $this->recorridos($autorizacion, $consulta);
        }
        if ($metodo === 'GET' && $ruta === '/api/recorridos/dias') {
            return $this->dias($autorizacion, $consulta);
        }

        return [404, ['ok' => false, 'mensaje' => 'Ruta no encontrada.']];
    }

    /**
     * @param array<string, mixed> $consulta
     * @return array{0: int, 1: array<string, mixed>}
     */
    private function recorridos(?string $autorizacion, array $consulta = []): array
    {
        $token = $this->token($autorizacion);
        $sesion = $this->logica->comprobarSesion($token);
        if (!$sesion->ok) {
            return [401, ['ok' => false, 'mensaje' => 'La sesión no es válida.']];
        }

        $desde = $this->parametro($consulta, 'desde');
        $hasta = $this->parametro($consulta, 'hasta');
        $idUsuario = $this->idUsuario($consulta);
        $resultado = $this->logica->recorridos($token, $desde, $hasta, $idUsuario);
        if (!$resultado['ok']) {
            $estado = match ($resultado['codigo']) {
                'sesion_invalida' => 401,
                'sin_permiso' => 403,
                default => 400,
            };
            return [$estado, [
                'ok' => false,
                'mensaje' => $resultado['mensaje'],
                'dias' => $resultado['dias'],
                'desde' => $resultado['desde'],
                'hasta' => $resultado['hasta'],
                'distancia_total_m' => $resultado['distancia_total_m'],
                'tramos' => $resultado['tramos'],
                'mediciones' => $resultado['mediciones'],
            ]];
        }

        return [200, [
            'ok' => true,
            'mensaje' => $resultado['mensaje'],
            'dias' => $resultado['dias'],
            'desde' => $resultado['desde'],
            'hasta' => $resultado['hasta'],
            'distancia_total_m' => $resultado['distancia_total_m'],
            'tramos' => $resultado['tramos'],
            'mediciones' => $resultado['mediciones'],
        ]];
    }

    /**
     * @param array<string, mixed> $consulta
     * @return array{0: int, 1: array<string, mixed>}
     */
    private function dias(?string $autorizacion, array $consulta = []): array
    {
        $token = $this->token($autorizacion);
        $sesion = $this->logica->comprobarSesion($token);
        if (!$sesion->ok) {
            return [401, ['ok' => false, 'mensaje' => 'La sesión no es válida.']];
        }

        $idUsuario = $this->idUsuario($consulta);
        $resultado = $this->logica->diasRecorridos($token, $idUsuario);
        if (!$resultado['ok']) {
            $estado = match ($resultado['codigo']) {
                'sesion_invalida' => 401,
                'sin_permiso' => 403,
                default => 400,
            };
            return [$estado, ['ok' => false, 'mensaje' => $resultado['mensaje'], 'dias' => []]];
        }

        return [200, [
            'ok' => true,
            'mensaje' => $resultado['mensaje'],
            'dias' => $resultado['dias'],
        ]];
    }

    /**
     * @param array<string, mixed> $consulta
     */
    private function parametro(array $consulta, string $clave): ?string
    {
        $valor = $consulta[$clave] ?? $_GET[$clave] ?? null;

        return is_string($valor) ? $valor : null;
    }

    /**
     * @param array<string, mixed> $consulta
     */
    private function idUsuario(array $consulta): ?int
    {
        $valor = $consulta['id_usuario'] ?? $_GET['id_usuario'] ?? null;
        if (is_int($valor)) {
            return $valor > 0 ? $valor : null;
        }
        if (!is_string($valor) && !is_numeric($valor)) {
            return null;
        }
        $id = (int) $valor;

        return $id > 0 ? $id : null;
    }

    private function token(?string $autorizacion): string
    {
        if ($autorizacion === null) {
            return '';
        }
        if (str_starts_with($autorizacion, 'Bearer ')) {
            return trim(substr($autorizacion, 7));
        }

        return trim($autorizacion);
    }
}
