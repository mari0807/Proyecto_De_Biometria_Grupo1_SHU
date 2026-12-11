<?php

declare(strict_types=1);

use QueAire\BusinessLogic\CorreoArchivo;
use QueAire\BusinessLogic\CorreoPhpMail;
use QueAire\BusinessLogic\CorreoSmtp;
use QueAire\BusinessLogic\Logica;
use QueAire\Communication\ApiAuth;
use QueAire\Communication\ApiComunicaciones;
use QueAire\Communication\ApiInformes;
use QueAire\Communication\ApiMapa;
use QueAire\Communication\ApiMediciones;
use QueAire\Communication\ApiMiSensor;
use QueAire\Communication\ApiNodos;
use QueAire\Communication\ApiRecorridos;
use QueAire\Database\ComunicacionRepositorio;
use QueAire\Database\Conexion;
use QueAire\Database\MedicionRepositorio;
use QueAire\Database\NotificacionRepositorio;
use QueAire\Database\UsuarioRepositorio;

require dirname(__DIR__) . '/src/database/CorreoYaRegistrado.php';
require dirname(__DIR__) . '/src/database/RepositorioUsuarios.php';
require dirname(__DIR__) . '/src/database/RepositorioMediciones.php';
require dirname(__DIR__) . '/src/database/Conexion.php';
require dirname(__DIR__) . '/src/database/UsuarioRepositorio.php';
require dirname(__DIR__) . '/src/database/MedicionRepositorio.php';
require dirname(__DIR__) . '/src/database/RepositorioComunicaciones.php';
require dirname(__DIR__) . '/src/database/ComunicacionRepositorio.php';
require dirname(__DIR__) . '/src/database/NotificacionRepositorio.php';
require dirname(__DIR__) . '/src/business_logic/ResultadoAuth.php';
require dirname(__DIR__) . '/src/business_logic/Token.php';
require dirname(__DIR__) . '/src/business_logic/CorreoEnviador.php';
require dirname(__DIR__) . '/src/business_logic/CorreoArchivo.php';
require dirname(__DIR__) . '/src/business_logic/CorreoPhpMail.php';
require dirname(__DIR__) . '/src/business_logic/CorreoSmtp.php';
require dirname(__DIR__) . '/src/business_logic/Logica.php';
require dirname(__DIR__) . '/src/communication/ApiAuth.php';
require dirname(__DIR__) . '/src/communication/ApiMapa.php';
require dirname(__DIR__) . '/src/communication/ApiRecorridos.php';
require dirname(__DIR__) . '/src/communication/ApiMediciones.php';
require dirname(__DIR__) . '/src/communication/ApiMiSensor.php';
require dirname(__DIR__) . '/src/communication/ApiNodos.php';
require dirname(__DIR__) . '/src/communication/ApiComunicaciones.php';
require dirname(__DIR__) . '/src/communication/ApiInformes.php';

$rutaArchivo = parse_url($_SERVER['REQUEST_URI'] ?? '/', PHP_URL_PATH);
$fichero = __DIR__ . (is_string($rutaArchivo) ? $rutaArchivo : '/');
if (
    ($rutaArchivo === '/perfiles' || str_starts_with((string) $rutaArchivo, '/perfiles/'))
    && is_file($fichero)
) {
    return false;
}

header('Access-Control-Allow-Origin: *');
header('Access-Control-Allow-Headers: Authorization, Content-Type');
header('Access-Control-Allow-Methods: GET, POST, PUT, DELETE, OPTIONS');

$metodo = $_SERVER['REQUEST_METHOD'] ?? 'GET';
if ($metodo === 'OPTIONS') {
    http_response_code(204);
    exit;
}

/** @var array{db: array{host: string, puerto: string, nombre: string, usuario: string, password: string}, auth_secreto: string, token_ttl: int, confirmacion_ttl?: int, url_base?: string, correo_modo?: string, smtp?: array{host?: string, puerto?: string|int, usuario?: string, password?: string, from?: string, from_nombre?: string}} $config */
$config = require dirname(__DIR__) . '/config.php';

try {
    $pdo = Conexion::abrir($config['db']);
} catch (Throwable $e) {
    http_response_code(500);
    header('Content-Type: application/json; charset=utf-8');
    echo json_encode([
        'ok' => false,
        'mensaje' => 'Base de datos no disponible.',
    ], JSON_UNESCAPED_UNICODE);
    exit;
}

$smtp = is_array($config['smtp'] ?? null) ? $config['smtp'] : [];
$hostSmtp = trim((string) ($smtp['host'] ?? ''));
$modoCorreo = strtolower(trim((string) ($config['correo_modo'] ?? '')));
if ($modoCorreo === '') {
    $modoCorreo = $hostSmtp !== '' ? 'smtp' : 'archivo';
}

if ($modoCorreo === 'smtp' && $hostSmtp !== '') {
    $correo = new CorreoSmtp(
        $hostSmtp,
        (int) ($smtp['puerto'] ?? 587),
        (string) ($smtp['usuario'] ?? ''),
        (string) ($smtp['password'] ?? ''),
        (string) ($smtp['from'] ?? ($smtp['usuario'] ?? 'noreply@localhost')),
        (string) ($smtp['from_nombre'] ?? 'QuéAire')
    );
} elseif ($modoCorreo === 'php') {
    $correo = new CorreoPhpMail(
        (string) ($smtp['from'] ?? ''),
        (string) ($smtp['from_nombre'] ?? 'QuéAire')
    );
} else {
    $correo = new CorreoArchivo(dirname(__DIR__) . '/tmp/correos');
}

