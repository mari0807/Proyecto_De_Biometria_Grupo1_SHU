<?php

declare(strict_types=1);

namespace QueAire\Database;

use PDO;
use PDOException;

final class UsuarioRepositorio implements RepositorioUsuarios
{
    private const SELECT_BASE = 'SELECT u.id_usuario, u.nombre, u.apellidos, u.email, u.password_hash,
                    u.foto_perfil, u.activo, u.email_confirmado, u.token_confirmacion,
                    u.token_confirmacion_expira, u.token_recuperacion, u.token_recuperacion_expira,
                    r.nombre AS rol
             FROM USUARIO u
             JOIN ROLES r ON r.id_rol = u.id_rol';

    public function __construct(private PDO $pdo)
    {
    }

    public function buscarPorEmail(string $email): ?array
    {
        $stmt = $this->pdo->prepare(self::SELECT_BASE . ' WHERE u.email = ? LIMIT 1');
        $stmt->execute([$email]);
        $fila = $stmt->fetch();

        return $fila === false ? null : $this->normalizar($fila);
    }

    public function buscarPorId(int $idUsuario): ?array
    {
        $stmt = $this->pdo->prepare(self::SELECT_BASE . ' WHERE u.id_usuario = ? LIMIT 1');
        $stmt->execute([$idUsuario]);
        $fila = $stmt->fetch();

        return $fila === false ? null : $this->normalizar($fila);
    }

    public function buscarPorTokenConfirmacion(string $token): ?array
    {
        if ($token === '') {
            return null;
        }
        $stmt = $this->pdo->prepare(self::SELECT_BASE . ' WHERE u.token_confirmacion = ? LIMIT 1');
        $stmt->execute([$token]);
        $fila = $stmt->fetch();

        return $fila === false ? null : $this->normalizar($fila);
    }

    public function buscarPorTokenRecuperacion(string $token): ?array
    {
        if ($token === '') {
            return null;
        }
        $stmt = $this->pdo->prepare(self::SELECT_BASE . ' WHERE u.token_recuperacion = ? LIMIT 1');
        $stmt->execute([$token]);
        $fila = $stmt->fetch();

        return $fila === false ? null : $this->normalizar($fila);
    }

