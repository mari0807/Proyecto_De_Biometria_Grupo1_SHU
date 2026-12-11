<?php

declare(strict_types=1);

use QueAire\BusinessLogic\Logica;
use QueAire\Communication\ApiMiSensor;

require dirname(__DIR__) . '/src/database/CorreoYaRegistrado.php';
require dirname(__DIR__) . '/src/database/RepositorioUsuarios.php';
require dirname(__DIR__) . '/src/database/RepositorioMediciones.php';
require dirname(__DIR__) . '/src/business_logic/ResultadoAuth.php';
require dirname(__DIR__) . '/src/business_logic/Token.php';
require dirname(__DIR__) . '/src/business_logic/CorreoEnviador.php';
require dirname(__DIR__) . '/src/business_logic/CorreoArchivo.php';
require dirname(__DIR__) . '/src/business_logic/Logica.php';
require dirname(__DIR__) . '/src/communication/ApiMiSensor.php';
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

$UUID_LIBRE = '45505347-2d47-5449-202d-4f3320202020';
$UUID_OCUPADO = '00000000-0000-4000-9000-000000000002';
$UUID_INACTIVO = '00000000-0000-4000-9000-000000000003';

$mediciones = new RepositorioMedicionesMemoria();
$mediciones->nodos[1] = [
    'id_nodo' => 1, 'uuid' => $UUID_LIBRE, 'major' => 1,
    'nombre' => 'Beacon-Mari', 'estado' => 'activo', 'activo' => true,
    'contaminante' => 'O3', 'unidad' => 'ppb',
];
$mediciones->nodos[2] = [
    'id_nodo' => 2, 'uuid' => $UUID_OCUPADO, 'major' => 2,
    'nombre' => 'Sensor ocupado', 'estado' => 'activo', 'activo' => true,
    'id_usuario' => 2, 'contaminante' => 'CO2', 'unidad' => 'ppm',
];
$mediciones->nodos[3] = [
    'id_nodo' => 3, 'uuid' => $UUID_INACTIVO, 'major' => 3,
    'nombre' => 'Sensor inactivo', 'estado' => 'inactivo', 'activo' => false,
    'contaminante' => 'NO2', 'unidad' => 'ppb',
];

$repoUsuarios = new RepositorioMemoria();
$idAna = $repoUsuarios->crear(
    'Ana', 'Pérez', 'ana@correo.com',
    password_hash('Test1234!', PASSWORD_BCRYPT), 3, true
);
$idBego = $repoUsuarios->crear(
    'Begoña', 'Ruiz', 'begona@correo.com',
    password_hash('Test1234!', PASSWORD_BCRYPT), 3, true
);

$logica = new Logica($repoUsuarios, 'secreto-test', 3600, null, $mediciones);
$tokenAna = (string) $logica->iniciarSesion('ana@correo.com', 'Test1234!')->token;
$tokenBego = (string) $logica->iniciarSesion('begona@correo.com', 'Test1234!')->token;
$api = new ApiMiSensor($logica);

// --- Vincular ---
[$estado, $cuerpo] = $api->manejar(
    'POST',
    '/api/mi-sensor/vincular',
    ['uuid' => strtoupper($UUID_LIBRE), 'major' => 1],
    'Bearer ' . $tokenAna
);
afirmar(
    $estado === 200 && ($cuerpo['ok'] ?? false) && (int) ($cuerpo['sensor']['id_nodo'] ?? 0) === 1,
    'H19 vincula un sensor libre y devuelve el nodo'
);
afirmar((int) ($mediciones->nodos[1]['id_usuario'] ?? 0) === $idAna, 'H19 el sensor queda asignado a la usuaria');

[$estado, $cuerpo] = $api->manejar(
    'POST',
    '/api/mi-sensor/vincular',
    ['uuid' => $UUID_LIBRE, 'major' => 1],
    'Bearer ' . $tokenAna
);
afirmar($estado === 200 && ($cuerpo['ok'] ?? false), 'H19 repetir la vinculación del mismo sensor es idempotente');