$urlBase = trim((string) ($config['url_base'] ?? ''));
if ($urlBase === '') {
    $https = (!empty($_SERVER['HTTPS']) && $_SERVER['HTTPS'] !== 'off')
        || (isset($_SERVER['SERVER_PORT']) && (string) $_SERVER['SERVER_PORT'] === '443');
    $scheme = $https ? 'https' : 'http';
    $host = (string) ($_SERVER['HTTP_HOST'] ?? 'localhost');
    $urlBase = $scheme . '://' . $host;
}

$logica = new Logica(
    new UsuarioRepositorio($pdo),
    $config['auth_secreto'],
    // H2/H5: el servicio BLE necesita sesiones largas; mínimo 12 h.
    max(43200, (int) $config['token_ttl']),
    null,
    new MedicionRepositorio($pdo),
    48,
    $correo,
    (int) ($config['confirmacion_ttl'] ?? 86400),
    $urlBase,
    new ComunicacionRepositorio($pdo),
    new NotificacionRepositorio($pdo)
);
$api = new ApiAuth($logica);
$apiMapa = new ApiMapa($logica);
$apiRecorridos = new ApiRecorridos($logica);
$apiMediciones = new ApiMediciones($logica);
$apiMiSensor = new ApiMiSensor($logica);
$apiNodos = new ApiNodos($logica);
$apiComunicaciones = new ApiComunicaciones($logica);
$apiInformes = new ApiInformes($logica);

$ruta = parse_url($_SERVER['REQUEST_URI'] ?? '/', PHP_URL_PATH);
$ruta = is_string($ruta) ? $ruta : '/';
// Normaliza a /api/... (Plesk, subcarpeta, index.php o PATH_INFO).
if (preg_match('#/api/index\.php(/.*)$#', $ruta, $m) === 1) {
    $ruta = '/api' . $m[1];
} elseif (preg_match('#(/api/.+)$#', $ruta, $m) === 1) {
    $ruta = $m[1];
} elseif (
    preg_match('#/api(?:/index\.php)?/?$#', $ruta) === 1
    && !empty($_SERVER['PATH_INFO'])
    && is_string($_SERVER['PATH_INFO'])
) {
    $ruta = '/api' . $_SERVER['PATH_INFO'];
} elseif (preg_match('#(/api)$#', $ruta, $m) === 1) {
    $ruta = '/api';
}
$ruta = rtrim($ruta, '/') ?: '/';
$cuerpo = json_decode(file_get_contents('php://input') ?: '', true);
$autorizacion = $_SERVER['HTTP_AUTHORIZATION'] ?? ($_SERVER['REDIRECT_HTTP_AUTHORIZATION'] ?? null);
$autorizacion = is_string($autorizacion) ? $autorizacion : null;

if (str_starts_with($ruta, '/api/mapa')) {
    [$estado, $respuesta] = $apiMapa->manejar(
        $metodo,
        $ruta,
        is_array($cuerpo) ? $cuerpo : null,
        $autorizacion
    );
} elseif (str_starts_with($ruta, '/api/recorridos')) {
    [$estado, $respuesta] = $apiRecorridos->manejar(
        $metodo,
        $ruta,
        is_array($cuerpo) ? $cuerpo : null,
        $autorizacion
    );
} elseif (str_starts_with($ruta, '/api/mediciones')) {
    [$estado, $respuesta] = $apiMediciones->manejar(
        $metodo,
        $ruta,
        $cuerpo,
        $autorizacion
    );
} elseif (str_starts_with($ruta, '/api/mi-sensor')) {
    [$estado, $respuesta] = $apiMiSensor->manejar(
        $metodo,
        $ruta,
        is_array($cuerpo) ? $cuerpo : null,
        $autorizacion
    );
} elseif (str_starts_with($ruta, '/api/nodos')) {
    [$estado, $respuesta] = $apiNodos->manejar(
        $metodo,
        $ruta,
        is_array($cuerpo) ? $cuerpo : null,
        $autorizacion
    );
 } elseif (str_starts_with($ruta, '/api/comunicaciones')) {
    [$estado, $respuesta] = $apiComunicaciones->manejar(
        $metodo,
        $ruta,
        is_array($cuerpo) ? $cuerpo : null,
        $autorizacion
    );
} elseif (str_starts_with($ruta, '/api/informes')) {
    [$estado, $respuesta] = $apiInformes->manejar(
        $metodo,
        $ruta,
        is_array($cuerpo) ? $cuerpo : null,
        $autorizacion
    );
} else {
    [$estado, $respuesta] = $api->manejar(
        $metodo,
        $ruta,
        is_array($cuerpo) ? $cuerpo : null,
        $autorizacion
    );
}

http_response_code($estado);
if ($respuesta !== null) {
    header('Content-Type: application/json; charset=utf-8');
    echo json_encode($respuesta, JSON_UNESCAPED_UNICODE);
}
