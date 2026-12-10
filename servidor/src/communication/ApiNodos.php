<?php

declare(strict_types=1);

namespace QueAire\Communication;

use QueAire\BusinessLogic\Logica;

final class ApiNodos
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
        $ruta = rtrim(explode('?', $ruta, 2)[0], '/') ?: '/';

        if ($metodo === 'GET' && $ruta === '/api/nodos') {
            return $this->listar($autorizacion);
        }

        return [404, ['ok' => false, 'mensaje' => 'Ruta no encontrada.']];
    }

    /**
     * @return array{0: int, 1: array<string, mixed>}
     */
    private function listar(?string $autorizacion): array
    {
        $token = $this->token($autorizacion);
        $resultado = $this->logica->estadoNodos($token);
        if (!$resultado['ok']) {
            $estado = match ($resultado['codigo']) {
                'sesion_invalida' => 401,
                'sin_permiso' => 403,
                default => 400,
            };

            return [$estado, [
                'ok' => false,
                'mensaje' => $resultado['mensaje'],
                'nodos' => [],
            ]];
        }

        return [200, [
            'ok' => true,
            'mensaje' => $resultado['mensaje'],
            'nodos' => $resultado['nodos'],
        ]];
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
