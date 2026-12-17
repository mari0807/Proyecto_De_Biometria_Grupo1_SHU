<?php

declare(strict_types=1);

namespace QueAire\Communication;

use QueAire\BusinessLogic\Logica;

/**
 * Capa communication de informes por zona y fecha (admin).
 * Exige sesi?n v?lida y rol admin en Logica. No escribe SQL.
 */
final class ApiInformes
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
        $ruta = rtrim($ruta, '/') ?: '/';

        if ($metodo === 'GET' && $ruta === '/api/informes') {
            return $this->informe($autorizacion);
        }
        if ($metodo === 'DELETE' && preg_match('#^/api/informes/mediciones/(\d+)$#', $ruta, $m) === 1) {
            return $this->eliminarMedicion((int) $m[1], $autorizacion);
        }

        return [404, ['ok' => false, 'mensaje' => 'Ruta no encontrada.']];
    }

    /**
     * @return array{0: int, 1: array<string, mixed>}
     */
    private function informe(?string $autorizacion): array
    {
        $latitud = isset($_GET['lat']) ? (float) $_GET['lat'] : null;
        $longitud = isset($_GET['lon']) ? (float) $_GET['lon'] : null;
        $radioKm = isset($_GET['radio_km']) ? (float) $_GET['radio_km'] : null;
        $desde = isset($_GET['desde']) && is_string($_GET['desde']) ? $_GET['desde'] : null;
        $hasta = isset($_GET['hasta']) && is_string($_GET['hasta']) ? $_GET['hasta'] : null;

        if ($latitud === null || $longitud === null || $radioKm === null) {
            return [400, ['ok' => false, 'mensaje' => 'Selecciona un punto del mapa y un radio.']];
        }

        $resultado = $this->logica->informeZona(
            $this->token($autorizacion),
            $latitud,
            $longitud,
            $radioKm,
            $desde,
            $hasta
        );

        $estado = 200;
        if (!$resultado['ok']) {
            $estado = match ($resultado['codigo'] ?? '') {
                'sesion_invalida' => 401,
                'sin_permiso' => 403,
                'datos_invalidos' => 400,
                'error_consulta' => 500,
                default => 400,
            };
        }

        return [$estado, [
            'ok' => $resultado['ok'],
            'mensaje' => $resultado['mensaje'],
            'filtros' => $resultado['filtros'],
            'resumen' => $resultado['resumen'],
            'mediciones' => $resultado['mediciones'],
        ]];
    }

    /**
     * @return array{0: int, 1: array<string, mixed>}
     */
    private function eliminarMedicion(int $idMedicion, ?string $autorizacion): array
    {
        $resultado = $this->logica->eliminarMedicionAdmin(
            $this->token($autorizacion),
            $idMedicion
        );

        $estado = match ($resultado->codigo) {
            'sesion_invalida', 'cuenta_inactiva' => 401,
            'sin_permiso' => 403,
            'no_encontrado' => 404,
            default => $resultado->ok ? 200 : 400,
        };

        return [$estado, [
            'ok' => $resultado->ok,
            'mensaje' => $resultado->mensaje,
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
