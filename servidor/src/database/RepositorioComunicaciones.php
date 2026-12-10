<?php

declare(strict_types=1);

namespace QueAire\Database;

interface RepositorioComunicaciones
{
    /**
     * @return list<array{id_hilo: int, asunto: string, alcance: string, id_usuario: ?int, id_creador: int, estado: string, creado_en: string, actualizado_en: string, autor_nombre: string, ultimo_extracto: string, ultimo_autor_rol: string}>
     */
    public function listarParaUsuario(int $idUsuario): array;

    /**
     * @return list<array{id_hilo: int, asunto: string, alcance: string, id_usuario: ?int, id_creador: int, estado: string, creado_en: string, actualizado_en: string, autor_nombre: string, ultimo_extracto: string, ultimo_autor_rol: string}>
     */
    public function listarTodos(?int $idUsuarioOcultas = null): array;

    /**
     * @return array{id_hilo: int, asunto: string, alcance: string, id_usuario: ?int, id_creador: int, estado: string, creado_en: string, actualizado_en: string, autor_nombre: string, ultimo_extracto: string, ultimo_autor_rol: string}|null
     */
    public function buscarHilo(int $idHilo): ?array;

    /**
     * @return list<array{id_mensaje: int, id_hilo: int, id_autor: int, autor_nombre: string, autor_rol: string, cuerpo: string, creado_en: string}>
     */
    public function listarMensajes(int $idHilo): array;

    public function crearHilo(
        string $asunto,
        string $alcance,
        ?int $idUsuario,
        int $idCreador,
        string $cuerpo
    ): int;

    public function anadirMensaje(int $idHilo, int $idAutor, string $cuerpo): int;

    /** Oculta el hilo solo en la bandeja de ese usuario/admin (no borra de BD). */
    public function ocultarParaUsuario(int $idHilo, int $idUsuario): void;

    public function estaOcultoParaUsuario(int $idHilo, int $idUsuario): bool;
}
