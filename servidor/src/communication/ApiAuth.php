<?php

declare(strict_types=1);

namespace QueAire\Communication;

use QueAire\BusinessLogic\Logica;

final class ApiAuth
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

        if ($metodo === 'POST' && $ruta === '/api/registro') {
            return $this->registro($cuerpo ?? []);
        }
        if ($metodo === 'GET' && $ruta === '/api/confirmar-correo') {
            $token = isset($_GET['token']) && is_string($_GET['token']) ? $_GET['token'] : '';

            return $this->confirmarCorreo($token);
        }
        if ($metodo === 'POST' && $ruta === '/api/confirmar-correo') {
            return $this->confirmarCorreo($this->texto($cuerpo ?? [], 'token'));
        }
        if ($metodo === 'POST' && $ruta === '/api/recuperar') {
            return $this->recuperar($cuerpo ?? []);
        }
        if ($metodo === 'POST' && $ruta === '/api/restablecer') {
            return $this->restablecer($cuerpo ?? []);
        }
        if ($metodo === 'POST' && $ruta === '/api/login') {
            return $this->login($cuerpo ?? []);
        }
        if ($metodo === 'POST' && $ruta === '/api/logout') {
            $this->logica->cerrarSesion($this->token($autorizacion));

            return [200, ['ok' => true, 'mensaje' => 'Sesión cerrada.']];
        }
        if ($metodo === 'GET' && $ruta === '/api/sesion') {
            return $this->sesion($autorizacion);
        }
        if ($metodo === 'PUT' && $ruta === '/api/perfil') {
            return $this->perfil($cuerpo ?? [], $autorizacion);
        }
        if ($metodo === 'DELETE' && $ruta === '/api/cuenta') {
            return $this->borrarCuenta($cuerpo ?? [], $autorizacion);
        }
        if ($metodo === 'GET' && $ruta === '/api/usuarios') {
            return $this->listarUsuarios($autorizacion);
        }
        if ($metodo === 'POST' && $ruta === '/api/usuarios') {
            return $this->crearUsuarioAdmin($cuerpo ?? [], $autorizacion);
        }
        if ($metodo === 'PUT' && preg_match('#^/api/usuarios/(\d+)$#', $ruta, $m) === 1) {
            return $this->actualizarUsuarioAdmin((int) $m[1], $cuerpo ?? [], $autorizacion);
        }
        if ($metodo === 'DELETE' && preg_match('#^/api/usuarios/(\d+)$#', $ruta, $m) === 1) {
            return $this->borrarUsuarioAdmin((int) $m[1], $autorizacion);
        }
        if ($metodo === 'POST' && preg_match('#^/api/usuarios/(\d+)/password$#', $ruta, $m) === 1) {
            return $this->generarPasswordAdmin((int) $m[1], $autorizacion);
        }
        if ($metodo === 'GET' && $ruta === '/api/notificaciones') {
            return $this->listarNotificaciones($autorizacion);
        }
        if ($metodo === 'POST' && preg_match('#^/api/notificaciones/(\d+)/leida$#', $ruta, $m) === 1) {
            return $this->marcarNotificacionLeida((int) $m[1], $autorizacion);
        }
        if ($metodo === 'DELETE' && $ruta === '/api/notificaciones') {
            return $this->borrarNotificaciones($autorizacion);
        }
        if ($metodo === 'POST' && $ruta === '/api/incidencias') {
            return $this->crearIncidencia($cuerpo ?? [], $autorizacion);
        }
        if ($metodo === 'GET' && $ruta === '/api/comunicaciones') {
            return $this->listarConversaciones($autorizacion);
        }
        if ($metodo === 'POST' && $ruta === '/api/comunicaciones') {
            return $this->crearConversacion($cuerpo ?? [], $autorizacion);
        }
        if ($metodo === 'GET' && preg_match('#^/api/comunicaciones/(\d+)$#', $ruta, $m) === 1) {
            return $this->verConversacion((int) $m[1], $autorizacion);
        }
        if ($metodo === 'POST' && preg_match('#^/api/comunicaciones/(\d+)/mensajes$#', $ruta, $m) === 1) {
            return $this->enviarMensaje((int) $m[1], $cuerpo ?? [], $autorizacion);
        }
        if ($metodo === 'POST' && preg_match('#^/api/comunicaciones/(\d+)/cerrar$#', $ruta, $m) === 1) {
            return $this->cerrarConversacion((int) $m[1], $autorizacion);
        }

        return [404, ['ok' => false, 'mensaje' => 'Ruta no encontrada.']];
    }

    /**
     * @param array<string, mixed> $cuerpo
     * @return array{0: int, 1: array<string, mixed>}
     */
    private function registro(array $cuerpo): array
    {
        $resultado = $this->logica->registrar(
            $this->texto($cuerpo, 'nombre'),
            $this->texto($cuerpo, 'apellidos'),
            $this->texto($cuerpo, 'email'),
            $this->texto($cuerpo, 'password')
        );
        $json = $resultado->aJson();
        unset($json['token']);

        return [$this->estado($resultado->codigo), $json];
    }

    /**
     * @return array{0: int, 1: array<string, mixed>}
     */
    private function confirmarCorreo(string $token): array
    {
        $resultado = $this->logica->confirmarCorreo($token);
        $json = $resultado->aJson();
        unset($json['token']);

        return [$this->estado($resultado->codigo), $json];
    }

    /**
     * @param array<string, mixed> $cuerpo
     * @return array{0: int, 1: array<string, mixed>}
     */
    private function recuperar(array $cuerpo): array
    {
        $resultado = $this->logica->solicitarRecuperacion($this->texto($cuerpo, 'email'));
        $json = $resultado->aJson();
        unset($json['token']);

        return [$this->estado($resultado->codigo), $json];
    }

    /**
     * @param array<string, mixed> $cuerpo
     * @return array{0: int, 1: array<string, mixed>}
     */
    private function restablecer(array $cuerpo): array
    {
        $resultado = $this->logica->restablecerPassword(
            $this->texto($cuerpo, 'token'),
            $this->texto($cuerpo, 'password')
        );
        $json = $resultado->aJson();
        unset($json['token']);

        return [$this->estado($resultado->codigo), $json];
    }

    /**
     * @param array<string, mixed> $cuerpo
     * @return array{0: int, 1: array<string, mixed>}
     */
    private function login(array $cuerpo): array
    {
        $resultado = $this->logica->iniciarSesion(
            $this->texto($cuerpo, 'email'),
            $this->texto($cuerpo, 'password')
        );

        return [$this->estado($resultado->codigo), $resultado->aJson()];
    }

    /**
     * @return array{0: int, 1: array<string, mixed>}
     */
    private function sesion(?string $autorizacion): array
    {
        $resultado = $this->logica->comprobarSesion($this->token($autorizacion));
        $json = $resultado->aJson();
        unset($json['token']);

        return [$this->estado($resultado->codigo), $json];
    }

    /**
     * @param array<string, mixed> $cuerpo
     * @return array{0: int, 1: array<string, mixed>}
     */
    private function perfil(array $cuerpo, ?string $autorizacion): array
    {
        $token = $this->token($autorizacion);
        $quitarFoto = ($cuerpo['quitar_foto'] ?? false) === true;
        $rutaFoto = '';
        if (!$quitarFoto) {
            $rutaFoto = $this->guardarFotoSiViene($cuerpo, $token);
            if ($rutaFoto === false) {
                return [400, ['ok' => false, 'mensaje' => 'La foto de perfil no es válida.']];
            }
        }

        $resultado = $this->logica->actualizarPerfil(
            $token,
            $this->texto($cuerpo, 'nombre'),
            $this->texto($cuerpo, 'apellidos'),
            $this->texto($cuerpo, 'email'),
            $this->texto($cuerpo, 'password'),
            $rutaFoto,
            $this->texto($cuerpo, 'password_nueva'),
            $quitarFoto
        );
        $json = $resultado->aJson();
        unset($json['token']);

        return [$this->estado($resultado->codigo), $json];
    }

    /**
     * @param array<string, mixed> $cuerpo
     * @return array{0: int, 1: array<string, mixed>}
     */
    private function borrarCuenta(array $cuerpo, ?string $autorizacion): array
    {
        $resultado = $this->logica->borrarCuenta(
            $this->token($autorizacion),
            $this->texto($cuerpo, 'password')
        );
        $json = $resultado->aJson();
        unset($json['token'], $json['usuario']);

        return [$this->estado($resultado->codigo), $json];
    }

    /**
     * @return array{0: int, 1: array<string, mixed>}
     */
    private function listarUsuarios(?string $autorizacion): array
    {
        $resultado = $this->logica->listarUsuarios($this->token($autorizacion));

        return [$this->estado($resultado['codigo']), [
            'ok' => $resultado['ok'],
            'mensaje' => $resultado['mensaje'],
            'usuarios' => $resultado['usuarios'],
        ]];
    }

    /**
     * @param array<string, mixed> $cuerpo
     * @return array{0: int, 1: array<string, mixed>}
     */
    private function crearUsuarioAdmin(array $cuerpo, ?string $autorizacion): array
    {
        $resultado = $this->logica->crearUsuarioAdmin(
            $this->token($autorizacion),
            $this->texto($cuerpo, 'nombre'),
            $this->texto($cuerpo, 'apellidos'),
            $this->texto($cuerpo, 'email'),
            $this->texto($cuerpo, 'rol')
        );

        return [$this->estado($resultado['codigo']), [
            'ok' => $resultado['ok'],
            'mensaje' => $resultado['mensaje'],
            'password_temporal' => $resultado['password_temporal'],
            'usuario' => $resultado['usuario'],
        ]];
    }

    /**
     * @param array<string, mixed> $cuerpo
     * @return array{0: int, 1: array<string, mixed>}
     */
    private function actualizarUsuarioAdmin(int $idUsuario, array $cuerpo, ?string $autorizacion): array
    {
        $activo = $cuerpo['activo'] ?? true;
        $resultado = $this->logica->actualizarUsuarioAdmin(
            $this->token($autorizacion),
            $idUsuario,
            $this->texto($cuerpo, 'nombre'),
            $this->texto($cuerpo, 'apellidos'),
            $this->texto($cuerpo, 'email'),
            is_bool($activo) ? $activo : filter_var($activo, FILTER_VALIDATE_BOOLEAN),
            $this->texto($cuerpo, 'rol')
        );
        $json = $resultado->aJson();
        unset($json['token']);

        return [$this->estado($resultado->codigo), $json];
    }

    /**
     * @return array{0: int, 1: array<string, mixed>}
     */
    private function borrarUsuarioAdmin(int $idUsuario, ?string $autorizacion): array
    {
        $resultado = $this->logica->borrarUsuarioAdmin($this->token($autorizacion), $idUsuario);
        $json = $resultado->aJson();
        unset($json['token']);

        return [$this->estado($resultado->codigo), $json];
    }

    /**
     * @return array{0: int, 1: array<string, mixed>}
     */
    private function generarPasswordAdmin(int $idUsuario, ?string $autorizacion): array
    {
        $resultado = $this->logica->generarPasswordAdmin($this->token($autorizacion), $idUsuario);

        return [$this->estado($resultado['codigo']), [
            'ok' => $resultado['ok'],
            'mensaje' => $resultado['mensaje'],
            'password_temporal' => $resultado['password_temporal'],
            'usuario' => $resultado['usuario'],
        ]];
    }

    /**
     * Guarda la imagen en public/perfiles y devuelve la ruta relativa.
     * Cadena vacía = no hay foto nueva. false = la imagen no sirve.
     */
    private function guardarFotoSiViene(array $cuerpo, string $token): string|false
    {
        $base64 = $this->texto($cuerpo, 'foto_base64');
        if ($base64 === '') {
            return '';
        }

        if (!preg_match('#^data:image/(png|jpe?g|webp);base64,#i', $base64, $tipo)) {
            return false;
        }
        $extension = strtolower($tipo[1]) === 'jpeg' ? 'jpg' : strtolower($tipo[1]);
        $binario = base64_decode(substr($base64, strpos($base64, ',') + 1), true);
        if ($binario === false || $binario === '' || strlen($binario) > 2_000_000) {
            return false;
        }

        $sesion = $this->logica->comprobarSesion($token);
        if (!$sesion->ok) {
            return false;
        }

        $carpeta = dirname(__DIR__, 2) . '/public/perfiles';
        if (!is_dir($carpeta) && !mkdir($carpeta, 0775, true) && !is_dir($carpeta)) {
            return false;
        }

        $nombre = 'u_' . $sesion->usuario['id_usuario'] . '.' . $extension;
        $rutaCompleta = $carpeta . DIRECTORY_SEPARATOR . $nombre;
        if (file_put_contents($rutaCompleta, $binario) === false) {
            return false;
        }

        return 'perfiles/' . $nombre;
    }

    /**
     * @return array{0: int, 1: array<string, mixed>}
     */
    private function listarNotificaciones(?string $autorizacion): array
    {
        $resultado = $this->logica->listarNotificaciones($this->token($autorizacion));

        return [$this->estado($resultado['codigo']), [
            'ok' => $resultado['ok'],
            'mensaje' => $resultado['mensaje'],
            'notificaciones' => $resultado['notificaciones'],
            'sin_leer' => $resultado['sin_leer'],
        ]];
    }

    /**
     * @return array{0: int, 1: array<string, mixed>}
     */
    private function marcarNotificacionLeida(int $idNotificacion, ?string $autorizacion): array
    {
        $resultado = $this->logica->marcarNotificacionLeida($this->token($autorizacion), $idNotificacion);
        $json = $resultado->aJson();
        unset($json['token']);

        return [$this->estado($resultado->codigo), $json];
    }

    /**
     * @return array{0: int, 1: array<string, mixed>}
     */
    private function borrarNotificaciones(?string $autorizacion): array
    {
        $resultado = $this->logica->borrarNotificaciones($this->token($autorizacion));
        $json = $resultado->aJson();
        unset($json['token']);

        return [$this->estado($resultado->codigo), $json];
    }

    /**
     * @param array<string, mixed> $cuerpo
     * @return array{0: int, 1: array<string, mixed>}
     */
    private function crearIncidencia(array $cuerpo, ?string $autorizacion): array
    {
        $resultado = $this->logica->crearIncidencia(
            $this->token($autorizacion),
            $this->texto($cuerpo, 'asunto'),
            $this->texto($cuerpo, 'mensaje')
        );
        $json = $resultado->aJson();
        unset($json['token']);

        return [$this->estado($resultado->codigo), $json];
    }

    /**
     * @return array{0: int, 1: array<string, mixed>}
     */
    private function listarConversaciones(?string $autorizacion): array
    {
        $resultado = $this->logica->listarConversaciones($this->token($autorizacion));

        return [$this->estado($resultado['codigo']), [
            'ok' => $resultado['ok'],
            'mensaje' => $resultado['mensaje'],
            'conversaciones' => $resultado['conversaciones'],
        ]];
    }

    /**
     * @param array<string, mixed> $cuerpo
     * @return array{0: int, 1: array<string, mixed>}
     */
    private function crearConversacion(array $cuerpo, ?string $autorizacion): array
    {
        $resultado = $this->logica->crearConversacion(
            $this->token($autorizacion),
            $this->texto($cuerpo, 'asunto'),
            $this->texto($cuerpo, 'mensaje')
        );

        return [$this->estado($resultado['codigo']), [
            'ok' => $resultado['ok'],
            'mensaje' => $resultado['mensaje'],
            'id_conversacion' => $resultado['id_conversacion'],
        ]];
    }

    /**
     * @return array{0: int, 1: array<string, mixed>}
     */
    private function verConversacion(int $idConversacion, ?string $autorizacion): array
    {
        $resultado = $this->logica->verConversacion($this->token($autorizacion), $idConversacion);

        return [$this->estado($resultado['codigo']), [
            'ok' => $resultado['ok'],
            'mensaje' => $resultado['mensaje'],
            'conversacion' => $resultado['conversacion'],
            'mensajes' => $resultado['mensajes'],
        ]];
    }

    /**
     * @param array<string, mixed> $cuerpo
     * @return array{0: int, 1: array<string, mixed>}
     */
    private function enviarMensaje(int $idConversacion, array $cuerpo, ?string $autorizacion): array
    {
        $resultado = $this->logica->enviarMensaje(
            $this->token($autorizacion),
            $idConversacion,
            $this->texto($cuerpo, 'texto')
        );
        $json = $resultado->aJson();
        unset($json['token']);

        return [$this->estado($resultado->codigo), $json];
    }

    /**
     * @return array{0: int, 1: array<string, mixed>}
     */
    private function cerrarConversacion(int $idConversacion, ?string $autorizacion): array
    {
        $resultado = $this->logica->cerrarConversacion($this->token($autorizacion), $idConversacion);
        $json = $resultado->aJson();
        unset($json['token']);

        return [$this->estado($resultado->codigo), $json];
    }

    private function estado(string $codigo): int
    {
        return match ($codigo) {
            'ok' => 200,
            'datos_invalidos', 'token_confirmacion_invalido', 'token_recuperacion_invalido' => 400,
            'correo_registrado' => 409,
            'credenciales_invalidas', 'cuenta_inactiva', 'sesion_invalida', 'correo_no_confirmado' => 401,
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
