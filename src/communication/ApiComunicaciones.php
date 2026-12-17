<?php

declare(strict_types=1);

namespace QueAire\Communication;

use QueAire\BusinessLogic\Logica;

final class ApiComunicaciones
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
        if ($metodo === 'OPTIONS') {
            return [204, null];
        }

        if ($metodo === 'GET' && $ruta === '/api/comunicaciones') {
            return $this->listar($autorizacion);
        }
        if ($metodo === 'POST' && $ruta === '/api/comunicaciones') {
            return $this->crear($cuerpo ?? [], $autorizacion);
        }
        if ($metodo === 'GET' && preg_match('#^/api/comunicaciones/(\d+)$#', $ruta, $m) === 1) {
            return $this->obtener((int) $m[1], $autorizacion);
        }
        if ($metodo === 'POST' && preg_match('#^/api/comunicaciones/(\d+)/mensajes$#', $ruta, $m) === 1) {
            return $this->responder((int) $m[1], $cuerpo ?? [], $autorizacion);
        }
        if ($metodo === 'DELETE' && preg_match('#^/api/comunicaciones/(\d+)$#', $ruta, $m) === 1) {
            return $this->borrar((int) $m[1], $autorizacion);
        }

        return [404, ['ok' => false, 'mensaje' => 'Ruta no encontrada.']];
    }

    /**
     * @return array{0: int, 1: array<string, mixed>}
     */
    private function listar(?string $autorizacion): array
    {
        $resultado = $this->logica->listarHilos($this->token($autorizacion));

        return [$this->estado($resultado['codigo']), [
            'ok' => $resultado['ok'],
            'mensaje' => $resultado['mensaje'],
            'hilos' => $resultado['hilos'],
        ]];
    }

    /**
     * @return array{0: int, 1: array<string, mixed>}
     */
    private function obtener(int $idHilo, ?string $autorizacion): array
    {
        $resultado = $this->logica->obtenerHilo($this->token($autorizacion), $idHilo);

        return [$this->estado($resultado['codigo']), [
            'ok' => $resultado['ok'],
            'mensaje' => $resultado['mensaje'],
            'hilo' => $resultado['hilo'],
            'mensajes' => $resultado['mensajes'],
        ]];
    }

    /**
     * @param array<string, mixed> $cuerpo
     * @return array{0: int, 1: array<string, mixed>}
     */
    private function crear(array $cuerpo, ?string $autorizacion): array
    {
        $idUsuario = $cuerpo['id_usuario'] ?? 0;
        $resultado = $this->logica->crearHilo(
            $this->token($autorizacion),
            $this->texto($cuerpo, 'asunto'),
            $this->texto($cuerpo, 'cuerpo'),
            $this->texto($cuerpo, 'alcance') ?: 'usuario',
            is_numeric($idUsuario) ? (int) $idUsuario : 0
        );

        return [$this->estado($resultado['codigo']), [
            'ok' => $resultado['ok'],
            'mensaje' => $resultado['mensaje'],
            'hilo' => $resultado['hilo'],
            'mensajes' => $resultado['mensajes'],
        ]];
    }

    /**
     * @param array<string, mixed> $cuerpo
     * @return array{0: int, 1: array<string, mixed>}
     */
    private function responder(int $idHilo, array $cuerpo, ?string $autorizacion): array
    {
        $resultado = $this->logica->responderHilo(
            $this->token($autorizacion),
            $idHilo,
            $this->texto($cuerpo, 'cuerpo')
        );

        return [$this->estado($resultado['codigo']), [
            'ok' => $resultado['ok'],
            'mensaje' => $resultado['mensaje'],
            'hilo' => $resultado['hilo'],
            'mensajes' => $resultado['mensajes'],
        ]];
    }

    /**
     * @return array{0: int, 1: array<string, mixed>}
     */
    private function borrar(int $idHilo, ?string $autorizacion): array
    {
        $resultado = $this->logica->borrarHilo($this->token($autorizacion), $idHilo);

        return [$this->estado($resultado['codigo']), [
            'ok' => $resultado['ok'],
            'mensaje' => $resultado['mensaje'],
        ]];
    }

    private function estado(string $codigo): int
    {
        return match ($codigo) {
            'ok' => 200,
            'datos_invalidos' => 400,
            'sesion_invalida', 'cuenta_inactiva' => 401,
            'sin_permiso' => 403,
            default => 500,
        };
    }

    /**
     * @param array<string, mixed> $cuerpo
     */
    private function texto(array $cuerpo, string $campo): string
    {
        $valor = $cuerpo[$campo] ?? '';

        return is_string($valor) ? $valor : '';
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
