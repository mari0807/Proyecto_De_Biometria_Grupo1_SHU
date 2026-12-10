<?php

declare(strict_types=1);

namespace QueAire\Database;

use PDO;

/**
 * --------------------
 * CD: ConversacionRepositorio = ( crear(id_usuario, asunto, texto),
 *                                listarDeUsuario(id), listarTodas(),
 *                                obtener(id), mensajes(id),
 *                                agregarMensaje(id, id_autor, texto), cerrar(id) )
 * CC: H31. Conversaciones de soporte y sus mensajes.
 * GR: Sin estado compartido; seguro por petición.
 * --------------------
 */
final class ConversacionRepositorio
{
    private const SELECT_LISTA = 'SELECT c.id_conversacion, c.asunto, c.estado,
                    c.fecha_inicio, c.fecha_cierre, c.id_usuario, u.email,
                    (SELECT m.texto FROM MENSAJE m
                      WHERE m.id_conversacion = c.id_conversacion
                      ORDER BY m.fecha DESC, m.id_mensaje DESC LIMIT 1) AS ultimo_mensaje,
                    (SELECT m.fecha FROM MENSAJE m
                      WHERE m.id_conversacion = c.id_conversacion
                      ORDER BY m.fecha DESC, m.id_mensaje DESC LIMIT 1) AS ultima_fecha
             FROM CONVERSACION c
             JOIN USUARIO u ON u.id_usuario = c.id_usuario';

    public function __construct(private PDO $pdo)
    {
    }

    /** -------------------- id_usuario, asunto, texto --> crear() --> id: N -------------------- */
    public function crear(int $idUsuario, string $asunto, string $texto): int
    {
        $this->pdo->beginTransaction();
        try {
            $stmt = $this->pdo->prepare(
                'INSERT INTO CONVERSACION (id_usuario, asunto) VALUES (?, ?)'
            );
            $stmt->execute([$idUsuario, $asunto]);
            $id = (int) $this->pdo->lastInsertId();

            $stmt = $this->pdo->prepare(
                'INSERT INTO MENSAJE (id_conversacion, id_autor, texto) VALUES (?, ?, ?)'
            );
            $stmt->execute([$id, $idUsuario, $texto]);

            $this->pdo->commit();

            return $id;
        } catch (\Throwable $e) {
            if ($this->pdo->inTransaction()) {
                $this->pdo->rollBack();
            }
            throw $e;
        }
    }

    /** -------------------- id_usuario --> listarDeUsuario() --> [ conversacion ] -------------------- */
    public function listarDeUsuario(int $idUsuario): array
    {
        $stmt = $this->pdo->prepare(
            self::SELECT_LISTA . ' WHERE c.activa = TRUE AND c.id_usuario = ?
             ORDER BY c.fecha_inicio DESC, c.id_conversacion DESC'
        );
        $stmt->execute([$idUsuario]);

        return array_map([$this, 'normalizar'], $stmt->fetchAll());
    }

    /** -------------------- () --> listarTodas() --> [ conversacion ] -------------------- */
    public function listarTodas(): array
    {
        $stmt = $this->pdo->query(
            self::SELECT_LISTA . ' WHERE c.activa = TRUE
             ORDER BY c.estado = \'abierta\' DESC, c.fecha_inicio DESC, c.id_conversacion DESC'
        );

        return array_map([$this, 'normalizar'], $stmt->fetchAll());
    }

    /** -------------------- id: N --> obtener() --> conversacion | NULL -------------------- */
    public function obtener(int $id): ?array
    {
        $stmt = $this->pdo->prepare(self::SELECT_LISTA . ' WHERE c.id_conversacion = ? LIMIT 1');
        $stmt->execute([$id]);
        $fila = $stmt->fetch();

        return $fila === false ? null : $this->normalizar($fila);
    }

    /** -------------------- id: N --> mensajes() --> [ mensaje ] -------------------- */
    public function mensajes(int $id): array
    {
        $stmt = $this->pdo->prepare(
            'SELECT m.id_mensaje, m.id_autor, u.nombre, u.apellidos, u.email,
                    m.texto, m.fecha
               FROM MENSAJE m
               JOIN USUARIO u ON u.id_usuario = m.id_autor
              WHERE m.id_conversacion = ?
              ORDER BY m.fecha ASC, m.id_mensaje ASC'
        );
        $stmt->execute([$id]);

        $mensajes = [];
        foreach ($stmt->fetchAll() as $fila) {
            $mensajes[] = [
                'id_mensaje' => (int) $fila['id_mensaje'],
                'id_autor' => (int) $fila['id_autor'],
                'autor' => trim(((string) $fila['nombre']) . ' ' . ((string) $fila['apellidos'])),
                'email' => (string) $fila['email'],
                'texto' => (string) $fila['texto'],
                'fecha' => (string) $fila['fecha'],
            ];
        }

        return $mensajes;
    }

    /** -------------------- id, id_autor, texto --> agregarMensaje() --> () -------------------- */
    public function agregarMensaje(int $idConversacion, int $idAutor, string $texto): void
    {
        $stmt = $this->pdo->prepare(
            'INSERT INTO MENSAJE (id_conversacion, id_autor, texto) VALUES (?, ?, ?)'
        );
        $stmt->execute([$idConversacion, $idAutor, $texto]);
    }

    /** -------------------- id --> cerrar() --> () -------------------- */
    public function cerrar(int $idConversacion): void
    {
        $stmt = $this->pdo->prepare(
            'UPDATE CONVERSACION SET estado = \'cerrada\', fecha_cierre = UTC_TIMESTAMP()
             WHERE id_conversacion = ? AND estado = \'abierta\''
        );
        $stmt->execute([$idConversacion]);
    }

    /** -------------------- fila --> conversacion normalizada -------------------- */
    private function normalizar(array $fila): array
    {
        return [
            'id_conversacion' => (int) $fila['id_conversacion'],
            'id_usuario' => (int) $fila['id_usuario'],
            'email' => (string) $fila['email'],
            'asunto' => (string) $fila['asunto'],
            'estado' => (string) $fila['estado'],
            'fecha_inicio' => (string) $fila['fecha_inicio'],
            'fecha_cierre' => $fila['fecha_cierre'] === null ? null : (string) $fila['fecha_cierre'],
            'ultimo_mensaje' => $fila['ultimo_mensaje'] === null ? '' : (string) $fila['ultimo_mensaje'],
            'ultima_fecha' => $fila['ultima_fecha'] === null ? null : (string) $fila['ultima_fecha'],
        ];
    }
}
