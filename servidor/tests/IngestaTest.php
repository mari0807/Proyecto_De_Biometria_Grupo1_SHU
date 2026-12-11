<?php

declare(strict_types=1);

use QueAire\BusinessLogic\Logica;
use QueAire\Communication\ApiMediciones;

require dirname(__DIR__) . '/src/database/CorreoYaRegistrado.php';
require dirname(__DIR__) . '/src/database/RepositorioUsuarios.php';
require dirname(__DIR__) . '/src/database/RepositorioMediciones.php';
require dirname(__DIR__) . '/src/business_logic/ResultadoAuth.php';
require dirname(__DIR__) . '/src/business_logic/Token.php';
require dirname(__DIR__) . '/src/business_logic/CorreoEnviador.php';
require dirname(__DIR__) . '/src/business_logic/CorreoArchivo.php';
require dirname(__DIR__) . '/src/business_logic/Logica.php';
require dirname(__DIR__) . '/src/communication/ApiMediciones.php';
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

$UUID = '45505347-2d47-5449-202d-4f3320202020';

$mediciones = new RepositorioMedicionesMemoria();
$mediciones->nodos[1] = [
    'id_nodo' => 1, 'uuid' => $UUID, 'major' => 1,
    'nombre' => 'Beacon-Mari', 'estado' => 'activo', 'activo' => true,
    'id_usuario' => 1, 'id_contaminante' => 4,
    'contaminante' => 'O3', 'unidad' => 'ppb',
];
$mediciones->nodos[2] = [
    'id_nodo' => 2, 'uuid' => $UUID, 'major' => 2,
    'nombre' => 'Beacon inactivo', 'estado' => 'inactivo', 'activo' => false,
    'id_usuario' => 1, 'id_contaminante' => 4,
    'contaminante' => 'O3', 'unidad' => 'ppb',
];

$repoUsuarios = new RepositorioMemoria();
$repoUsuarios->crear('Ana', 'Pérez', 'ana@correo.com',
    password_hash('Test1234!', PASSWORD_BCRYPT), 3, true);
$repoUsuarios->crear('Begoña', 'Ruiz', 'begona@correo.com',
    password_hash('Test1234!', PASSWORD_BCRYPT), 3, true);

$logica = new Logica($repoUsuarios, 'secreto-test', 3600, null, $mediciones);
$tokenAna = (string) $logica->iniciarSesion('ana@correo.com', 'Test1234!')->token;
$tokenBego = (string) $logica->iniciarSesion('begona@correo.com', 'Test1234!')->token;
$api = new ApiMediciones($logica);

$fecha = gmdate('Y-m-d H:i:s', time() - 60);
$cuerpo = [
    'uuid' => strtoupper($UUID),
    'major' => 1,
    'minor' => 250,
    'fecha_hora' => $fecha,
    'latitud' => 38.99646,
    'longitud' => -0.16603,
];

[$estado, $respuesta] = $api->manejar('POST', '/api/mediciones', $cuerpo, 'Bearer ' . $tokenAna);
afirmar($estado === 200 && ($respuesta['ok'] ?? false), 'H2 el portador registra una medición');
afirmar((int) ($respuesta['medicion']['valor'] ?? 0) === 2500, 'H5 minor 250 se convierte a 2500 ppb');
afirmar(count($mediciones->mediciones) === 1, 'H2 la medición queda guardada');
afirmar(
    ($mediciones->nodos[1]['ultima_comunicacion'] ?? null) === $fecha,
    'H2 se actualiza la última comunicación del nodo'
);
$idPrimera = (int) ($respuesta['medicion']['id_medicion'] ?? 0);

[$estado, $respuesta] = $api->manejar('POST', '/api/mediciones', $cuerpo, 'Bearer ' . $tokenAna);
afirmar(
    $estado === 200
    && ($respuesta['ok'] ?? false)
    && (int) ($respuesta['medicion']['id_medicion'] ?? 0) === $idPrimera
    && count($mediciones->mediciones) === 1,
    'H2 la misma medición es idempotente'
);

[$estado, ] = $api->manejar('POST', '/api/mediciones', $cuerpo, 'Bearer ' . $tokenBego);
afirmar($estado === 403, 'H2 otra cuenta no puede enviar mediciones de mi sensor');

$otro = $cuerpo;
$otro['uuid'] = '11111111-2222-3333-4444-555555555555';
[$estado, ] = $api->manejar('POST', '/api/mediciones', $otro, 'Bearer ' . $tokenAna);
afirmar($estado === 404, 'H2 sensor desconocido');

$inactivo = $cuerpo;
$inactivo['major'] = 2;
[$estado, ] = $api->manejar('POST', '/api/mediciones', $inactivo, 'Bearer ' . $tokenAna);
afirmar($estado === 400, 'H2 no acepta mediciones de un sensor inactivo');

$sinUbicacion = $cuerpo;
$sinUbicacion['latitud'] = 0;
$sinUbicacion['longitud'] = 0;
[$estado, ] = $api->manejar('POST', '/api/mediciones', $sinUbicacion, 'Bearer ' . $tokenAna);
afirmar($estado === 400, 'H2 exige una ubicación válida');

$minorMalo = $cuerpo;
$minorMalo['minor'] = -1;
[$estado, ] = $api->manejar('POST', '/api/mediciones', $minorMalo, 'Bearer ' . $tokenAna);
afirmar($estado === 400, 'H2 valida el minor');

$uuidMalo = $cuerpo;
$uuidMalo['uuid'] = 'no-es-uuid';
[$estado, ] = $api->manejar('POST', '/api/mediciones', $uuidMalo, 'Bearer ' . $tokenAna);
afirmar($estado === 400, 'H2 valida el UUID');

$sinToken = $cuerpo;
[$estado, ] = $api->manejar('POST', '/api/mediciones', $sinToken, null);
afirmar($estado === 401, 'H2 exige sesión');

$sinFecha = $cuerpo;
$sinFecha['fecha_hora'] = '';
$sinFecha['minor'] = 100;
[$estado, $respuesta] = $api->manejar('POST', '/api/mediciones', $sinFecha, 'Bearer ' . $tokenAna);
afirmar(
    $estado === 200
    && (int) ($respuesta['medicion']['valor_bruto'] ?? 0) === 1000
    && (int) ($respuesta['medicion']['valor'] ?? 0) > 1000,
    'H2 sin fecha usa el reloj del servidor y el EMA suaviza el valor'
);

if ($fallos > 0) {
    fwrite(STDERR, "$fallos fallo(s)\n");
    exit(1);
}

echo "Todos los tests de ingesta han pasado.\n";
