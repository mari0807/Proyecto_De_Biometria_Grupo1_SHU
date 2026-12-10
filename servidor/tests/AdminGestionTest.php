<?php

declare(strict_types=1);

use QueAire\BusinessLogic\Logica;
use QueAire\Communication\ApiInformes;
use QueAire\Communication\ApiNodos;

require dirname(__DIR__) . '/src/database/CorreoYaRegistrado.php';
require dirname(__DIR__) . '/src/database/RepositorioUsuarios.php';
require dirname(__DIR__) . '/src/database/RepositorioMediciones.php';
require dirname(__DIR__) . '/src/business_logic/ResultadoAuth.php';
require dirname(__DIR__) . '/src/business_logic/Token.php';
require dirname(__DIR__) . '/src/business_logic/CorreoEnviador.php';
require dirname(__DIR__) . '/src/business_logic/CorreoArchivo.php';
require dirname(__DIR__) . '/src/business_logic/Logica.php';
require dirname(__DIR__) . '/src/communication/ApiNodos.php';
require dirname(__DIR__) . '/src/communication/ApiInformes.php';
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
    'id_nodo' => 1,
    'uuid' => '00000000-0000-4000-9000-000000000001',
    'major' => 1,
    'nombre' => 'Sensor existente',
    'id_contaminante' => 1,
    'estado' => 'activo',
    'activo' => true,
    'contaminante' => 'CO2',
    'unidad' => 'ppm',
];
$mediciones->mediciones[] = [
    'id_medicion' => 10,
    'id_nodo' => 1,
    'valor' => 500.0,
    'categoria' => 'buena',
    'color' => '#2ECC71',
    'fecha_hora' => '2026-12-09 10:00:00',
    'latitud' => 38.99,
    'longitud' => -0.16,
    'contaminante' => 'CO2',
    'unidad' => 'ppm',
];

$repoUsuarios = new RepositorioMemoria();
$repoUsuarios->crear(
    'Admin', 'Root', 'admin@test.com',
    password_hash('Test1234!', PASSWORD_BCRYPT), 1, true
);
$repoUsuarios->crear(
    'User', 'One', 'user@test.com',
    password_hash('Test1234!', PASSWORD_BCRYPT), 3, true
);

$logica = new Logica($repoUsuarios, 'secreto-test', 3600, null, $mediciones);
$tokenAdmin = (string) $logica->iniciarSesion('admin@test.com', 'Test1234!')->token;
$tokenUser = (string) $logica->iniciarSesion('user@test.com', 'Test1234!')->token;

$nodos = new ApiNodos($logica);
$informes = new ApiInformes($logica);

// --- Permisos ---
[$estado, ] = $nodos->manejar('POST', '/api/nodos', [
    'uuid' => 'AAAAAAAA-BBBB-CCCC-DDDD-EEEEEEEEEEEE',
    'major' => 7,
    'nombre' => 'No permitido',
    'id_contaminante' => 1,
], 'Bearer ' . $tokenUser);
afirmar($estado === 403, 'H27 un usuario normal no puede crear sensores');

[$estado, ] = $nodos->manejar('DELETE', '/api/nodos/1', null, 'Bearer ' . $tokenUser);
afirmar($estado === 403, 'H27 un usuario normal no puede desactivar sensores');

[$estado, ] = $informes->manejar('DELETE', '/api/informes/mediciones/10', null, 'Bearer ' . $tokenUser);
afirmar($estado === 403, 'H27 un usuario normal no puede borrar mediciones');

// --- Catálogo ---
[$estado, $cuerpo] = $nodos->manejar('GET', '/api/nodos/contaminantes', null, 'Bearer ' . $tokenAdmin);
afirmar(
    $estado === 200 && ($cuerpo['ok'] ?? false) && count($cuerpo['contaminantes'] ?? []) === 4,
    'H27 el admin consulta el catálogo de contaminantes'
);

// --- Alta ---
$nuevo = [
    'uuid' => 'AAAAAAAA-BBBB-CCCC-DDDD-EEEEEEEEEEEE',
    'major' => 7,
    'nombre' => 'Sensor nuevo',
    'id_contaminante' => 1,
    'id_usuario' => 2,
    'estado' => 'activo',
    'activo' => true,
];
[$estado, $cuerpo] = $nodos->manejar('POST', '/api/nodos', $nuevo, 'Bearer ' . $tokenAdmin);
afirmar($estado === 200 && ($cuerpo['ok'] ?? false), 'H27 el admin crea un sensor');
afirmar(isset($mediciones->nodos[2]) && $mediciones->nodos[2]['nombre'] === 'Sensor nuevo', 'H27 el sensor queda guardado');