[$estado, $cuerpo] = $api->manejar(
    'POST',
    '/api/mi-sensor/vincular',
    ['uuid' => $UUID_LIBRE, 'major' => 1],
    'Bearer ' . $tokenBego
);
afirmar($estado === 409 && ($cuerpo['ok'] ?? true) === false, 'H19 no permite robar un sensor ya vinculado');

[$estado, $cuerpo] = $api->manejar(
    'POST',
    '/api/mi-sensor/vincular',
    ['uuid' => $UUID_OCUPADO, 'major' => 2],
    'Bearer ' . $tokenAna
);
afirmar($estado === 409, 'H19 rechaza un sensor de otra cuenta');

[$estado, $cuerpo] = $api->manejar(
    'POST',
    '/api/mi-sensor/vincular',
    ['uuid' => '11111111-2222-3333-4444-555555555555', 'major' => 9],
    'Bearer ' . $tokenAna
);
afirmar($estado === 404, 'H19 avisa si el sensor no está registrado');

[$estado, $cuerpo] = $api->manejar(
    'POST',
    '/api/mi-sensor/vincular',
    ['uuid' => 'no-es-un-uuid', 'major' => 1],
    'Bearer ' . $tokenAna
);
afirmar($estado === 400, 'H19 valida el UUID');

[$estado, $cuerpo] = $api->manejar(
    'POST',
    '/api/mi-sensor/vincular',
    ['uuid' => $UUID_LIBRE, 'major' => 0],
    'Bearer ' . $tokenAna
);
afirmar($estado === 400, 'H19 valida el major');

[$estado, $cuerpo] = $api->manejar(
    'POST',
    '/api/mi-sensor/vincular',
    ['uuid' => $UUID_INACTIVO, 'major' => 3],
    'Bearer ' . $tokenAna
);
afirmar($estado === 400, 'H19 rechaza sensores inactivos');

// --- Consultar ---
[$estado, $cuerpo] = $api->manejar('GET', '/api/mi-sensor', null, 'Bearer ' . $tokenAna);
afirmar(
    $estado === 200 && (int) ($cuerpo['sensor']['id_nodo'] ?? 0) === 1 && ($cuerpo['sensor']['vinculado'] ?? false),
    'H18 tras vincular, Mi sensor devuelve el nodo'
);

// --- Desvincular ---
[$estado, $cuerpo] = $api->manejar('DELETE', '/api/mi-sensor', null, 'Bearer ' . $tokenAna);
afirmar($estado === 200 && ($cuerpo['ok'] ?? false), 'H19 desvincula el sensor');
afirmar(($mediciones->nodos[1]['id_usuario'] ?? null) === null, 'H19 el sensor vuelve a estar libre');

[$estado, $cuerpo] = $api->manejar('GET', '/api/mi-sensor', null, 'Bearer ' . $tokenAna);
afirmar($estado === 200 && ($cuerpo['sensor'] ?? null) === null, 'H18 sin sensor, Mi sensor devuelve null');

[$estado, $cuerpo] = $api->manejar('DELETE', '/api/mi-sensor', null, 'Bearer ' . $tokenAna);
afirmar($estado === 404, 'H19 avisa si no hay sensor que desvincular');

[$estado, $cuerpo] = $api->manejar('DELETE', '/api/mi-sensor?id_nodo=1', null, 'Bearer ' . $tokenBego);
afirmar($estado === 404, 'H19 no permite desvincular un sensor ajeno');

// Otra cuenta puede vincularlo ahora que está libre.
[$estado, $cuerpo] = $api->manejar(
    'POST',
    '/api/mi-sensor/vincular',
    ['uuid' => $UUID_LIBRE, 'major' => 1],
    'Bearer ' . $tokenBego
);
afirmar($estado === 200 && (int) ($cuerpo['sensor']['id_nodo'] ?? 0) === 1, 'H19 el sensor liberado se puede vincular a otra cuenta');
afirmar((int) ($mediciones->nodos[1]['id_usuario'] ?? 0) === $idBego, 'H19 el nuevo portador queda asignado');

if ($fallos > 0) {
    fwrite(STDERR, "$fallos fallo(s)\n");
    exit(1);
}

echo "Todos los tests de sensores han pasado.\n";
