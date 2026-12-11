<?php

declare(strict_types=1);

use QueAire\BusinessLogic\Logica;
use QueAire\Communication\ApiRecorridos;

require dirname(__DIR__) . '/src/database/CorreoYaRegistrado.php';
require dirname(__DIR__) . '/src/database/RepositorioUsuarios.php';
require dirname(__DIR__) . '/src/database/RepositorioMediciones.php';
require dirname(__DIR__) . '/src/business_logic/ResultadoAuth.php';
require dirname(__DIR__) . '/src/business_logic/Token.php';
require dirname(__DIR__) . '/src/business_logic/CorreoEnviador.php';
require dirname(__DIR__) . '/src/business_logic/CorreoArchivo.php';
require dirname(__DIR__) . '/src/business_logic/Logica.php';
require dirname(__DIR__) . '/src/communication/ApiRecorridos.php';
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

$mediciones = new RepositorioMedicionesMemoria();
$mediciones->nodos[1] = [
    'id_nodo' => 1, 'nombre' => 'Sensor Ana', 'estado' => 'activo',
    'contaminante' => 'CO2', 'unidad' => 'ppm', 'latitud' => 38.996460,
    'longitud' => -0.166030, 'activo' => true,
];
$mediciones->nodos[2] = [
    'id_nodo' => 2, 'nombre' => 'Sensor Begoña', 'estado' => 'activo',
    'contaminante' => 'NO2', 'unidad' => 'ppb', 'latitud' => 38.974800,
    'longitud' => -0.165500, 'activo' => true,
];

$base = [
    'valor' => 610.0, 'categoria' => 'buena', 'color' => '#2ECC71',
    'contaminante' => 'CO2', 'unidad' => 'ppm',
];
$mediciones->mediciones[] = $base + [
    'id_nodo' => 1, 'fecha_hora' => '2026-11-19 08:00:00',
    'latitud' => 38.996460, 'longitud' => -0.166030,
];
$mediciones->mediciones[] = $base + [
    'id_nodo' => 1, 'fecha_hora' => '2026-11-19 08:10:00',
    'latitud' => 38.997460, 'longitud' => -0.167030,
];
$mediciones->mediciones[] = $base + [
    'id_nodo' => 1, 'fecha_hora' => '2026-11-19 09:30:00',
    'latitud' => 38.998460, 'longitud' => -0.168030,
];
$mediciones->mediciones[] = $base + [
    'id_nodo' => 2, 'fecha_hora' => '2026-11-19 08:05:00',
    'latitud' => 38.974800, 'longitud' => -0.165500,
];

$repoUsuarios = new RepositorioMemoria();
$logica = new Logica($repoUsuarios, 'secreto-test', 3600, null, $mediciones);
$logica->registrar('Ana', 'Pérez', 'ana@correo.com', 'Test1234!', 1);
$logica->registrar('Begoña', 'Ruiz', 'begona@correo.com', 'Test1234!', 2);
$logica->confirmarCorreo((string) ($repoUsuarios->usuarios[1]['token_confirmacion'] ?? ''));
$logica->confirmarCorreo((string) ($repoUsuarios->usuarios[2]['token_confirmacion'] ?? ''));
$tokenAna = (string) $logica->iniciarSesion('ana@correo.com', 'Test1234!')->token;
$tokenBegona = (string) $logica->iniciarSesion('begona@correo.com', 'Test1234!')->token;

$api = new ApiRecorridos($logica);

[$sinToken, ] = $api->manejar('GET', '/api/recorridos', null, null);
afirmar($sinToken === 401, 'H26 exige token en /api/recorridos');

[$diasEstado, $diasCuerpo] = $api->manejar('GET', '/api/recorridos/dias', null, 'Bearer ' . $tokenAna);
afirmar($diasEstado === 200 && $diasCuerpo['dias'] === ['2026-11-19'], 'H26 solo ofrece días del usuario');

[$todoEstado, $todoCuerpo] = $api->manejar('GET', '/api/recorridos', null, 'Bearer ' . $tokenAna);
afirmar($todoEstado === 200 && count($todoCuerpo['mediciones']) === 3, 'H26 filtra mediciones por usuario');
afirmar(count($todoCuerpo['tramos']) === 1, 'H26 agrupa el día en un único tramo continuo');
afirmar(count($todoCuerpo['tramos'][0]['puntos']) === 3, 'H26 incluye todas las mediciones del periodo en el tramo');
afirmar($todoCuerpo['distancia_total_m'] > 0, 'H26 calcula distancia total recorrida');
afirmar($todoCuerpo['mediciones'][0]['contaminante'] === 'CO2' && $todoCuerpo['mediciones'][0]['unidad'] === 'ppm', 'H26 incluye contaminante y unidad');

