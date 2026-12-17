<?php

declare(strict_types=1);

namespace QueAire\Communication;

use QueAire\BusinessLogic\Logica;

/**
 * Ingesta de mediciones BLE del portador (H2/H5).
 */
final class ApiMediciones
{
    public function __construct(private Logica $logica)
    {
    }

    /**
     * @param array<string, mixed>|null $cuerpo
     * @return array{0: int, 1: array<string, mixed>}
     */
    public function manejar(string $metodo, string $ruta, ?array $cuerpo, ?string $autorizacion): array
    {
        $ruta = rtrim(explode('?', $ruta, 2)[0], '/') ?: '/';

        if ($metodo === 'POST' && $ruta === '/api/mediciones') {
            return $this->registrar($cuerpo ?? [], $autorizacion);
        }

        return [404, ['ok' => false, 'mensaje' => 'Ruta no encontrada.', 'medicion' => null]];
    }

    /**
     * @param array<string, mixed> $cuerpo
     * @return array{0: int, 1: array<string, mixed>}
     */
    private function registrar(array $cuerpo, ?string $autorizacion): array
    {
        $uuid = isset($cuerpo['uuid']) && is_string($cuerpo['uuid']) ? $cuerpo['uuid'] : '';
        $major = $this->entero($cuerpo['major'] ?? 0);
        $minor = $this->entero($cuerpo['minor'] ?? -1);
        $fechaHora = isset($cuerpo['fecha_hora']) && is_string($cuerpo['fecha_hora'])
            ? $cuerpo['fecha_hora']
            : '';
        $latitud = is_numeric($cuerpo['latitud'] ?? null) ? (float) $cuerpo['latitud'] : 0.0;
        $longitud = is_numeric($cuerpo['longitud'] ?? null) ? (float) $cuerpo['longitud'] : 0.0;

        $resultado = $this->logica->registrarMedicion(
            $this->token($autorizacion),
            $uuid,
            $major,
            $minor,
            $fechaHora,
            $latitud,
            $longitud
        );

        return [$this->estado($resultado['codigo']), [
            'ok' => $resultado['ok'],
            'mensaje' => $resultado['mensaje'],
            'medicion' => $resultado['medicion'],
        ]];
    }

    private function entero(mixed $valor): int
    {
        return is_numeric($valor) ? (int) $valor : -1;
    }

    private function estado(string $codigo): int
    {
        return match ($codigo) {
            'sesion_invalida', 'cuenta_inactiva' => 401,
            'sin_permiso' => 403,
            'no_encontrado' => 404,
            'datos_invalidos' => 400,
            default => 200,
        };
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
