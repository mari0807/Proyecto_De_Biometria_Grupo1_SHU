<?php

declare(strict_types=1);

namespace QueAire\Communication;

use QueAire\BusinessLogic\Logica;

/**
 * Capa communication de H13 (mapa) y H18 (detalle de zona).
 * Exige sesion valida (Authorization: Bearer <token>). No escribe SQL:
 * traduce la Logica a HTTP.
 */
final class ApiMapa
{
    private const CONTAMINANTES = ['CO2', 'PM2.5', 'NO2', 'O3'];
    private const ORIGENES = ['ambos', 'portador', 'oficial'];
    private const CATEGORIAS = ['buena', 'moderada', 'mala', 'muy_mala', 'sin_datos'];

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

        if ($metodo === 'GET' && $ruta === '/api/mapa') {
            return $this->puntos($autorizacion, $consulta);
        }
        if ($metodo === 'GET' && preg_match('#^/api/mapa/zona/(\d+)$#', $ruta, $m) === 1) {
            return $this->detalle((int) $m[1], $autorizacion);
        }
        if ($metodo === 'GET' && preg_match('#^/api/mapa/estacion/(\d+)$#', $ruta, $m) === 1) {
            return $this->detalleEstacion((int) $m[1], $autorizacion);
        }

        return [404, ['ok' => false, 'mensaje' => 'Ruta no encontrada.']];
    }

    /**
     * @param array<string, mixed> $consulta
     * @return array{0: int, 1: array<string, mixed>}
     */
    private function puntos(?string $autorizacion, array $consulta = []): array
    {
        $sesion = $this->logica->comprobarSesion($this->token($autorizacion));
        if (!$sesion->ok) {
            return [401, ['ok' => false, 'mensaje' => 'La sesión no es válida.']];
        }

        $filtros = $this->validarFiltros($consulta);
        if ($filtros === null) {
            return [400, ['ok' => false, 'mensaje' => 'Filtro no válido.']];
        }

        $resultado = $this->logica->puntos($filtros);

        return [200, [
            'ok' => true,
            'mensaje' => $resultado['mensaje'],
            'puntos' => $resultado['puntos'],
        ]];
    }

    /**
     * --------------------
     * consulta: * --> filtros: * | NULL
     * --------------------
     *
     * @param array<string, mixed> $consulta
     * @return array<string, string>|null
     */
    private function validarFiltros(array $consulta): ?array
    {
        $filtros = [];

        if (isset($consulta['contaminante']) && trim((string) $consulta['contaminante']) !== '') {
            $valor = trim((string) $consulta['contaminante']);
            $coincidencia = null;
            foreach (self::CONTAMINANTES as $catalogo) {
                if (strcasecmp($valor, $catalogo) === 0) {
                    $coincidencia = $catalogo;
                    break;
                }
            }
            if ($coincidencia === null) {
                return null;
            }
            $filtros['contaminante'] = $coincidencia;
        }

        if (isset($consulta['origen']) && trim((string) $consulta['origen']) !== '') {
            $origen = strtolower(trim((string) $consulta['origen']));
            if (!in_array($origen, self::ORIGENES, true)) {
                return null;
            }
            $filtros['origen'] = $origen;
        }

        if (isset($consulta['categoria']) && trim((string) $consulta['categoria']) !== '') {
            $categoria = strtolower(trim((string) $consulta['categoria']));
            if (!in_array($categoria, self::CATEGORIAS, true)) {
                return null;
            }
            $filtros['categoria'] = $categoria;
        }

        if (isset($consulta['desde']) && trim((string) $consulta['desde']) !== '') {
            $desde = $this->normalizarDesde(trim((string) $consulta['desde']));
            if ($desde === null) {
                return null;
            }
            $filtros['desde'] = $desde;
        }

        return $filtros;
    }

    /** -------------------- texto: Text --> UTC: Text | NULL -------------------- */
    private function normalizarDesde(string $texto): ?string
    {
        $zona = new \DateTimeZone('UTC');
        foreach (['Y-m-d H:i:s', 'Y-m-d\TH:i:s', 'Y-m-d\TH:i', 'Y-m-d'] as $formato) {
            $fecha = \DateTimeImmutable::createFromFormat($formato, $texto, $zona);
            $errores = \DateTimeImmutable::getLastErrors();
            if ($fecha !== false && $fecha->format($formato) === $texto
                && (!is_array($errores) || ($errores['warning_count'] === 0 && $errores['error_count'] === 0))) {
                return $fecha->format('Y-m-d H:i:s');
            }
        }
        return null;
    }

    /**
     * @return array{0: int, 1: array<string, mixed>}
     */
    private function detalle(int $idNodo, ?string $autorizacion): array
    {
        $sesion = $this->logica->comprobarSesion($this->token($autorizacion));
        if (!$sesion->ok) {
            return [401, ['ok' => false, 'mensaje' => 'La sesión no es válida.']];
        }

        $resultado = $this->logica->detalleZona($idNodo);
        if (!$resultado['ok']) {
            return [404, ['ok' => false, 'mensaje' => $resultado['mensaje']]];
        }

        return [200, [
            'ok' => true,
            'mensaje' => $resultado['mensaje'],
            'zona' => $resultado['zona'],
        ]];
    }

    /**
     * @return array{0: int, 1: array<string, mixed>}
     */
    private function detalleEstacion(int $idEstacion, ?string $autorizacion): array
    {
        $sesion = $this->logica->comprobarSesion($this->token($autorizacion));
        if (!$sesion->ok) {
            return [401, ['ok' => false, 'mensaje' => 'La sesión no es válida.']];
        }

        $resultado = $this->logica->detalleEstacionOficial($idEstacion);
        if (!$resultado['ok']) {
            return [404, ['ok' => false, 'mensaje' => $resultado['mensaje']]];
        }

        return [200, [
            'ok' => true,
            'mensaje' => $resultado['mensaje'],
            'zona' => $resultado['zona'],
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
