<?php

declare(strict_types=1);

use QueAire\Database\CorreoYaRegistrado;
use QueAire\Database\RepositorioUsuarios;

final class RepositorioMemoria implements RepositorioUsuarios
{
    /** @var array<int, array{id_usuario: int, nombre: string, apellidos: string, email: string, password_hash: string, foto_perfil: string, activo: bool, email_confirmado: bool, token_confirmacion: string, token_confirmacion_expira: string, token_recuperacion: string, token_recuperacion_expira: string, rol: string, id_rol: int, ultimo_acceso: ?string}> */
    public array $usuarios = [];

    /** @var array<string, int> */
    public array $roles = ['admin' => 1, 'usuario' => 3];

    private int $siguiente = 1;

    public function buscarPorEmail(string $email): ?array
    {
        foreach ($this->usuarios as $usuario) {
            if (strtolower($usuario['email']) === strtolower($email)) {
                return $this->fila($usuario);
            }
        }

        return null;
    }

    public function buscarPorId(int $idUsuario): ?array
    {
        if (!isset($this->usuarios[$idUsuario])) {
            return null;
        }

        return $this->fila($this->usuarios[$idUsuario]);
    }

    public function buscarPorTokenConfirmacion(string $token): ?array
    {
        if ($token === '') {
            return null;
        }
        foreach ($this->usuarios as $usuario) {
            if ($usuario['token_confirmacion'] === $token) {
                return $this->fila($usuario);
            }
        }

        return null;
    }

    public function buscarPorTokenRecuperacion(string $token): ?array
    {
        if ($token === '') {
            return null;
        }
        foreach ($this->usuarios as $usuario) {
            if ($usuario['token_recuperacion'] === $token) {
                return $this->fila($usuario);
            }
        }

        return null;
    }

    public function idRolPorNombre(string $nombreRol): ?int
    {
        return $this->roles[$nombreRol] ?? null;
    }

    public function crear(
        string $nombre,
        string $apellidos,
        string $email,
        string $passwordHash,
        int $idRol,
        bool $emailConfirmado = false,
        ?string $tokenConfirmacion = null,
        ?string $tokenExpiraUtc = null
    ): int {
        if ($this->buscarPorEmail($email) !== null) {
            throw new CorreoYaRegistrado();
        }

        $id = $this->siguiente++;
        $rol = array_search($idRol, $this->roles, true);
        $this->usuarios[$id] = [
            'id_usuario' => $id,
            'nombre' => $nombre,
            'apellidos' => $apellidos,
            'email' => $email,
            'password_hash' => $passwordHash,
            'foto_perfil' => '',
            'activo' => true,
            'email_confirmado' => $emailConfirmado,
            'token_confirmacion' => (string) ($tokenConfirmacion ?? ''),
            'token_confirmacion_expira' => (string) ($tokenExpiraUtc ?? ''),
            'token_recuperacion' => '',
            'token_recuperacion_expira' => '',
            'rol' => $rol === false ? '' : (string) $rol,
            'id_rol' => $idRol,
            'ultimo_acceso' => null,
        ];

        return $id;
    }

    public function registrarAcceso(int $idUsuario, string $fechaUtc): void
    {
        if (isset($this->usuarios[$idUsuario])) {
            $this->usuarios[$idUsuario]['ultimo_acceso'] = $fechaUtc;
        }
    }

    public function actualizarPerfil(
        int $idUsuario,
        string $nombre,
        string $apellidos,
        string $email,
        ?string $fotoPerfil,
        ?string $passwordHash = null
    ): void {
        if (!isset($this->usuarios[$idUsuario])) {
            return;
        }
        foreach ($this->usuarios as $otro) {
            if ($otro['id_usuario'] !== $idUsuario && strtolower($otro['email']) === strtolower($email)) {
                throw new CorreoYaRegistrado();
            }
        }
        $this->usuarios[$idUsuario]['nombre'] = $nombre;
        $this->usuarios[$idUsuario]['apellidos'] = $apellidos;
        $this->usuarios[$idUsuario]['email'] = $email;
        if ($fotoPerfil !== null) {
            $this->usuarios[$idUsuario]['foto_perfil'] = $fotoPerfil;
        }
        if ($passwordHash !== null) {
            $this->usuarios[$idUsuario]['password_hash'] = $passwordHash;
        }
    }

    public function desactivar(int $idUsuario): void
    {
        if (isset($this->usuarios[$idUsuario])) {
            $this->usuarios[$idUsuario]['activo'] = false;
            $this->usuarios[$idUsuario]['token_confirmacion'] = '';
            $this->usuarios[$idUsuario]['token_confirmacion_expira'] = '';
        }
    }

    public function eliminar(int $idUsuario): void
    {
        unset($this->usuarios[$idUsuario]);
    }

    public function listarTodos(): array
    {
        $salida = [];
        foreach ($this->usuarios as $usuario) {
            $n = $this->fila($usuario);
            unset(
                $n['password_hash'],
                $n['token_confirmacion'],
                $n['token_confirmacion_expira'],
                $n['token_recuperacion'],
                $n['token_recuperacion_expira'],
                $n['email_confirmado']
            );
            $salida[] = $n;
        }
        usort($salida, static fn (array $a, array $b): int => $a['id_usuario'] <=> $b['id_usuario']);

        return $salida;
    }

