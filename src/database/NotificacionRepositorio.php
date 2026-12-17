<?php

declare(strict_types=1);

namespace QueAire\Database;

use PDO;

/**
 * --------------------
 * CD: NotificacionRepositorio = ( listarActivas(id_usuario) --> [notificacion],
 *                                crear(...), marcarLeida(id, id_usuario),
 *                                borrarTodas(id_usuario), contarSinLeer(id_usuario) )
 * CC: H30. Toda la tabla NOTIFICACION; borrado lógico con `activa`.
 * GR: Sin estado compartido; seguro por petición.
 * --------------------
 */
final class NotificacionRepositorio
{
    private const SELECT_BASE = 'SELECT id_notificacion, tipo, titulo, mensaje,
                                        id_referencia, leida, fecha_creacion
                                 FROM NOTIFICACION';

    public function __construct(private PDO $pdo)
    {
    }

    /**
     * --------------------
     * id_usuario: N, limite: N --> listarActivas() --> [ notificacion ]
     * --------------------
     *
     * @return list<array{id_notificacion: int, tipo: string, titulo: string,
     *                    mensaje: string, id_referencia: int|null, leida: bool, fecha_creacion: string}>
     */
    public function listarActivas(int $idUsuario, int $limite = 50): array
    {
        $limite = max(1, min(200, $limite));
        try {
            $stmt = $this->pdo->prepare(
                self::SELECT_BASE . ' WHERE id_usuario = ? AND activa = TRUE
                 ORDER BY fecha_creacion DESC, id_notificacion DESC
                 LIMIT ' . $limite
            );
            $stmt->execute([$idUsuario]);
        } catch (\Throwable) {
            // BD sin alter_notificacion_referencia.sql todavía.
            $stmt = $this->pdo->prepare(
                'SELECT id_notificacion, tipo, titulo, mensaje, leida, fecha_creacion
                 FROM NOTIFICACION
                 WHERE id_usuario = ? AND activa = TRUE
                 ORDER BY fecha_creacion DESC, id_notificacion DESC
                 LIMIT ' . $limite
            );
            $stmt->execute([$idUsuario]);
        }

        $notificaciones = [];
        foreach ($stmt->fetchAll() as $fila) {
            $notificaciones[] = [
                'id_notificacion' => (int) $fila['id_notificacion'],
                'tipo' => (string) $fila['tipo'],
                'titulo' => (string) $fila['titulo'],
                'mensaje' => (string) $fila['mensaje'],
                'id_referencia' => isset($fila['id_referencia']) && $fila['id_referencia'] !== null
                    ? (int) $fila['id_referencia']
                    : null,
                'leida' => (bool) $fila['leida'],
                'fecha_creacion' => (string) $fila['fecha_creacion'],
            ];
        }

        return $notificaciones;
    }

    /**
     * --------------------
     * id_usuario, tipo, titulo, mensaje, id_referencia? --> crear() --> id: N
     * --------------------
     */
    public function crear(
        int $idUsuario,
        string $tipo,
        string $titulo,
        string $mensaje,
        ?int $idReferencia = null
    ): int {
        try {
            $stmt = $this->pdo->prepare(
                'INSERT INTO NOTIFICACION (id_usuario, tipo, titulo, mensaje, id_referencia)
                 VALUES (?, ?, ?, ?, ?)'
            );
            $stmt->execute([$idUsuario, $tipo, $titulo, $mensaje, $idReferencia]);
        } catch (\Throwable) {
            $stmt = $this->pdo->prepare(
                'INSERT INTO NOTIFICACION (id_usuario, tipo, titulo, mensaje)
                 VALUES (?, ?, ?, ?)'
            );
            $stmt->execute([$idUsuario, $tipo, $titulo, $mensaje]);
        }

        return (int) $this->pdo->lastInsertId();
    }

    /** -------------------- id_notificacion, id_usuario --> marcarLeida() --> B -------------------- */
    public function marcarLeida(int $idNotificacion, int $idUsuario): bool
    {
        $stmt = $this->pdo->prepare(
            'UPDATE NOTIFICACION SET leida = TRUE
             WHERE id_notificacion = ? AND id_usuario = ? AND activa = TRUE'
        );
        $stmt->execute([$idNotificacion, $idUsuario]);

        return $stmt->rowCount() > 0;
    }

    /** -------------------- id_usuario --> borrarTodas() --> afectadas: N -------------------- */
    public function borrarTodas(int $idUsuario): int
    {
        $stmt = $this->pdo->prepare(
            'UPDATE NOTIFICACION SET activa = FALSE
             WHERE id_usuario = ? AND activa = TRUE'
        );
        $stmt->execute([$idUsuario]);

        return $stmt->rowCount();
    }

    /**
     * --------------------
     * id_usuario, id_nodo, desde? --> existeAvisoSensorDesde() --> B
     * --------------------
     * H30: evita repetir el aviso de desconexión del mismo sensor.
     * Cuenta también los avisos ya borrados/leídos: solo se crea uno por
     * desconexión (desde la última comunicación del nodo).
     */
    public function existeAvisoSensorDesde(int $idUsuario, int $idNodo, ?string $desde): bool
    {
        try {
            $sql = "SELECT COUNT(*) FROM NOTIFICACION
                     WHERE id_usuario = ? AND tipo = 'sensor' AND id_referencia = ?";
            $parametros = [$idUsuario, $idNodo];
            if ($desde !== null && trim($desde) !== '') {
                $sql .= ' AND fecha_creacion >= ?';
                $parametros[] = $desde;
            }
            $stmt = $this->pdo->prepare($sql);
            $stmt->execute($parametros);

            return (int) $stmt->fetchColumn() > 0;
        } catch (\Throwable) {
            return false;
        }
    }

    /**
     * --------------------
     * id_usuario, id_nodo --> resolverAvisosSensor() --> afectadas: N
     * --------------------
     * H30: al reconectar el sensor, sus avisos de desconexión dejan de mostrarse.
     */
    public function resolverAvisosSensor(int $idUsuario, int $idNodo): int
    {
        try {
            $stmt = $this->pdo->prepare(
                "UPDATE NOTIFICACION SET activa = FALSE
                  WHERE id_usuario = ? AND tipo = 'sensor'
                    AND id_referencia = ? AND activa = TRUE"
            );
            $stmt->execute([$idUsuario, $idNodo]);

            return $stmt->rowCount();
        } catch (\Throwable) {
            return 0;
        }
    }

    /** -------------------- id_usuario --> contarSinLeer() --> total: N -------------------- */
    public function contarSinLeer(int $idUsuario): int
    {
        $stmt = $this->pdo->prepare(
            'SELECT COUNT(*) FROM NOTIFICACION
             WHERE id_usuario = ? AND activa = TRUE AND leida = FALSE'
        );
        $stmt->execute([$idUsuario]);

        return (int) $stmt->fetchColumn();
    }
}
