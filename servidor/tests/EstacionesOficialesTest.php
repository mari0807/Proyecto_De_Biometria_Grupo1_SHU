<?php

declare(strict_types=1);

use QueAire\BusinessLogic\Logica;
use QueAire\Communication\ApiMapa;

require dirname(__DIR__) . '/src/database/CorreoYaRegistrado.php';
require dirname(__DIR__) . '/src/database/RepositorioUsuarios.php';
require dirname(__DIR__) . '/src/database/RepositorioMediciones.php';
require dirname(__DIR__) . '/src/business_logic/ResultadoAuth.php';
require dirname(__DIR__) . '/src/business_logic/Token.php';
require dirname(__DIR__) . '/src/business_logic/CorreoEnviador.php';
require dirname(__DIR__) . '/src/business_logic/CorreoArchivo.php';
require dirname(__DIR__) . '/src/business_logic/Logica.php';
require dirname(__DIR__) . '/src/communication/ApiMapa.php';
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
    'id_nodo' => 1, 'uuid' => '00000000-0000-4000-9000-000000000001', 'major' => 1,
    'nombre' => 'Sensor portador', 'estado' => 'activo', 'activo' => true,
    'contaminante' => 'CO2', 'unidad' => 'ppm', 'latitud' => 38.99, 'longitud' => -0.16,
];
$mediciones->mediciones[] = [
    'id_nodo' => 1, 'valor' => 600.0, 'categoria' => 'buena', 'color' => '#2ECC71',
    'fecha_hora' => '2026-12-10 10:00:00', 'latitud' => 38.99, 'longitud' => -0.16,
];
$mediciones->oficiales[1] = [
    'id_estacion' => 1, 'nombre' => 'Gandia - Av. de la Mar',
    'fuente' => 'Generalitat Valenciana',
    'latitud' => 38.9745, 'longitud' => -0.1610,
    'contaminante' => 'NO2', 'unidad' => 'ppb',
    'valor' => 35.0, 'categoria' => 'moderada', 'color' => '#F1C40F',
    'fecha_hora' => '2026-12-10 20:00:00',
    'historial' => [
        ['fecha_hora' => '2026-12-10 18:00:00', 'valor' => 31.0, 'categoria' => 'buena', 'color' => '#2ECC71'],
        ['fecha_hora' => '2026-12-10 20:00:00', 'valor' => 35.0, 'categoria' => 'moderada', 'color' => '#F1C40F'],
    ],
];

$repoUsuarios = new RepositorioMemoria();
$logica = new Logica($repoUsuarios, 'secreto-test', 3600, null, $mediciones);

$puntos = $logica->puntos();
afirmar(count($puntos['puntos']) === 2, 'H1 el mapa mezcla sensores y estaciones oficiales');
$portador = $puntos['puntos'][0];
$oficial = $puntos['puntos'][1];
afirmar(($portador['origen'] ?? '') === 'portador', 'H1 el punto de portador se identifica');
afirmar(
    ($oficial['origen'] ?? '') === 'oficial'
    && (int) ($oficial['id_estacion'] ?? 0) === 1
    && ($oficial['fuente'] ?? '') === 'Generalitat Valenciana',
    'H1 el punto oficial incluye origen, estación y fuente'
);
afirmar(
    ($oficial['contaminante'] ?? '') === 'NO2'
    && (float) ($oficial['valor'] ?? 0) === 35.0
    && ($oficial['fecha_hora'] ?? '') === '2026-12-10 20:00:00',
    'H1 la estación oficial incluye contaminante, valor y fecha'
);

$detalle = $logica->detalleEstacionOficial(1);
afirmar(
    $detalle['ok']
    && ($detalle['zona']['origen'] ?? '') === 'oficial'
    && ($detalle['zona']['nombre'] ?? '') === 'Gandia - Av. de la Mar'
    && count($detalle['zona']['historial'] ?? []) === 2,
    'H1 detalle e histórico de la estación oficial'
);
afirmar(!$logica->detalleEstacionOficial(99)['ok'], 'H1 estación oficial inexistente');

$api = new ApiMapa($logica);
[$estado, $cuerpo] = $api->manejar('GET', '/api/mapa', null, null);
afirmar($estado === 401, 'H1 el mapa exige sesión');

// Creamos un token de usuario para las llamadas con sesión.
$repoUsuarios->crear('Ana', 'Pérez', 'ana@correo.com',
    password_hash('Test1234!', PASSWORD_BCRYPT), 3, true);
$token = (string) $logica->iniciarSesion('ana@correo.com', 'Test1234!')->token;

[$estado, $cuerpo] = $api->manejar('GET', '/api/mapa', null, 'Bearer ' . $token);
afirmar(
    $estado === 200
    && count($cuerpo['puntos']) === 2
    && ($cuerpo['puntos'][1]['origen'] ?? '') === 'oficial',
    'H1 la API del mapa devuelve ambos orígenes'
);

[$estado, $cuerpo] = $api->manejar('GET', '/api/mapa/estacion/1', null, 'Bearer ' . $token);
afirmar(
    $estado === 200
    && ($cuerpo['zona']['origen'] ?? '') === 'oficial'
    && ($cuerpo['zona']['id_estacion'] ?? 0) === 1,
    'H1 la API devuelve el detalle de la estación oficial'
);

[$estado, ] = $api->manejar('GET', '/api/mapa/estacion/99', null, 'Bearer ' . $token);
afirmar($estado === 404, 'H1 la API devuelve 404 para estación inexistente');

if ($fallos > 0) {
    fwrite(STDERR, "$fallos fallo(s)\n");
    exit(1);
}

echo "Todos los tests de estaciones oficiales han pasado.\n";
