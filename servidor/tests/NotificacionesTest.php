<?php

declare(strict_types=1);

use QueAire\BusinessLogic\Logica;
use QueAire\Database\NotificacionRepositorio;

require dirname(__DIR__) . '/src/database/CorreoYaRegistrado.php';
require dirname(__DIR__) . '/src/database/RepositorioUsuarios.php';
require dirname(__DIR__) . '/src/database/RepositorioMediciones.php';
require dirname(__DIR__) . '/src/database/NotificacionRepositorio.php';
require dirname(__DIR__) . '/src/business_logic/ResultadoAuth.php';
require dirname(__DIR__) . '/src/business_logic/Token.php';
require dirname(__DIR__) . '/src/business_logic/CorreoEnviador.php';
require dirname(__DIR__) . '/src/business_logic/CorreoArchivo.php';
require dirname(__DIR__) . '/src/business_logic/Logica.php';
require __DIR__ . '/RepositorioMemoria.php';
require __DIR__ . '/RepositorioMedicionesMemoria.php';

$fallos = 0;

function afirmar(bool $condicion, string $mensaje): void
{
    global $fallos;
    if ($condicion) {
        echo "OK  $mensaje\n";
        return;
    }
    $fallos++;
    fwrite(STDERR, "FALLO  $mensaje\n");
}

$pdo = new PDO('sqlite::memory:');
$pdo->setAttribute(PDO::ATTR_ERRMODE, PDO::ERRMODE_EXCEPTION);
$pdo->exec(
    'CREATE TABLE NOTIFICACION (
        id_notificacion INTEGER PRIMARY KEY AUTOINCREMENT,
        id_usuario INTEGER NOT NULL,
        tipo TEXT NOT NULL DEFAULT \'sistema\',
        titulo TEXT NOT NULL,
        mensaje TEXT NOT NULL,
        id_referencia INTEGER NULL,
        leida INTEGER NOT NULL DEFAULT 0,
        activa INTEGER NOT NULL DEFAULT 1,
        fecha_creacion TEXT NOT NULL DEFAULT CURRENT_TIMESTAMP
    )'
);
$notificaciones = new NotificacionRepositorio($pdo);

$mediciones = new RepositorioMedicionesMemoria();
$mediciones->nodos[1] = [
    'id_nodo' => 1,
    'nombre' => 'Sensor Ana',
    'estado' => 'activo',
    'contaminante' => 'CO2',
    'unidad' => 'ppm',
    'latitud' => 38.996460,
    'longitud' => -0.166030,
    'activo' => true,
    'id_usuario' => 1,
    'ultima_comunicacion' => gmdate('Y-m-d H:i:s', time() - 3600),
];

$repoUsuarios = new RepositorioMemoria();
$idAna = $repoUsuarios->crear(
    'Ana',
    'Pérez',
    'ana@correo.com',
    password_hash('Test1234!', PASSWORD_BCRYPT),
    3,
    true
);
$mediciones->nodos[1]['id_usuario'] = $idAna;

$correo = new class implements \QueAire\BusinessLogic\CorreoEnviador {
    public function enviar(string $para, string $asunto, string $cuerpoTexto): bool
    {
        return true;
    }
};

$logica = new Logica(
    $repoUsuarios,
    'secreto-test',
    3600,
    null,
    $mediciones,
    48,
    $correo,
    86400,
    'http://localhost',
    null,
    $notificaciones
);

$login = $logica->iniciarSesion('ana@correo.com', 'Test1234!');
afirmar($login->ok, 'login del portador');
$token = (string) $login->token;

$r1 = $logica->listarNotificaciones($token);
afirmar(
    $r1['ok']
    && count($r1['notificaciones']) === 1
    && $r1['notificaciones'][0]['tipo'] === 'sensor'
    && $r1['notificaciones'][0]['id_referencia'] === 1,
    'H30 avisa de sensor desconectado'
);
afirmar($r1['sin_leer'] === 1, 'H30 el aviso cuenta como no leído');

$r2 = $logica->listarNotificaciones($token);
afirmar(count($r2['notificaciones']) === 1, 'H30 no duplica el aviso en consultas seguidas');

// El sensor vuelve a enviar datos: el aviso debe desaparecer.
$mediciones->nodos[1]['ultima_comunicacion'] = gmdate('Y-m-d H:i:s');
$r3 = $logica->listarNotificaciones($token);
afirmar(count($r3['notificaciones']) === 0, 'H30 retira el aviso al reconectar el sensor');

// Nueva desconexión: se permite un aviso nuevo (no el de la desconexión anterior).
$pdo->exec("UPDATE NOTIFICACION SET fecha_creacion = '2000-01-01 00:00:00'");
$mediciones->nodos[1]['ultima_comunicacion'] = gmdate('Y-m-d H:i:s', time() - 3600);
$r4 = $logica->listarNotificaciones($token);
afirmar(count($r4['notificaciones']) === 1, 'H30 vuelve a avisar en una desconexión posterior');

// Acceso directo a Mi sensor: también genera el aviso.
$pdo->exec('DELETE FROM NOTIFICACION');
$r5 = $logica->miSensor($token);
afirmar($r5['ok'] && $r5['sensor']['enchufado'] === false, 'H30 Mi sensor detecta la desconexión');
$r6 = $logica->listarNotificaciones($token);
afirmar(count($r6['notificaciones']) === 1, 'H30 Mi sensor genera el aviso');

// Un admin que consulta el sensor de otra persona no recibe el aviso.
$repoUsuarios->crear(
    'Admin',
    'Root',
    'admin@correo.com',
    password_hash('Test1234!', PASSWORD_BCRYPT),
    1,
    true
);
$tokenAdmin = (string) $logica->iniciarSesion('admin@correo.com', 'Test1234!')->token;
$pdo->exec('DELETE FROM NOTIFICACION');
$mediciones->nodos[1]['ultima_comunicacion'] = gmdate('Y-m-d H:i:s', time() - 3600);
$logica->miSensor($tokenAdmin, $idAna);
$r7 = $logica->listarNotificaciones($tokenAdmin);
afirmar(count($r7['notificaciones']) === 0, 'H30 no avisa al admin que consulta otro sensor');

if ($fallos > 0) {
    fwrite(STDERR, "$fallos fallo(s)\n");
    exit(1);
}

echo "Todos los tests de notificaciones han pasado.\n";
