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
        if ($metodo === 'GET' && $ruta === '/api/nodos/contaminantes') {
            return $this->contaminantes($autorizacion);
        }
        if ($metodo === 'POST' && $ruta === '/api/nodos') {
            return $this->crear($cuerpo, $autorizacion);
        }
        if ($metodo === 'PUT' && preg_match('#^/api/nodos/(\d+)$#', $ruta, $m) === 1) {
            return $this->actualizar((int) $m[1], $cuerpo, $autorizacion);
        }
        if ($metodo === 'DELETE' && preg_match('#^/api/nodos/(\d+)$#', $ruta, $m) === 1) {
            return $this->desactivar((int) $m[1], $autorizacion);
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
            return [$this->estado($resultado['codigo']), [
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

    /**
     * @return array{0: int, 1: array<string, mixed>}
     */
    private function contaminantes(?string $autorizacion): array
    {
        $resultado = $this->logica->contaminantesAdmin($this->token($autorizacion));

        return [$this->estado($resultado['codigo']), [
            'ok' => $resultado['ok'],
            'mensaje' => $resultado['mensaje'],
            'contaminantes' => $resultado['contaminantes'],
        ]];
    }

    /**
     * @param array<string, mixed>|null $cuerpo
     * @return array{0: int, 1: array<string, mixed>}
     */
    private function crear(?array $cuerpo, ?string $autorizacion): array
    {
        $resultado = $this->logica->crearNodoAdmin($this->token($autorizacion), $cuerpo ?? []);

        return [$this->estado($resultado->codigo), [
            'ok' => $resultado->ok,
            'mensaje' => $resultado->mensaje,
        ]];
    }

    /**
     * @param array<string, mixed>|null $cuerpo
     * @return array{0: int, 1: array<string, mixed>}
     */
    private function actualizar(int $idNodo, ?array $cuerpo, ?string $autorizacion): array
    {
        $resultado = $this->logica->actualizarNodoAdmin(
            $this->token($autorizacion),
            $idNodo,
            $cuerpo ?? []
        );

        return [$this->estado($resultado->codigo), [
            'ok' => $resultado->ok,
            'mensaje' => $resultado->mensaje,
        ]];
    }

    /**
     * @return array{0: int, 1: array<string, mixed>}
     */
    private function desactivar(int $idNodo, ?string $autorizacion): array
    {
        $resultado = $this->logica->desactivarNodoAdmin($this->token($autorizacion), $idNodo);

        return [$this->estado($resultado->codigo), [
            'ok' => $resultado->ok,
            'mensaje' => $resultado->mensaje,
        ]];
    }

    private function estado(string $codigo): int
    {
        return match ($codigo) {
            'sesion_invalida', 'cuenta_inactiva' => 401,
            'sin_permiso' => 403,
            'no_encontrado' => 404,
            'datos_invalidos', 'correo_registrado' => 400,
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
