<?php

declare(strict_types=1);

namespace QueAire\Database;

interface RepositorioUsuarios
{
    /**
     * @return array{
     *   id_usuario: int,
     *   nombre: string,
     *   apellidos: string,
     *   email: string,
     *   password_hash: string,
     *   foto_perfil: string,
     *   activo: bool,
     *   email_confirmado: bool,
     *   token_confirmacion: string,
     *   token_confirmacion_expira: string,
     *   token_recuperacion: string,
     *   token_recuperacion_expira: string,
     *   rol: string
     * }|null
     */
    public function buscarPorEmail(string $email): ?array;

    /**
     * @return array{
     *   id_usuario: int,
     *   nombre: string,
     *   apellidos: string,
     *   email: string,
     *   password_hash: string,
     *   foto_perfil: string,
     *   activo: bool,
     *   email_confirmado: bool,
     *   token_confirmacion: string,
     *   token_confirmacion_expira: string,
     *   token_recuperacion: string,
     *   token_recuperacion_expira: string,
     *   rol: string
     * }|null
     */
    public function buscarPorId(int $idUsuario): ?array;

    /**
     * @return array{
     *   id_usuario: int,
     *   nombre: string,
     *   apellidos: string,
     *   email: string,
     *   password_hash: string,
     *   foto_perfil: string,
     *   activo: bool,
     *   email_confirmado: bool,
     *   token_confirmacion: string,
     *   token_confirmacion_expira: string,
     *   token_recuperacion: string,
     *   token_recuperacion_expira: string,
     *   rol: string
     * }|null
     */
    public function buscarPorTokenConfirmacion(string $token): ?array;

    /**
     * @return array{
     *   id_usuario: int,
     *   nombre: string,
     *   apellidos: string,
     *   email: string,
     *   password_hash: string,
     *   foto_perfil: string,
     *   activo: bool,
     *   email_confirmado: bool,
     *   token_confirmacion: string,
     *   token_confirmacion_expira: string,
     *   token_recuperacion: string,
     *   token_recuperacion_expira: string,
     *   rol: string
     * }|null
     */
    public function buscarPorTokenRecuperacion(string $token): ?array;

    public function idRolPorNombre(string $nombreRol): ?int;

    /**
     * @throws CorreoYaRegistrado
     */
    public function crear(
        string $nombre,
        string $apellidos,
        string $email,
        string $passwordHash,
        int $idRol,
        bool $emailConfirmado = false,
        ?string $tokenConfirmacion = null,
        ?string $tokenExpiraUtc = null
    ): int;

    public function registrarAcceso(int $idUsuario, string $fechaUtc): void;

    /**
     * @throws CorreoYaRegistrado
     */
    public function actualizarPerfil(
        int $idUsuario,
        string $nombre,
        string $apellidos,
        string $email,
        ?string $fotoPerfil,
        ?string $passwordHash = null
    ): void;

    /** Baja lógica: activo = FALSE. */
    public function desactivar(int $idUsuario): void;

    /** Borrado físico del usuario; libera sus sensores (siguen en stock) y borra mediciones/comunicaciones. */
    public function eliminar(int $idUsuario): void;

    /**
     * @return list<array{
     *   id_usuario: int,
     *   nombre: string,
     *   apellidos: string,
     *   email: string,
     *   foto_perfil: string,
     *   activo: bool,
     *   rol: string
     * }>
     */
    public function listarTodos(): array;

    /**
     * @throws CorreoYaRegistrado
     */
    public function actualizarPorAdmin(
        int $idUsuario,
        string $nombre,
        string $apellidos,
        string $email,
        bool $activo,
        int $idRol
    ): void;

    public function actualizarPassword(int $idUsuario, string $passwordHash): void;

    /** Reinicia registro pendiente / reactivación tras baja. */
    public function reiniciarRegistroPendiente(
        int $idUsuario,
        string $nombre,
        string $apellidos,
        string $passwordHash,
        string $tokenConfirmacion,
        string $tokenExpiraUtc
    ): void;

    public function marcarEmailConfirmado(int $idUsuario): void;

    public function guardarTokenRecuperacion(
        int $idUsuario,
        string $tokenRecuperacion,
        string $tokenExpiraUtc
    ): void;

    public function restablecerPasswordConToken(int $idUsuario, string $passwordHash): void;
}