    public function actualizarPorAdmin(
        int $idUsuario,
        string $nombre,
        string $apellidos,
        string $email,
        bool $activo,
        int $idRol
    ): void {
        if (!isset($this->usuarios[$idUsuario])) {
            return;
        }
        foreach ($this->usuarios as $otro) {
            if ($otro['id_usuario'] !== $idUsuario && strtolower($otro['email']) === strtolower($email)) {
                throw new CorreoYaRegistrado();
            }
        }
        $rol = 'usuario';
        foreach ($this->roles as $nombreRol => $id) {
            if ($id === $idRol) {
                $rol = $nombreRol;
                break;
            }
        }
        $this->usuarios[$idUsuario]['nombre'] = $nombre;
        $this->usuarios[$idUsuario]['apellidos'] = $apellidos;
        $this->usuarios[$idUsuario]['email'] = $email;
        $this->usuarios[$idUsuario]['activo'] = $activo;
        $this->usuarios[$idUsuario]['id_rol'] = $idRol;
        $this->usuarios[$idUsuario]['rol'] = $rol;
    }

    public function actualizarPassword(int $idUsuario, string $passwordHash): void
    {
        if (isset($this->usuarios[$idUsuario])) {
            $this->usuarios[$idUsuario]['password_hash'] = $passwordHash;
        }
    }

    public function reiniciarRegistroPendiente(
        int $idUsuario,
        string $nombre,
        string $apellidos,
        string $passwordHash,
        string $tokenConfirmacion,
        string $tokenExpiraUtc
    ): void {
        if (!isset($this->usuarios[$idUsuario])) {
            return;
        }
        $this->usuarios[$idUsuario]['nombre'] = $nombre;
        $this->usuarios[$idUsuario]['apellidos'] = $apellidos;
        $this->usuarios[$idUsuario]['password_hash'] = $passwordHash;
        $this->usuarios[$idUsuario]['activo'] = true;
        $this->usuarios[$idUsuario]['email_confirmado'] = false;
        $this->usuarios[$idUsuario]['token_confirmacion'] = $tokenConfirmacion;
        $this->usuarios[$idUsuario]['token_confirmacion_expira'] = $tokenExpiraUtc;
    }

    public function marcarEmailConfirmado(int $idUsuario): void
    {
        if (!isset($this->usuarios[$idUsuario])) {
            return;
        }
        $this->usuarios[$idUsuario]['email_confirmado'] = true;
        $this->usuarios[$idUsuario]['token_confirmacion'] = '';
        $this->usuarios[$idUsuario]['token_confirmacion_expira'] = '';
    }

    public function guardarTokenRecuperacion(
        int $idUsuario,
        string $tokenRecuperacion,
        string $tokenExpiraUtc
    ): void {
        if (!isset($this->usuarios[$idUsuario])) {
            return;
        }
        $this->usuarios[$idUsuario]['token_recuperacion'] = $tokenRecuperacion;
        $this->usuarios[$idUsuario]['token_recuperacion_expira'] = $tokenExpiraUtc;
    }

    public function restablecerPasswordConToken(int $idUsuario, string $passwordHash): void
    {
        if (!isset($this->usuarios[$idUsuario])) {
            return;
        }
        $this->usuarios[$idUsuario]['password_hash'] = $passwordHash;
        $this->usuarios[$idUsuario]['token_recuperacion'] = '';
        $this->usuarios[$idUsuario]['token_recuperacion_expira'] = '';
    }

    /**
     * @param array{id_usuario: int, nombre: string, apellidos: string, email: string, password_hash: string, foto_perfil?: string, activo: bool, email_confirmado?: bool, token_confirmacion?: string, token_confirmacion_expira?: string, token_recuperacion?: string, token_recuperacion_expira?: string, rol: string} $usuario
     * @return array{id_usuario: int, nombre: string, apellidos: string, email: string, password_hash: string, foto_perfil: string, activo: bool, email_confirmado: bool, token_confirmacion: string, token_confirmacion_expira: string, token_recuperacion: string, token_recuperacion_expira: string, rol: string}
     */
    private function fila(array $usuario): array
    {
        return [
            'id_usuario' => $usuario['id_usuario'],
            'nombre' => $usuario['nombre'],
            'apellidos' => $usuario['apellidos'],
            'email' => $usuario['email'],
            'password_hash' => $usuario['password_hash'],
            'foto_perfil' => (string) ($usuario['foto_perfil'] ?? ''),
            'activo' => $usuario['activo'],
            'email_confirmado' => (bool) ($usuario['email_confirmado'] ?? false),
            'token_confirmacion' => (string) ($usuario['token_confirmacion'] ?? ''),
            'token_confirmacion_expira' => (string) ($usuario['token_confirmacion_expira'] ?? ''),
            'token_recuperacion' => (string) ($usuario['token_recuperacion'] ?? ''),
            'token_recuperacion_expira' => (string) ($usuario['token_recuperacion_expira'] ?? ''),
            'rol' => $usuario['rol'],
        ];
    }
}
