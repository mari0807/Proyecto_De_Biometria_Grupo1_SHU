<?php

declare(strict_types=1);

namespace QueAire\Communication;

use QueAire\BusinessLogic\Logica;

final class ApiMiSensor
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

        if ($metodo === 'GET' && $ruta === '/api/mi-sensor') {
            return $this->consultar($autorizacion, $consulta);
        }

        return [404, ['ok' => false, 'mensaje' => 'Ruta no encontrada.']];
    }

    /**
     * @param array<string, mixed> $consulta
     * @return array{0: int, 1: array<string, mixed>}
     */
    private function consultar(?string $autorizacion, array $consulta): array
    {
        $token = $this->token($autorizacion);
        $idUsuario = $this->idUsuario($consulta);
        $resultado = $this->logica->miSensor($token, $idUsuario);
        if (!$resultado['ok']) {
            $estado = match ($resultado['codigo']) {
                'sesion_invalida' => 401,
                'sin_permiso' => 403,
                default => 400,
            };

            return [$estado, [
                'ok' => false,
                'mensaje' => $resultado['mensaje'],
                'sensor' => null,
            ]];
        }

        return [200, [
            'ok' => true,
            'mensaje' => $resultado['mensaje'],
            'sensor' => $resultado['sensor'],
        ]];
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