[$estado, ] = $nodos->manejar('POST', '/api/nodos', $nuevo, 'Bearer ' . $tokenAdmin);
afirmar($estado === 400, 'H27 rechaza UUID/major duplicados');

$invalido = $nuevo;
$invalido['uuid'] = 'no-es-un-uuid';
[$estado, ] = $nodos->manejar('POST', '/api/nodos', $invalido, 'Bearer ' . $tokenAdmin);
afirmar($estado === 400, 'H27 valida el UUID al crear');

$invalido = $nuevo;
$invalido['uuid'] = 'AAAAAAAA-BBBB-CCCC-DDDD-EEEEEEEEEEE1';
$invalido['id_contaminante'] = 99;
[$estado, ] = $nodos->manejar('POST', '/api/nodos', $invalido, 'Bearer ' . $tokenAdmin);
afirmar($estado === 400, 'H27 valida el contaminante');

$invalido = $nuevo;
$invalido['uuid'] = 'AAAAAAAA-BBBB-CCCC-DDDD-EEEEEEEEEEE2';
$invalido['id_usuario'] = 999;
[$estado, ] = $nodos->manejar('POST', '/api/nodos', $invalido, 'Bearer ' . $tokenAdmin);
afirmar($estado === 400, 'H27 valida el portador');

// --- Edición ---
$edicion = [
    'nombre' => 'Sensor editado',
    'id_contaminante' => 2,
    'id_usuario' => null,
    'estado' => 'mantenimiento',
    'activo' => false,
];
[$estado, $cuerpo] = $nodos->manejar('PUT', '/api/nodos/2', $edicion, 'Bearer ' . $tokenAdmin);
afirmar($estado === 200 && ($cuerpo['ok'] ?? false), 'H27 el admin edita un sensor');
afirmar(
    $mediciones->nodos[2]['nombre'] === 'Sensor editado'
    && (int) $mediciones->nodos[2]['id_contaminante'] === 2
    && $mediciones->nodos[2]['estado'] === 'mantenimiento'
    && $mediciones->nodos[2]['activo'] === false,
    'H27 los cambios del sensor se guardan'
);
afirmar($mediciones->nodos[2]['id_usuario'] === null, 'H27 el admin puede dejar el sensor sin portador');

[$estado, ] = $nodos->manejar('PUT', '/api/nodos/99', $edicion, 'Bearer ' . $tokenAdmin);
afirmar($estado === 404, 'H27 avisa si el sensor a editar no existe');

// --- Baja lógica ---
[$estado, $cuerpo] = $nodos->manejar('DELETE', '/api/nodos/2', null, 'Bearer ' . $tokenAdmin);
afirmar($estado === 200 && ($cuerpo['ok'] ?? false), 'H27 el admin desactiva un sensor');
afirmar($mediciones->nodos[2]['activo'] === false, 'H27 la baja es lógica');

[$estado, $cuerpo] = $nodos->manejar('DELETE', '/api/nodos/2', null, 'Bearer ' . $tokenAdmin);
afirmar($estado === 200 && ($cuerpo['ok'] ?? false), 'H27 desactivar dos veces es idempotente');

// --- Mediciones ---
[$estado, $cuerpo] = $informes->manejar('DELETE', '/api/informes/mediciones/10', null, 'Bearer ' . $tokenAdmin);
afirmar($estado === 200 && ($cuerpo['ok'] ?? false), 'H27 el admin borra una medición');
afirmar($mediciones->mediciones === [], 'H27 la medición desaparece');

[$estado, ] = $informes->manejar('DELETE', '/api/informes/mediciones/99', null, 'Bearer ' . $tokenAdmin);
afirmar($estado === 404, 'H27 avisa si la medición no existe');

if ($fallos > 0) {
    fwrite(STDERR, "$fallos fallo(s)\n");
    exit(1);
}

echo "Todos los tests de gestión admin han pasado.\n";
