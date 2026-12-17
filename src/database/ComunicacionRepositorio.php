<?php

declare(strict_types=1);

namespace QueAire\Database;

use PDO;
use Throwable;

final class ComunicacionRepositorio implements RepositorioComunicaciones
{
    public function __construct(private PDO $pdo)
    {
    }

    public function listarParaUsuario(int $idUsuario): array
    {
        // Solo incidencias abiertas por el propio usuario (no avisos de admin).
        try {
            $sql = $this->sqlListado() . '
                WHERE h.alcance = \'usuario\'
                  AND h.id_usuario = ?
                  AND h.id_creador = ?
                  AND NOT EXISTS (
                    SELECT 1 FROM COMUNICACION_OCULTA o
                    WHERE o.id_hilo = h.id_hilo AND o.id_usuario = ?
                  )
                ORDER BY h.actualizado_en DESC';
            $stmt = $this->pdo->prepare($sql);
            $stmt->execute([$idUsuario, $idUsuario, $idUsuario]);
        } catch (Throwable) {
            // Sin tabla OCULTA aún: lista sin filtro de bandeja.
            $sql = $this->sqlListado() . '
                WHERE h.alcance = \'usuario\'
                  AND h.id_usuario = ?
                  AND h.id_creador = ?
                ORDER BY h.actualizado_en DESC';
            $stmt = $this->pdo->prepare($sql);
            $stmt->execute([$idUsuario, $idUsuario]);
        }

        return array_map([$this, 'normalizarHilo'], $stmt->fetchAll() ?: []);
    }

    public function listarTodos(?int $idUsuarioOcultas = null): array
    {
        if ($idUsuarioOcultas !== null && $idUsuarioOcultas > 0) {
            try {
                $sql = $this->sqlListado() . '
                    WHERE NOT EXISTS (
                      SELECT 1 FROM COMUNICACION_OCULTA o
                      WHERE o.id_hilo = h.id_hilo AND o.id_usuario = ?
                    )
                    ORDER BY h.actualizado_en DESC';
                $stmt = $this->pdo->prepare($sql);
                $stmt->execute([$idUsuarioOcultas]);

                return array_map([$this, 'normalizarHilo'], $stmt->fetchAll() ?: []);
            } catch (Throwable) {
                // Sin tabla OCULTA: cae al listado completo.
            }
        }

        $sql = $this->sqlListado() . ' ORDER BY h.actualizado_en DESC';
        $filas = $this->pdo->query($sql)->fetchAll() ?: [];

        return array_map([$this, 'normalizarHilo'], $filas);
    }

    public function buscarHilo(int $idHilo): ?array
    {
        $sql = $this->sqlListado() . ' WHERE h.id_hilo = ? LIMIT 1';
        $stmt = $this->pdo->prepare($sql);
        $stmt->execute([$idHilo]);
        $fila = $stmt->fetch();

        return $fila === false ? null : $this->normalizarHilo($fila);
    }

    public function listarMensajes(int $idHilo): array
    {
        $stmt = $this->pdo->prepare(
            'SELECT m.id_mensaje, m.id_hilo, m.id_autor, m.cuerpo, m.creado_en,
                    u.nombre AS autor_nombre, r.nombre AS autor_rol
             FROM COMUNICACION_MENSAJE m
             JOIN USUARIO u ON u.id_usuario = m.id_autor
             JOIN ROLES r ON r.id_rol = u.id_rol
             WHERE m.id_hilo = ?
             ORDER BY m.creado_en ASC, m.id_mensaje ASC'
        );
        $stmt->execute([$idHilo]);
        $out = [];
        foreach ($stmt->fetchAll() ?: [] as $fila) {
            $out[] = [
                'id_mensaje' => (int) $fila['id_mensaje'],
                'id_hilo' => (int) $fila['id_hilo'],
                'id_autor' => (int) $fila['id_autor'],
                'autor_nombre' => (string) $fila['autor_nombre'],
                'autor_rol' => (string) $fila['autor_rol'],
                'cuerpo' => (string) $fila['cuerpo'],
                'creado_en' => (string) $fila['creado_en'],
            ];
        }

        return $out;
    }