[$rangoEstado, $rangoCuerpo] = $api->manejar('GET', '/api/recorridos?desde=2026-11-20&hasta=2026-11-21', null, 'Bearer ' . $tokenAna);
afirmar($rangoEstado === 200 && $rangoCuerpo['mediciones'] === [], 'H26 filtra por periodo de tiempo');
afirmar($rangoCuerpo['dias'] === ['2026-11-19'], 'H26 mantiene los días disponibles al filtrar');

[$otroEstado, $otroCuerpo] = $api->manejar('GET', '/api/recorridos', null, 'Bearer ' . $tokenBegona);
afirmar($otroEstado === 200 && count($otroCuerpo['mediciones']) === 1, 'H26 muestra solo los recorridos del usuario autenticado');

// Un usuario con dos sensores distintos debe ver dos tramos, no una línea
// que salta de uno a otro.
$mediciones->nodos[3] = [
    'id_nodo' => 3, 'nombre' => 'Sensor Ana 2', 'estado' => 'activo',
    'contaminante' => 'CO2', 'unidad' => 'ppm', 'latitud' => 38.996500,
    'longitud' => -0.166000, 'id_usuario' => 1, 'activo' => true,
];
$mediciones->mediciones[] = $base + [
    'id_nodo' => 3, 'fecha_hora' => '2026-11-19 08:20:00',
    'latitud' => 38.996500, 'longitud' => -0.166000,
];
[$dosEstado, $dosCuerpo] = $api->manejar('GET', '/api/recorridos', null, 'Bearer ' . $tokenAna);
afirmar(
    $dosEstado === 200 && count($dosCuerpo['tramos']) === 2,
    'H26 separa en tramos los sensores distintos del mismo usuario'
);
afirmar(
    isset($dosCuerpo['tramos'][0]['id_nodo'], $dosCuerpo['tramos'][1]['id_nodo'])
    && $dosCuerpo['tramos'][0]['id_nodo'] !== $dosCuerpo['tramos'][1]['id_nodo'],
    'H26 cada tramo identifica su nodo'
);

[$invalidoEstado, ] = $api->manejar('GET', '/api/recorridos?desde=2026-99-99', null, 'Bearer ' . $tokenAna);
afirmar($invalidoEstado === 400, 'H26 rechaza fechas inválidas');

[$noRuta, ] = $api->manejar('GET', '/api/recorridos/otro', null, 'Bearer ' . $tokenAna);
afirmar($noRuta === 404, 'H26 no inventa rutas adicionales');

[$sinPermiso, $cuerpoSinPermiso] = $api->manejar(
    'GET',
    '/api/recorridos?id_usuario=2',
    null,
    'Bearer ' . $tokenAna
);
afirmar($sinPermiso === 403, 'un usuario no puede ver recorridos de otro');
afirmar(($cuerpoSinPermiso['ok'] ?? true) === false, 'sin permiso no marca ok');

$repoUsuarios->usuarios[1]['rol'] = 'admin';
$tokenAdmin = (string) $logica->iniciarSesion('ana@correo.com', 'Test1234!')->token;
[$adminEstado, $adminCuerpo] = $api->manejar(
    'GET',
    '/api/recorridos?id_usuario=2',
    null,
    'Bearer ' . $tokenAdmin
);
afirmar($adminEstado === 200 && count($adminCuerpo['mediciones']) === 1, 'admin ve recorridos de otro usuario');
[$adminDiasEstado, $adminDias] = $api->manejar(
    'GET',
    '/api/recorridos/dias?id_usuario=2',
    null,
    'Bearer ' . $tokenAdmin
);
afirmar($adminDiasEstado === 200 && $adminDias['dias'] === ['2026-11-19'], 'admin ve días de otro usuario');

$codigoLogica = (string) file_get_contents(dirname(__DIR__) . '/src/business_logic/Logica.php');
$comunicacion = (string) file_get_contents(dirname(__DIR__) . '/src/communication/ApiRecorridos.php');
afirmar(!preg_match('/\bPDO\b|SELECT |INSERT |UPDATE /', $comunicacion), 'la comunicacion de recorridos no escribe SQL');
afirmar(!preg_match('/HttpRequest|HttpResponse|\bPDO\b|SELECT |INSERT |UPDATE /', $codigoLogica), 'la logica sigue sin HTTP ni SQL');

if ($fallos > 0) {
    fwrite(STDERR, "$fallos fallo(s)\n");
    exit(1);
}

echo "Todos los tests de recorridos han pasado.\n";
