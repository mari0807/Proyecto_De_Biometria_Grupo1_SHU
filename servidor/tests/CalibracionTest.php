<?php

declare(strict_types=1);

use QueAire\BusinessLogic\Logica;

require dirname(__DIR__) . '/src/database/CorreoYaRegistrado.php';
require dirname(__DIR__) . '/src/database/RepositorioUsuarios.php';
require dirname(__DIR__) . '/src/database/RepositorioMediciones.php';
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

function varianza(array $valores): float
{
    $media = array_sum($valores) / count($valores);
    $suma = 0.0;
    foreach ($valores as $valor) {
        $suma += ($valor - $media) ** 2;
    }

    return $suma / count($valores);
}

$UUID = '45505347-2d47-5449-202d-4f3320202020';
$mediciones = new RepositorioMedicionesMemoria();
$mediciones->nodos[1] = [
    'id_nodo' => 1, 'uuid' => $UUID, 'major' => 1,
    'nombre' => 'Sensor calibración', 'estado' => 'activo', 'activo' => true,
    'id_usuario' => 1, 'id_contaminante' => 4,
    'contaminante' => 'O3', 'unidad' => 'ppb',
];

$repoUsuarios = new RepositorioMemoria();
$repoUsuarios->crear('Ana', 'Pérez', 'ana@correo.com',
    password_hash('Test1234!', PASSWORD_BCRYPT), 3, true);
$logica = new Logica($repoUsuarios, 'secreto-test', 3600, null, $mediciones);
$token = (string) $logica->iniciarSesion('ana@correo.com', 'Test1234!')->token;

$minor = [100, 200, 100, 200, 100];
$brutos = [];
$calibrados = [];
foreach ($minor as $i => $valorMinor) {
    $fecha = gmdate('Y-m-d H:i:s', time() - 600 + ($i * 30));
    $resultado = $logica->registrarMedicion(
        $token,
        $UUID,
        1,
        $valorMinor,
        $fecha,
        38.99646,
        -0.16603
    );
    afirmar($resultado['ok'], 'H4 ingesta ' . ($i + 1));
    $brutos[] = (float) $resultado['medicion']['valor_bruto'];
    $calibrados[] = (float) $resultado['medicion']['valor'];
}

afirmar(
    $brutos === [1000.0, 2000.0, 1000.0, 2000.0, 1000.0],
    'H4 conserva la serie bruta'
);
afirmar(
    $calibrados[0] === $brutos[0],
    'H4 la primera medición coincide con la bruta'
);
afirmar(
    varianza($calibrados) < varianza($brutos),
    'H4 la serie calibrada es más estable que la bruta'
);
afirmar(
    end($calibrados) < 1500.0 && end($calibrados) > 1000.0,
    'H4 el EMA suaviza el pico hacia la media'
);

if ($fallos > 0) {
    fwrite(STDERR, "$fallos fallo(s)\n");
    exit(1);
}

echo "Todos los tests de calibración han pasado.\n";