    public function idRolPorNombre(string $nombreRol): ?int
    {
        $stmt = $this->pdo->prepare('SELECT id_rol FROM ROLES WHERE nombre = ? LIMIT 1');
        $stmt->execute([$nombreRol]);
        $id = $stmt->fetchColumn();

        return $id === false ? null : (int) $id;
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
        $this->pdo->beginTransaction();
        try {
            $stmt = $this->pdo->prepare(
                'INSERT INTO USUARIO (
                    nombre, apellidos, email, password_hash, id_rol, activo,
                    email_confirmado, token_confirmacion, token_confirmacion_expira
                 ) VALUES (?, ?, ?, ?, ?, TRUE, ?, ?, ?)'
            );
            $stmt->execute([
                $nombre,
                $apellidos,
                $email,
                $passwordHash,
                $idRol,
                $emailConfirmado ? 1 : 0,
                $tokenConfirmacion,
                $tokenExpiraUtc,
            ]);
            $id = (int) $this->pdo->lastInsertId();
            $this->pdo->commit();

            return $id;
        } catch (PDOException $e) {
            if ($this->pdo->inTransaction()) {
                $this->pdo->rollBack();
            }
            if ((int) ($e->errorInfo[1] ?? 0) === 1062) {
                throw new CorreoYaRegistrado();
            }
            throw $e;
        }
    }

    public function registrarAcceso(int $idUsuario, string $fechaUtc): void
    {
        $stmt = $this->pdo->prepare(
            'UPDATE USUARIO SET ultimo_acceso = ? WHERE id_usuario = ?'
        );
        $stmt->execute([$fechaUtc, $idUsuario]);
    }

    public function actualizarPerfil(
        int $idUsuario,
        string $nombre,
        string $apellidos,
        string $email,
        ?string $fotoPerfil,
        ?string $passwordHash = null
    ): void {
        $this->pdo->beginTransaction();
        try {
            $sets = ['nombre = ?', 'apellidos = ?', 'email = ?'];
            $valores = [$nombre, $apellidos, $email];
            if ($fotoPerfil !== null) {
                $sets[] = 'foto_perfil = ?';
                $valores[] = $fotoPerfil;
            }
            if ($passwordHash !== null) {
                $sets[] = 'password_hash = ?';
                $valores[] = $passwordHash;
            }
            $valores[] = $idUsuario;
            $sql = 'UPDATE USUARIO SET ' . implode(', ', $sets) . ' WHERE id_usuario = ?';
            $stmt = $this->pdo->prepare($sql);
            $stmt->execute($valores);
            $this->pdo->commit();
        } catch (PDOException $e) {
            if ($this->pdo->inTransaction()) {
                $this->pdo->rollBack();
            }
            if ((int) ($e->errorInfo[1] ?? 0) === 1062) {
                throw new CorreoYaRegistrado();
            }
            throw $e;
        }
    }

    public function desactivar(int $idUsuario): void
    {
        $stmt = $this->pdo->prepare(
            'UPDATE USUARIO
             SET activo = FALSE, token_confirmacion = NULL, token_confirmacion_expira = NULL
             WHERE id_usuario = ?'
        );
        $stmt->execute([$idUsuario]);
    }

    public function eliminar(int $idUsuario): void
    {
        try {
            $this->pdo->beginTransaction();

            // Borra mediciones del portador, libera el sensor (no lo destruye) y limpia el resto.
            $this->pdo->prepare(
                'DELETE m FROM MEDICION m
                 INNER JOIN NODO_SENSOR n ON n.id_nodo = m.id_nodo
                 WHERE n.id_usuario = ?'
            )->execute([$idUsuario]);

            $this->pdo->prepare(
                'UPDATE NODO_SENSOR
                 SET id_usuario = NULL
                 WHERE id_usuario = ?'
            )->execute([$idUsuario]);

            $this->pdo->prepare(
                'DELETE FROM COMUNICACION_MENSAJE WHERE id_autor = ?'
            )->execute([$idUsuario]);

            $this->pdo->prepare(
                'DELETE FROM COMUNICACION_HILO WHERE id_creador = ? OR id_usuario = ?'
            )->execute([$idUsuario, $idUsuario]);

            $this->pdo->prepare(
                'DELETE FROM NOTIFICACION WHERE id_usuario = ?'
            )->execute([$idUsuario]);

            $this->pdo->prepare('DELETE FROM USUARIO WHERE id_usuario = ?')->execute([$idUsuario]);

            $this->pdo->commit();
        } catch (PDOException $e) {
            if ($this->pdo->inTransaction()) {
                $this->pdo->rollBack();
            }
            if ((int) ($e->errorInfo[1] ?? 0) === 1451) {
                throw new \RuntimeException(
                    'No se puede borrar: quedan datos vinculados al usuario.',
                    0,
                    $e
                );
            }
            throw $e;
        }
    }

    public function listarTodos(): array
    {
        $stmt = $this->pdo->query(
            'SELECT u.id_usuario, u.nombre, u.apellidos, u.email, u.password_hash,
                    u.foto_perfil, u.activo, u.email_confirmado, u.token_confirmacion,
                    u.token_confirmacion_expira, u.token_recuperacion, u.token_recuperacion_expira,
                    r.nombre AS rol
             FROM USUARIO u
             JOIN ROLES r ON r.id_rol = u.id_rol
             ORDER BY u.id_usuario ASC'
        );
        $filas = $stmt === false ? [] : $stmt->fetchAll();
        $salida = [];
        foreach ($filas as $fila) {
            $n = $this->normalizar($fila);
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
        $this->pdo->beginTransaction();
        try {
            $stmt = $this->pdo->prepare(
                'UPDATE USUARIO
                 SET nombre = ?, apellidos = ?, email = ?, activo = ?, id_rol = ?
                 WHERE id_usuario = ?'
            );
            $stmt->execute([$nombre, $apellidos, $email, $activo ? 1 : 0, $idRol, $idUsuario]);
            $this->pdo->commit();
        } catch (PDOException $e) {
            if ($this->pdo->inTransaction()) {
                $this->pdo->rollBack();
            }
            if ((int) ($e->errorInfo[1] ?? 0) === 1062) {
                throw new CorreoYaRegistrado();
            }
            throw $e;
        }
    }

    public function actualizarPassword(int $idUsuario, string $passwordHash): void
    {
        $stmt = $this->pdo->prepare('UPDATE USUARIO SET password_hash = ? WHERE id_usuario = ?');
        $stmt->execute([$passwordHash, $idUsuario]);
    }

    public function reiniciarRegistroPendiente(
        int $idUsuario,
        string $nombre,
        string $apellidos,
        string $passwordHash,
        string $tokenConfirmacion,
        string $tokenExpiraUtc
    ): void {
        $stmt = $this->pdo->prepare(
            'UPDATE USUARIO
             SET nombre = ?, apellidos = ?, password_hash = ?, activo = TRUE,
                 email_confirmado = FALSE, token_confirmacion = ?, token_confirmacion_expira = ?
             WHERE id_usuario = ?'
        );
        $stmt->execute([
            $nombre,
            $apellidos,
            $passwordHash,
            $tokenConfirmacion,
            $tokenExpiraUtc,
            $idUsuario,
        ]);
    }

    public function marcarEmailConfirmado(int $idUsuario): void
    {
        $stmt = $this->pdo->prepare(
            'UPDATE USUARIO
             SET email_confirmado = TRUE, token_confirmacion = NULL, token_confirmacion_expira = NULL
             WHERE id_usuario = ?'
        );
        $stmt->execute([$idUsuario]);
    }

    public function guardarTokenRecuperacion(
        int $idUsuario,
        string $tokenRecuperacion,
        string $tokenExpiraUtc
    ): void {
        $stmt = $this->pdo->prepare(
            'UPDATE USUARIO
             SET token_recuperacion = ?, token_recuperacion_expira = ?
             WHERE id_usuario = ?'
        );
        $stmt->execute([$tokenRecuperacion, $tokenExpiraUtc, $idUsuario]);
    }

    public function restablecerPasswordConToken(int $idUsuario, string $passwordHash): void
    {
        $stmt = $this->pdo->prepare(
            'UPDATE USUARIO
             SET password_hash = ?, token_recuperacion = NULL, token_recuperacion_expira = NULL
             WHERE id_usuario = ?'
        );
        $stmt->execute([$passwordHash, $idUsuario]);
    }

    /**
     * @param array<string, mixed> $fila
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
     * }
     */
    private function normalizar(array $fila): array
    {
        return [
            'id_usuario' => (int) $fila['id_usuario'],
            'nombre' => (string) $fila['nombre'],
            'apellidos' => (string) $fila['apellidos'],
            'email' => (string) $fila['email'],
            'password_hash' => (string) $fila['password_hash'],
            'foto_perfil' => (string) ($fila['foto_perfil'] ?? ''),
            'activo' => (bool) $fila['activo'],
            'email_confirmado' => (bool) ($fila['email_confirmado'] ?? false),
            'token_confirmacion' => (string) ($fila['token_confirmacion'] ?? ''),
            'token_confirmacion_expira' => (string) ($fila['token_confirmacion_expira'] ?? ''),
            'token_recuperacion' => (string) ($fila['token_recuperacion'] ?? ''),
            'token_recuperacion_expira' => (string) ($fila['token_recuperacion_expira'] ?? ''),
            'rol' => (string) $fila['rol'],
        ];
    }
}