    public function crearHilo(
        string $asunto,
        string $alcance,
        ?int $idUsuario,
        int $idCreador,
        string $cuerpo
    ): int {
        $this->pdo->beginTransaction();
        try {
            $stmt = $this->pdo->prepare(
                'INSERT INTO COMUNICACION_HILO (asunto, alcance, id_usuario, id_creador, estado, creado_en, actualizado_en)
                 VALUES (?, ?, ?, ?, \'abierto\', UTC_TIMESTAMP(), UTC_TIMESTAMP())'
            );
            $stmt->execute([$asunto, $alcance, $idUsuario, $idCreador]);
            $idHilo = (int) $this->pdo->lastInsertId();
            $this->insertarMensaje($idHilo, $idCreador, $cuerpo);
            $this->pdo->commit();

            return $idHilo;
        } catch (Throwable $e) {
            $this->pdo->rollBack();
            throw $e;
        }
    }

    public function anadirMensaje(int $idHilo, int $idAutor, string $cuerpo): int
    {
        $this->pdo->beginTransaction();
        try {
            $id = $this->insertarMensaje($idHilo, $idAutor, $cuerpo);
            $upd = $this->pdo->prepare(
                'UPDATE COMUNICACION_HILO SET actualizado_en = UTC_TIMESTAMP() WHERE id_hilo = ?'
            );
            $upd->execute([$idHilo]);
            $this->pdo->commit();

            return $id;
        } catch (Throwable $e) {
            $this->pdo->rollBack();
            throw $e;
        }
    }

    public function ocultarParaUsuario(int $idHilo, int $idUsuario): void
    {
        $stmt = $this->pdo->prepare(
            'INSERT IGNORE INTO COMUNICACION_OCULTA (id_hilo, id_usuario, ocultado_en)
             VALUES (?, ?, UTC_TIMESTAMP())'
        );
        $stmt->execute([$idHilo, $idUsuario]);
    }

    public function estaOcultoParaUsuario(int $idHilo, int $idUsuario): bool
    {
        try {
            $stmt = $this->pdo->prepare(
                'SELECT 1 FROM COMUNICACION_OCULTA WHERE id_hilo = ? AND id_usuario = ? LIMIT 1'
            );
            $stmt->execute([$idHilo, $idUsuario]);

            return $stmt->fetchColumn() !== false;
        } catch (Throwable) {
            return false;
        }
    }

    private function insertarMensaje(int $idHilo, int $idAutor, string $cuerpo): int
    {
        $stmt = $this->pdo->prepare(
            'INSERT INTO COMUNICACION_MENSAJE (id_hilo, id_autor, cuerpo, creado_en)
             VALUES (?, ?, ?, UTC_TIMESTAMP())'
        );
        $stmt->execute([$idHilo, $idAutor, $cuerpo]);

        return (int) $this->pdo->lastInsertId();
    }

    private function sqlListado(): string
    {
        return 'SELECT h.id_hilo, h.asunto, h.alcance, h.id_usuario, h.id_creador, h.estado,
                       h.creado_en, h.actualizado_en,
                       COALESCE(u.nombre, c.nombre) AS autor_nombre,
                       COALESCE((
                         SELECT LEFT(m.cuerpo, 120) FROM COMUNICACION_MENSAJE m
                         WHERE m.id_hilo = h.id_hilo
                         ORDER BY m.creado_en DESC, m.id_mensaje DESC LIMIT 1
                       ), \'\') AS ultimo_extracto,
                       COALESCE((
                         SELECT r.nombre FROM COMUNICACION_MENSAJE m
                         JOIN USUARIO au ON au.id_usuario = m.id_autor
                         JOIN ROLES r ON r.id_rol = au.id_rol
                         WHERE m.id_hilo = h.id_hilo
                         ORDER BY m.creado_en DESC, m.id_mensaje DESC LIMIT 1
                       ), \'\') AS ultimo_autor_rol
                FROM COMUNICACION_HILO h
                LEFT JOIN USUARIO u ON u.id_usuario = h.id_usuario
                JOIN USUARIO c ON c.id_usuario = h.id_creador';
    }

    /**
     * @param array<string, mixed> $fila
     * @return array{id_hilo: int, asunto: string, alcance: string, id_usuario: ?int, id_creador: int, estado: string, creado_en: string, actualizado_en: string, autor_nombre: string, ultimo_extracto: string, ultimo_autor_rol: string}
     */
    private function normalizarHilo(array $fila): array
    {
        return [
            'id_hilo' => (int) $fila['id_hilo'],
            'asunto' => (string) $fila['asunto'],
            'alcance' => (string) $fila['alcance'],
            'id_usuario' => $fila['id_usuario'] === null ? null : (int) $fila['id_usuario'],
            'id_creador' => (int) $fila['id_creador'],
            'estado' => (string) $fila['estado'],
            'creado_en' => (string) $fila['creado_en'],
            'actualizado_en' => (string) $fila['actualizado_en'],
            'autor_nombre' => (string) $fila['autor_nombre'],
            'ultimo_extracto' => (string) $fila['ultimo_extracto'],
            'ultimo_autor_rol' => (string) ($fila['ultimo_autor_rol'] ?? ''),
        ];
    }
}
