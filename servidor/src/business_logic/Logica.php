<?php

declare(strict_types=1);

namespace QueAire\BusinessLogic;

use QueAire\Database\CorreoYaRegistrado;
use QueAire\Database\NotificacionRepositorio;
use QueAire\Database\RepositorioComunicaciones;
use QueAire\Database\RepositorioMediciones;
use QueAire\Database\RepositorioUsuarios;

/**
 *                 --------- Logica ------------------
 * Capa de negocio: autenticacion/usuarios + mapa.
 * Sin HTTP; acceso a datos solo via repositorios.
 */
final class Logica
{
    private const ROL_POR_DEFECTO = 'usuario';
    private const MIN_PASSWORD = 8;
    private const MAX_PASSWORD = 72;
    private const HISTORIAL_MAXIMO = 48;
    private const CONFIRMACION_TTL_DEFECTO = 86400;
    private const EMA_ALPHA = 0.3;
    private const RECORRIDO_MAX_HUECO_S = 10800;      // 3 h entre lecturas
    private const RECORRIDO_MAX_VELOCIDAD_M_S = 8.34; // 30 km/h

    /** @var callable(): int */
    private $reloj;

    private CorreoEnviador $correo;

    public function __construct(
        private RepositorioUsuarios $repositorio,
        private string $secreto,
        private int $ttlSegundos = 600,
        ?callable $reloj = null,
        private ?RepositorioMediciones $mediciones = null,
        private int $historialMaximo = self::HISTORIAL_MAXIMO,
        ?CorreoEnviador $correo = null,
        private int $confirmacionTtl = self::CONFIRMACION_TTL_DEFECTO,
        private string $urlBase = 'http://localhost',
        private ?RepositorioComunicaciones $comunicaciones = null,
        private ?NotificacionRepositorio $notificaciones = null
    ) {
        $this->reloj = $reloj ?? static fn (): int => time();
        $this->correo = $correo ?? new CorreoArchivo(dirname(__DIR__, 2) . '/tmp/correos');
    }

    /**
     * --------------------
     * nombre: Text, apellidos: Text, email: Text, password: Text --> registrar() --> ResultadoAuth
     * --------------------
     * Crea cuenta pendiente de confirmar correo (SMTP). Sin JWT hasta confirmar.
     * Con mediciones activas exige id_nodo libre (NODO_SENSOR sin portador).
     */
    public function registrar(
        string $nombre,
        string $apellidos,
        string $email,
        string $password,
        int $idNodo = 0
    ): ResultadoAuth {
        $nombre = trim($nombre);
        $apellidos = trim($apellidos);
        $email = strtolower(trim($email));

        if ($nombre === '') {
            return ResultadoAuth::fallo('datos_invalidos', 'El nombre es obligatorio.');
        }
        if ($apellidos === '') {
            return ResultadoAuth::fallo('datos_invalidos', 'Los apellidos son obligatorios.');
        }
        if ($email === '') {
            return ResultadoAuth::fallo('datos_invalidos', 'El correo electrónico es obligatorio.');
        }
        if (!$this->emailValido($email)) {
            return ResultadoAuth::fallo('datos_invalidos', 'El correo electrónico no tiene un formato correcto.');
        }
        $errorPassword = $this->errorPassword($password);
        if ($errorPassword !== null) {
            return ResultadoAuth::fallo('datos_invalidos', $errorPassword);
        }

        $sensorLibre = null;
        if ($this->mediciones !== null) {
            if ($idNodo < 1) {
                return ResultadoAuth::fallo('datos_invalidos', 'El ID del sensor es obligatorio.');
            }
            $sensorLibre = $this->mediciones->sensorLibre($idNodo);
            if ($sensorLibre === null) {
                return ResultadoAuth::fallo(
                    'datos_invalidos',
                    "El sensor {$idNodo} no existe en la base de datos. Prueba un ID libre entre 1 y 100."
                );
            }
            if (isset($sensorLibre['error'])) {
                $motivo = $sensorLibre['error'] === 'ocupado'
                    ? "El sensor {$idNodo} ya está vinculado a otra cuenta. Prueba otro ID libre (1–100)."
                    : "El sensor {$idNodo} está inactivo.";
                return ResultadoAuth::fallo('datos_invalidos', $motivo);
            }
        }

        $idRol = $this->repositorio->idRolPorNombre(self::ROL_POR_DEFECTO);
        if ($idRol === null) {
            return ResultadoAuth::fallo('datos_invalidos', 'No se puede registrar: falta el rol usuario.');
        }

        $hash = password_hash($password, PASSWORD_BCRYPT);
        if ($hash === false || strlen($hash) > 255) {
            return ResultadoAuth::fallo('datos_invalidos', 'No se ha podido proteger la contraseña.');
        }

        $ahora = ($this->reloj)();
        $tokenConfirmacion = bin2hex(random_bytes(32));
        $expira = gmdate('Y-m-d H:i:s', $ahora + max(60, $this->confirmacionTtl));

        $existente = $this->repositorio->buscarPorEmail($email);
        if ($existente !== null) {
            if ($existente['activo'] && $existente['email_confirmado']) {
                return ResultadoAuth::fallo('correo_registrado', 'Ese correo ya está registrado.');
            }
            $this->repositorio->reiniciarRegistroPendiente(
                $existente['id_usuario'],
                $nombre,
                $apellidos,
                $hash,
                $tokenConfirmacion,
                $expira
            );
            $id = $existente['id_usuario'];
        } else {
            try {
                $id = $this->repositorio->crear(
                    $nombre,
                    $apellidos,
                    $email,
                    $hash,
                    $idRol,
                    false,
                    $tokenConfirmacion,
                    $expira
                );
            } catch (CorreoYaRegistrado) {
                return ResultadoAuth::fallo('correo_registrado', 'Ese correo ya está registrado.');
            }
        }

        if ($sensorLibre !== null && $this->mediciones !== null) {
            if (!$this->mediciones->asignarSensor($idNodo, $id)) {
                return ResultadoAuth::fallo(
                    'datos_invalidos',
                    'No se ha podido vincular el sensor. Prueba con otro ID.'
                );
            }
        }

        $this->enviarCorreoConfirmacion($email, $nombre, $tokenConfirmacion);

        return ResultadoAuth::acierto('Te hemos enviado un correo para confirmar tu cuenta.', [
            'id_usuario' => $id,
            'nombre' => $nombre,
            'apellidos' => $apellidos,
            'email' => $email,
            'rol' => self::ROL_POR_DEFECTO,
            'foto' => '',
        ]);
    }

    /**
     * --------------------
     * token_confirmacion: Text --> confirmarCorreo() --> ResultadoAuth
     * --------------------
     */
    public function confirmarCorreo(string $tokenConfirmacion): ResultadoAuth
    {
        $tokenConfirmacion = trim($tokenConfirmacion);
        if ($tokenConfirmacion === '' || strlen($tokenConfirmacion) !== 64) {
            return ResultadoAuth::fallo('token_confirmacion_invalido', 'El enlace de confirmación no es válido.');
        }

        $fila = $this->repositorio->buscarPorTokenConfirmacion($tokenConfirmacion);
        if ($fila === null) {
            return ResultadoAuth::fallo('token_confirmacion_invalido', 'El enlace de confirmación no es válido o ya se usó.');
        }

        $expira = $fila['token_confirmacion_expira'];
        $expiraTs = $expira === '' ? false : strtotime($expira . ' UTC');
        if ($expiraTs === false || $expiraTs < ($this->reloj)()) {
            return ResultadoAuth::fallo('token_confirmacion_invalido', 'El enlace de confirmación ha caducado. Regístrate de nuevo.');
        }

        $this->repositorio->marcarEmailConfirmado($fila['id_usuario']);
        $actualizado = $this->repositorio->buscarPorId($fila['id_usuario']);
        if ($actualizado === null) {
            return ResultadoAuth::fallo('token_confirmacion_invalido', 'No se ha podido confirmar la cuenta.');
        }

        return ResultadoAuth::acierto('Correo confirmado. Ya puedes iniciar sesión.', $this->publico($actualizado), '');
    }

    /**
     * --------------------
     * email: Text --> solicitarRecuperacion() --> ResultadoAuth
     * --------------------
     * Siempre el mismo mensaje (no revela si el correo existe).
     */
    public function solicitarRecuperacion(string $email): ResultadoAuth
    {
        $mensajeOk = 'Si el correo está registrado, te hemos enviado un enlace para restablecer la contraseña.';
        $email = strtolower(trim($email));
        if ($email === '' || !$this->emailValido($email)) {
            return ResultadoAuth::fallo('datos_invalidos', 'El correo electrónico no tiene un formato correcto.');
        }

        $fila = $this->repositorio->buscarPorEmail($email);
        if ($fila !== null && $fila['activo'] && $fila['email_confirmado']) {
            $ahora = ($this->reloj)();
            $token = bin2hex(random_bytes(32));
            $expira = gmdate('Y-m-d H:i:s', $ahora + max(60, $this->confirmacionTtl));
            $this->repositorio->guardarTokenRecuperacion($fila['id_usuario'], $token, $expira);
            $this->enviarCorreoRecuperacion($email, $fila['nombre'], $token);
        }

        return ResultadoAuth::acierto($mensajeOk, ResultadoAuth::usuarioVacio(), '');
    }

    /**
     * --------------------
     * token_recuperacion: Text, password: Text --> restablecerPassword() --> ResultadoAuth
     * --------------------
     */
    public function restablecerPassword(string $tokenRecuperacion, string $password): ResultadoAuth
    {
        $tokenRecuperacion = trim($tokenRecuperacion);
        if ($tokenRecuperacion === '' || strlen($tokenRecuperacion) !== 64) {
            return ResultadoAuth::fallo('token_recuperacion_invalido', 'El enlace de recuperación no es válido.');
        }

        $errorPassword = $this->errorPassword($password);
        if ($errorPassword !== null) {
            return ResultadoAuth::fallo('datos_invalidos', $errorPassword);
        }

        $fila = $this->repositorio->buscarPorTokenRecuperacion($tokenRecuperacion);
        if ($fila === null || !$fila['activo']) {
            return ResultadoAuth::fallo('token_recuperacion_invalido', 'El enlace de recuperación no es válido o ya se usó.');
        }

        $expira = $fila['token_recuperacion_expira'];
        $expiraTs = $expira === '' ? false : strtotime($expira . ' UTC');
        if ($expiraTs === false || $expiraTs < ($this->reloj)()) {
            return ResultadoAuth::fallo('token_recuperacion_invalido', 'El enlace de recuperación ha caducado. Solicita uno nuevo.');
        }

        $hash = password_hash($password, PASSWORD_BCRYPT);
        if ($hash === false || strlen($hash) > 255) {
            return ResultadoAuth::fallo('datos_invalidos', 'No se ha podido proteger la contraseña.');
        }

        $this->repositorio->restablecerPasswordConToken($fila['id_usuario'], $hash);

        return ResultadoAuth::acierto('Contraseña actualizada. Ya puedes iniciar sesión.', ResultadoAuth::usuarioVacio(), '');
    }

    /**
     * --------------------
     * email: Text, password: Text --> iniciarSesion() --> ResultadoAuth
     * --------------------
     * Solo cuentas activas y con email confirmado. Actualiza ultimo_acceso.
     */
    public function iniciarSesion(string $email, string $password): ResultadoAuth
    {
        $email = strtolower(trim($email));
        $fila = $email === '' ? null : $this->repositorio->buscarPorEmail($email);
        if ($fila === null || !password_verify($password, $fila['password_hash'])) {
            return ResultadoAuth::fallo('credenciales_invalidas', 'Correo o contraseña incorrectos.');
        }
        if (!$fila['activo']) {
            return ResultadoAuth::fallo('cuenta_inactiva', 'La cuenta no está activa.');
        }
        if (!$fila['email_confirmado']) {
            return ResultadoAuth::fallo(
                'correo_no_confirmado',
                'Debes confirmar tu correo antes de iniciar sesión. Revisa tu bandeja de entrada.'
            );
        }

        $ahora = ($this->reloj)();
        $this->repositorio->registrarAcceso($fila['id_usuario'], gmdate('Y-m-d H:i:s', $ahora));
        $token = (new Token())->emitir($fila['id_usuario'], $fila['rol'], $this->secreto, $ahora, $this->ttlSegundos);

        return ResultadoAuth::acierto('Sesión iniciada.', $this->publico($fila), $token);
    }

    /**
     * --------------------
     * token: Text --> cerrarSesion() --> B
     * --------------------
     * No hay sesión en base de datos. Devuelve si el token era válido;
     * la credencial almacenada la borra el cliente.
     */
    public function cerrarSesion(string $token): bool
    {
        return (new Token())->leer($token, $this->secreto, ($this->reloj)()) !== null;
    }

    /**
     * --------------------
     * token: Text --> comprobarSesion() --> ResultadoAuth
     * --------------------
     * Rechaza token caducado, firma inválida o cuenta inactiva.
     */
    public function comprobarSesion(string $token): ResultadoAuth
    {
        $datos = (new Token())->leer($token, $this->secreto, ($this->reloj)());
        if ($datos === null) {
            return ResultadoAuth::fallo('sesion_invalida', 'La sesión no es válida.');
        }

        $fila = $this->repositorio->buscarPorId($datos['id_usuario']);
        if ($fila === null || !$fila['activo']) {
            return ResultadoAuth::fallo('sesion_invalida', 'La cuenta no está activa.');
        }

        return ResultadoAuth::acierto('Sesión válida.', $this->publico($fila), '');
    }

    /**
     * --------------------
     * token: Text, nombre: Text, apellidos: Text, email: Text,
     * password: Text, foto_perfil: Text, password_nueva: Text --> actualizarPerfil() --> ResultadoAuth
     * --------------------
     * Exige la contraseña actual. foto_perfil vacío = no cambia la foto.
     * quitarFoto = true borra la foto (foto_perfil vacío en BD).
     * password_nueva vacío = no cambia la contraseña.
     * No guarda binarios: solo la ruta relativa ya guardada en el sistema de ficheros.
     */
    public function actualizarPerfil(
        string $token,
        string $nombre,
        string $apellidos,
        string $email,
        string $password,
        string $fotoPerfil = '',
        string $passwordNueva = '',
        bool $quitarFoto = false
    ): ResultadoAuth {
        $datos = (new Token())->leer($token, $this->secreto, ($this->reloj)());
        if ($datos === null) {
            return ResultadoAuth::fallo('sesion_invalida', 'La sesión no es válida.');
        }

        $fila = $this->repositorio->buscarPorId($datos['id_usuario']);
        if ($fila === null || !$fila['activo']) {
            return ResultadoAuth::fallo('sesion_invalida', 'La cuenta no está activa.');
        }
        if ($password === '' || !password_verify($password, $fila['password_hash'])) {
            return ResultadoAuth::fallo('credenciales_invalidas', 'La contraseña no es correcta.');
        }

        $nombre = trim($nombre);
        $apellidos = trim($apellidos);
        $email = strtolower(trim($email));
        $fotoPerfil = trim($fotoPerfil);
        $passwordNueva = trim($passwordNueva);

        if ($nombre === '') {
            return ResultadoAuth::fallo('datos_invalidos', 'El nombre es obligatorio.');
        }
        if ($apellidos === '') {
            return ResultadoAuth::fallo('datos_invalidos', 'Los apellidos son obligatorios.');
        }
        if ($email === '') {
            return ResultadoAuth::fallo('datos_invalidos', 'El correo electrónico es obligatorio.');
        }
        if (!$this->emailValido($email)) {
            return ResultadoAuth::fallo('datos_invalidos', 'El correo electrónico no tiene un formato correcto.');
        }
        if ($quitarFoto && $fotoPerfil !== '') {
            return ResultadoAuth::fallo('datos_invalidos', 'No se puede cambiar y quitar la foto a la vez.');
        }
        if ($fotoPerfil !== '' && (strlen($fotoPerfil) > 255 || str_contains($fotoPerfil, '..'))) {
            return ResultadoAuth::fallo('datos_invalidos', 'La foto de perfil no es válida.');
        }
        if ($passwordNueva !== '') {
            $errorPassword = $this->errorPassword($passwordNueva);
            if ($errorPassword !== null) {
                return ResultadoAuth::fallo('datos_invalidos', $errorPassword);
            }
        }

        $rutaFoto = $quitarFoto ? '' : ($fotoPerfil === '' ? null : $fotoPerfil);
        $hashNuevo = $passwordNueva === '' ? null : password_hash($passwordNueva, PASSWORD_BCRYPT);
        try {
            $this->repositorio->actualizarPerfil(
                $fila['id_usuario'],
                $nombre,
                $apellidos,
                $email,
                $rutaFoto,
                $hashNuevo
            );
        } catch (CorreoYaRegistrado) {
            return ResultadoAuth::fallo('correo_registrado', 'Ese correo ya está registrado.');
        }

        $actualizado = $this->repositorio->buscarPorId($fila['id_usuario']);
        if ($actualizado === null) {
            return ResultadoAuth::fallo('sesion_invalida', 'La cuenta no está activa.');
        }

        return ResultadoAuth::acierto('Perfil actualizado correctamente.', $this->publico($actualizado), '');
    }

    /**
     * --------------------
     * token: Text, password: Text --> borrarCuenta() --> ResultadoAuth
     * --------------------
     * Baja lógica (activo = FALSE). Exige la contraseña actual.
     */
    public function borrarCuenta(string $token, string $password): ResultadoAuth
    {
        $datos = (new Token())->leer($token, $this->secreto, ($this->reloj)());
        if ($datos === null) {
            return ResultadoAuth::fallo('sesion_invalida', 'La sesión no es válida.');
        }

        $fila = $this->repositorio->buscarPorId($datos['id_usuario']);
        if ($fila === null || !$fila['activo']) {
            return ResultadoAuth::fallo('sesion_invalida', 'La cuenta no está activa.');
        }
        if ($password === '' || !password_verify($password, $fila['password_hash'])) {
            return ResultadoAuth::fallo('credenciales_invalidas', 'La contraseña no es correcta.');
        }

        try {
            $this->repositorio->eliminar($fila['id_usuario']);
        } catch (\RuntimeException $e) {
            return ResultadoAuth::fallo('datos_invalidos', $e->getMessage());
        }

        return ResultadoAuth::acierto('Cuenta eliminada correctamente.', ResultadoAuth::usuarioVacio(), '');
    }

    /**
     * --------------------
     * token: Text --> listarUsuarios() --> (ok: B, codigo: Text, mensaje: Text, usuarios: *)
     * --------------------
     * Solo admin. No incluye password_hash.
     *
     * @return array{ok: bool, codigo: string, mensaje: string, usuarios: list<array{id_usuario: int, nombre: string, apellidos: string, email: string, rol: string, activo: bool, foto: string}>}
     */
    public function listarUsuarios(string $token): array
    {
        $admin = $this->exigirAdmin($token);
        if ($admin !== null) {
            return ['ok' => false, 'codigo' => $admin->codigo, 'mensaje' => $admin->mensaje, 'usuarios' => []];
        }

        $usuarios = [];
        foreach ($this->repositorio->listarTodos() as $fila) {
            $sensor = null;
            if ($this->mediciones !== null && ($fila['rol'] ?? '') === 'usuario') {
                $sensor = $this->mediciones->sensorDelUsuario((int) $fila['id_usuario']);
            }
            $usuarios[] = [
                'id_usuario' => $fila['id_usuario'],
                'nombre' => $fila['nombre'],
                'apellidos' => $fila['apellidos'],
                'email' => $fila['email'],
                'rol' => $fila['rol'],
                'activo' => $fila['activo'],
                'foto' => $this->publico($fila)['foto'],
                'id_nodo' => $sensor['id_nodo'] ?? null,
                'sensor_nombre' => $sensor['nombre'] ?? null,
                'sensor_estado' => $sensor['estado'] ?? null,
                'sensor_contaminante' => $sensor['contaminante'] ?? null,
            ];
        }

        return ['ok' => true, 'codigo' => 'ok', 'mensaje' => 'Listado de usuarios.', 'usuarios' => $usuarios];
    }

    /**
     * --------------------
     * token: Text, id_usuario: N, nombre: Text, apellidos: Text,
     * email: Text, activo: B, rol: Text --> actualizarUsuarioAdmin() --> ResultadoAuth
     * --------------------
     * Solo admin. Puede cambiar datos, rol (admin|usuario) y alta/baja lógica.
     */
    public function actualizarUsuarioAdmin(
        string $token,
        int $idUsuario,
        string $nombre,
        string $apellidos,
        string $email,
        bool $activo,
        string $rol
    ): ResultadoAuth {
        $admin = $this->exigirAdmin($token);
        if ($admin !== null) {
            return $admin;
        }

        $datos = (new Token())->leer($token, $this->secreto, ($this->reloj)());
        $idAdmin = $datos['id_usuario'] ?? 0;

        $fila = $this->repositorio->buscarPorId($idUsuario);
        if ($fila === null) {
            return ResultadoAuth::fallo('datos_invalidos', 'No se ha encontrado ese usuario.');
        }

        $nombre = trim($nombre);
        $apellidos = trim($apellidos);
        $email = strtolower(trim($email));
        $rol = strtolower(trim($rol));

        if ($nombre === '') {
            return ResultadoAuth::fallo('datos_invalidos', 'El nombre es obligatorio.');
        }
        if ($apellidos === '') {
            return ResultadoAuth::fallo('datos_invalidos', 'Los apellidos son obligatorios.');
        }
        if ($email === '' || !$this->emailValido($email)) {
            return ResultadoAuth::fallo('datos_invalidos', 'El correo electrónico no tiene un formato correcto.');
        }
        if ($rol !== 'admin' && $rol !== 'usuario') {
            return ResultadoAuth::fallo('datos_invalidos', 'El rol debe ser admin o usuario.');
        }
        if ($idUsuario === $idAdmin && !$activo) {
            return ResultadoAuth::fallo('datos_invalidos', 'No puedes darte de baja a ti mismo.');
        }
        if ($idUsuario === $idAdmin && $rol !== 'admin') {
            return ResultadoAuth::fallo('datos_invalidos', 'No puedes quitarte el rol de administrador.');
        }

        $idRol = $this->repositorio->idRolPorNombre($rol);
        if ($idRol === null) {
            return ResultadoAuth::fallo('datos_invalidos', 'El rol indicado no existe.');
        }

        try {
            $this->repositorio->actualizarPorAdmin($idUsuario, $nombre, $apellidos, $email, $activo, $idRol);
        } catch (CorreoYaRegistrado) {
            return ResultadoAuth::fallo('correo_registrado', 'Ese correo ya está registrado.');
        }

        $actualizado = $this->repositorio->buscarPorId($idUsuario);
        if ($actualizado === null) {
            return ResultadoAuth::fallo('datos_invalidos', 'No se ha encontrado ese usuario.');
        }

        return ResultadoAuth::acierto('Usuario actualizado correctamente.', $this->publico($actualizado), '');
    }

    /**
     * --------------------
     * token: Text, nombre: Text, apellidos: Text, email: Text, rol: Text
     * --> crearUsuarioAdmin() --> (ok, mensaje, password_temporal, usuario)
     * --------------------
     * Alta por admin. Genera contraseña temporal (no se elige a mano).
     *
     * @return array{ok: bool, codigo: string, mensaje: string, password_temporal: string, usuario: array{id_usuario: int, nombre: string, apellidos: string, email: string, rol: string, foto: string}}
     */
    public function crearUsuarioAdmin(
        string $token,
        string $nombre,
        string $apellidos,
        string $email,
        string $rol
    ): array {
        $vacio = [
            'ok' => false,
            'codigo' => 'datos_invalidos',
            'mensaje' => '',
            'password_temporal' => '',
            'usuario' => ResultadoAuth::usuarioVacio(),
        ];

        $admin = $this->exigirAdmin($token);
        if ($admin !== null) {
            $vacio['codigo'] = $admin->codigo;
            $vacio['mensaje'] = $admin->mensaje;

            return $vacio;
        }

        $nombre = trim($nombre);
        $apellidos = trim($apellidos);
        $email = strtolower(trim($email));
        $rol = strtolower(trim($rol));

        if ($nombre === '') {
            $vacio['mensaje'] = 'El nombre es obligatorio.';

            return $vacio;
        }
        if ($apellidos === '') {
            $vacio['mensaje'] = 'Los apellidos son obligatorios.';

            return $vacio;
        }
        if ($email === '' || !$this->emailValido($email)) {
            $vacio['mensaje'] = 'El correo electrónico no tiene un formato correcto.';

            return $vacio;
        }
        if ($rol !== 'admin' && $rol !== 'usuario') {
            $vacio['mensaje'] = 'El rol debe ser admin o usuario.';

            return $vacio;
        }

        $idRol = $this->repositorio->idRolPorNombre($rol);
        if ($idRol === null) {
            $vacio['mensaje'] = 'El rol indicado no existe.';

            return $vacio;
        }

        $password = $this->generarPasswordTemporal();
        $hash = password_hash($password, PASSWORD_BCRYPT);
        if ($hash === false) {
            $vacio['mensaje'] = 'No se ha podido generar la contraseña.';

            return $vacio;
        }

        try {
            $id = $this->repositorio->crear($nombre, $apellidos, $email, $hash, $idRol, true);
        } catch (CorreoYaRegistrado) {
            $vacio['codigo'] = 'correo_registrado';
            $vacio['mensaje'] = 'Ese correo ya está registrado.';

            return $vacio;
        }

        return [
            'ok' => true,
            'codigo' => 'ok',
            'mensaje' => 'Usuario creado. Copia la contraseña temporal ahora.',
            'password_temporal' => $password,
            'usuario' => [
                'id_usuario' => $id,
                'nombre' => $nombre,
                'apellidos' => $apellidos,
                'email' => $email,
                'rol' => $rol,
                'foto' => '',
            ],
        ];
    }

    /**
     * --------------------
     * token: Text, id_usuario: N --> borrarUsuarioAdmin() --> ResultadoAuth
     * --------------------
     * Borrado físico en BD; los sensores quedan libres para otro registro. No puede borrarse a sí mismo.
     */
    public function borrarUsuarioAdmin(string $token, int $idUsuario): ResultadoAuth
    {
        $admin = $this->exigirAdmin($token);
        if ($admin !== null) {
            return $admin;
        }

        $datos = (new Token())->leer($token, $this->secreto, ($this->reloj)());
        $idAdmin = (int) ($datos['id_usuario'] ?? 0);
        if ($idUsuario === $idAdmin) {
            return ResultadoAuth::fallo('datos_invalidos', 'No puedes borrar tu propia cuenta desde aquí.');
        }

        $fila = $this->repositorio->buscarPorId($idUsuario);
        if ($fila === null) {
            return ResultadoAuth::fallo('datos_invalidos', 'No se ha encontrado ese usuario.');
        }

        try {
            $this->repositorio->eliminar($idUsuario);
        } catch (\RuntimeException $e) {
            return ResultadoAuth::fallo('datos_invalidos', $e->getMessage());
        }

        return ResultadoAuth::acierto('Usuario eliminado de la base de datos.', ResultadoAuth::usuarioVacio(), '');
    }

    /**
     * --------------------
     * token: Text, id_usuario: N --> generarPasswordAdmin() --> (ok, mensaje, password_temporal, usuario)
     * --------------------
     * Genera una contraseña nueva. Nunca expone la anterior (solo había un hash).
     *
     * @return array{ok: bool, codigo: string, mensaje: string, password_temporal: string, usuario: array{id_usuario: int, nombre: string, apellidos: string, email: string, rol: string, foto: string}}
     */
    public function generarPasswordAdmin(string $token, int $idUsuario): array
    {
        $admin = $this->exigirAdmin($token);
        if ($admin !== null) {
            return [
                'ok' => false,
                'codigo' => $admin->codigo,
                'mensaje' => $admin->mensaje,
                'password_temporal' => '',
                'usuario' => ResultadoAuth::usuarioVacio(),
            ];
        }

        $fila = $this->repositorio->buscarPorId($idUsuario);
        if ($fila === null) {
            return [
                'ok' => false,
                'codigo' => 'datos_invalidos',
                'mensaje' => 'No se ha encontrado ese usuario.',
                'password_temporal' => '',
                'usuario' => ResultadoAuth::usuarioVacio(),
            ];
        }

        $nueva = $this->generarPasswordTemporal();
        $hash = password_hash($nueva, PASSWORD_BCRYPT);
        if ($hash === false) {
            return [
                'ok' => false,
                'codigo' => 'datos_invalidos',
                'mensaje' => 'No se ha podido generar la contraseña.',
                'password_temporal' => '',
                'usuario' => ResultadoAuth::usuarioVacio(),
            ];
        }

        $this->repositorio->actualizarPassword($idUsuario, $hash);

        return [
            'ok' => true,
            'codigo' => 'ok',
            'mensaje' => 'Contraseña nueva generada. Cópiala ahora: no se volverá a mostrar.',
            'password_temporal' => $nueva,
            'usuario' => $this->publico($fila),
        ];
    }

    /**
     * --------------------
     * token: Text --> listarHilos() --> ResultadoHilos
     * --------------------
     * @return array{ok: bool, codigo: string, mensaje: string, hilos: list<array<string, mixed>>}
     */
    public function listarHilos(string $token): array
    {
        $sesion = $this->comprobarSesion($token);
        if (!$sesion->ok) {
            return ['ok' => false, 'codigo' => $sesion->codigo, 'mensaje' => $sesion->mensaje, 'hilos' => []];
        }
        if ($this->comunicaciones === null) {
            return ['ok' => false, 'codigo' => 'datos_invalidos', 'mensaje' => 'Comunicaciones no disponibles.', 'hilos' => []];
        }
        $esAdmin = ($sesion->usuario['rol'] ?? '') === 'admin';
        $idYo = (int) $sesion->usuario['id_usuario'];
        try {
            $hilos = $esAdmin
                ? $this->comunicaciones->listarTodos($idYo)
                : $this->comunicaciones->listarParaUsuario($idYo);
        } catch (\Throwable) {
            return [
                'ok' => false,
                'codigo' => 'datos_invalidos',
                'mensaje' => 'Tablas de comunicaciones no disponibles. Ejecuta alter_comunicaciones.sql.',
                'hilos' => [],
            ];
        }

        return ['ok' => true, 'codigo' => 'ok', 'mensaje' => '', 'hilos' => $hilos];
    }

    /**
     * --------------------
     * token: Text, id_hilo: N --> obtenerHilo() --> ResultadoHilo
     * --------------------
     * @return array{ok: bool, codigo: string, mensaje: string, hilo: array<string, mixed>|null, mensajes: list<array<string, mixed>>}
     */
    public function obtenerHilo(string $token, int $idHilo): array
    {
        $vacio = ['ok' => false, 'codigo' => 'datos_invalidos', 'mensaje' => '', 'hilo' => null, 'mensajes' => []];
        $sesion = $this->comprobarSesion($token);
        if (!$sesion->ok) {
            return ['ok' => false, 'codigo' => $sesion->codigo, 'mensaje' => $sesion->mensaje, 'hilo' => null, 'mensajes' => []];
        }
        if ($this->comunicaciones === null || $idHilo < 1) {
            $vacio['mensaje'] = 'Hilo no encontrado.';

            return $vacio;
        }
        $hilo = $this->comunicaciones->buscarHilo($idHilo);
        if ($hilo === null || !$this->puedeVerHilo($sesion->usuario, $hilo)) {
            return ['ok' => false, 'codigo' => 'sin_permiso', 'mensaje' => 'No puedes ver esta comunicación.', 'hilo' => null, 'mensajes' => []];
        }

        return [
            'ok' => true,
            'codigo' => 'ok',
            'mensaje' => '',
            'hilo' => $hilo,
            'mensajes' => $this->comunicaciones->listarMensajes($idHilo),
        ];
    }

    /**
     * --------------------
     * token, asunto, cuerpo, alcance, id_usuario --> crearHilo() --> ResultadoHilo
     * --------------------
     * @return array{ok: bool, codigo: string, mensaje: string, hilo: array<string, mixed>|null, mensajes: list<array<string, mixed>>}
     */
    public function crearHilo(
        string $token,
        string $asunto,
        string $cuerpo,
        string $alcance = 'usuario',
        int $idUsuarioDestino = 0
    ): array {
        $fallo = ['ok' => false, 'codigo' => 'datos_invalidos', 'mensaje' => '', 'hilo' => null, 'mensajes' => []];
        $sesion = $this->comprobarSesion($token);
        if (!$sesion->ok) {
            return ['ok' => false, 'codigo' => $sesion->codigo, 'mensaje' => $sesion->mensaje, 'hilo' => null, 'mensajes' => []];
        }
        if ($this->comunicaciones === null) {
            $fallo['mensaje'] = 'Comunicaciones no disponibles.';

            return $fallo;
        }

        $asunto = trim($asunto);
        $cuerpo = trim($cuerpo);
        $alcance = strtolower(trim($alcance));
        $esAdmin = ($sesion->usuario['rol'] ?? '') === 'admin';
        $idYo = (int) $sesion->usuario['id_usuario'];

        if (mb_strlen($asunto) < 3 || mb_strlen($asunto) > 200) {
            $fallo['mensaje'] = 'El asunto debe tener entre 3 y 200 caracteres.';

            return $fallo;
        }
        if ($cuerpo === '' || mb_strlen($cuerpo) > 4000) {
            $fallo['mensaje'] = 'El mensaje debe tener entre 1 y 4000 caracteres.';

            return $fallo;
        }

        // Usuario: solo abre incidencias personales.
        // Admin: avisos a todos o a un usuario concreto (varias = varias llamadas).
        if ($esAdmin) {
            if ($alcance === 'todos') {
                $idUsuarioHilo = null;
            } elseif ($alcance === 'usuario') {
                if ($idUsuarioDestino < 1) {
                    $fallo['mensaje'] = 'Indica el usuario destinatario.';

                    return $fallo;
                }
                $destino = $this->repositorio->buscarPorId($idUsuarioDestino);
                if ($destino === null || empty($destino['activo']) || ($destino['rol'] ?? '') !== 'usuario') {
                    $fallo['mensaje'] = 'El usuario destinatario no es válido.';

                    return $fallo;
                }
                $idUsuarioHilo = $idUsuarioDestino;
            } else {
                return [
                    'ok' => false,
                    'codigo' => 'datos_invalidos',
                    'mensaje' => 'El alcance debe ser «usuario» o «todos».',
                    'hilo' => null,
                    'mensajes' => [],
                ];
            }
        } else {
            if ($alcance !== 'usuario') {
                return [
                    'ok' => false,
                    'codigo' => 'sin_permiso',
                    'mensaje' => 'Solo puedes abrir una incidencia personal.',
                    'hilo' => null,
                    'mensajes' => [],
                ];
            }
            $idUsuarioHilo = $idYo;
        }

        try {
            $idHilo = $this->comunicaciones->crearHilo($asunto, $alcance, $idUsuarioHilo, $idYo, $cuerpo);
            $hilo = $this->comunicaciones->buscarHilo($idHilo);
            $mensajes = $this->comunicaciones->listarMensajes($idHilo);
        } catch (\Throwable) {
            $fallo['mensaje'] = 'No se pudo guardar. Ejecuta alter_comunicaciones.sql en la base de datos.';

            return $fallo;
        }
        $this->avisarNuevaComunicacion($sesion->usuario, $hilo ?? [], $cuerpo, true);

        return [
            'ok' => true,
            'codigo' => 'ok',
            'mensaje' => $esAdmin ? 'Comunicación enviada.' : 'Incidencia creada.',
            'hilo' => $hilo,
            'mensajes' => $mensajes,
        ];
    }

    /**
     * --------------------
     * token, id_hilo, cuerpo --> responderHilo() --> ResultadoHilo
     * --------------------
     * @return array{ok: bool, codigo: string, mensaje: string, hilo: array<string, mixed>|null, mensajes: list<array<string, mixed>>}
     */
    public function responderHilo(string $token, int $idHilo, string $cuerpo): array
    {
        $fallo = ['ok' => false, 'codigo' => 'datos_invalidos', 'mensaje' => '', 'hilo' => null, 'mensajes' => []];
        $sesion = $this->comprobarSesion($token);
        if (!$sesion->ok) {
            return ['ok' => false, 'codigo' => $sesion->codigo, 'mensaje' => $sesion->mensaje, 'hilo' => null, 'mensajes' => []];
        }
        if ($this->comunicaciones === null || $idHilo < 1) {
            $fallo['mensaje'] = 'Hilo no encontrado.';

            return $fallo;
        }
        $hilo = $this->comunicaciones->buscarHilo($idHilo);
        if ($hilo === null || !$this->puedeVerHilo($sesion->usuario, $hilo)) {
            return ['ok' => false, 'codigo' => 'sin_permiso', 'mensaje' => 'No puedes responder esta comunicación.', 'hilo' => null, 'mensajes' => []];
        }
        if (
            ($sesion->usuario['rol'] ?? '') !== 'admin'
            && $this->comunicaciones->estaOcultoParaUsuario($idHilo, (int) $sesion->usuario['id_usuario'])
        ) {
            return ['ok' => false, 'codigo' => 'sin_permiso', 'mensaje' => 'Esta comunicación ya no está disponible.', 'hilo' => null, 'mensajes' => []];
        }
        if (($hilo['estado'] ?? '') !== 'abierto') {
            $fallo['mensaje'] = 'Esta comunicación está cerrada.';

            return $fallo;
        }
        $cuerpo = trim($cuerpo);
        if ($cuerpo === '' || mb_strlen($cuerpo) > 4000) {
            $fallo['mensaje'] = 'El mensaje debe tener entre 1 y 4000 caracteres.';

            return $fallo;
        }

        $this->comunicaciones->anadirMensaje($idHilo, (int) $sesion->usuario['id_usuario'], $cuerpo);
        $hilo = $this->comunicaciones->buscarHilo($idHilo);
        $mensajes = $this->comunicaciones->listarMensajes($idHilo);
        $this->avisarNuevaComunicacion($sesion->usuario, $hilo ?? [], $cuerpo, false);

        return [
            'ok' => true,
            'codigo' => 'ok',
            'mensaje' => 'Mensaje enviado.',
            'hilo' => $hilo,
            'mensajes' => $mensajes,
        ];
    }

    /**
     * --------------------
     * token, id_hilo --> borrarHilo() --> ResultadoAuth-like
     * Usuario y admin: solo la quitan de SU bandeja (COMUNICACION_OCULTA). No se borra de BD.
     * --------------------
     * @return array{ok: bool, codigo: string, mensaje: string}
     */
    public function borrarHilo(string $token, int $idHilo): array
    {
        $fallo = ['ok' => false, 'codigo' => 'datos_invalidos', 'mensaje' => ''];
        $sesion = $this->comprobarSesion($token);
        if (!$sesion->ok) {
            return ['ok' => false, 'codigo' => $sesion->codigo, 'mensaje' => $sesion->mensaje];
        }
        if ($this->comunicaciones === null || $idHilo < 1) {
            $fallo['mensaje'] = 'Comunicación no encontrada.';

            return $fallo;
        }
        $hilo = $this->comunicaciones->buscarHilo($idHilo);
        if ($hilo === null || !$this->puedeVerHilo($sesion->usuario, $hilo)) {
            return ['ok' => false, 'codigo' => 'sin_permiso', 'mensaje' => 'No puedes borrar esta comunicación.'];
        }

        $idYo = (int) $sesion->usuario['id_usuario'];

        try {
            if ($this->comunicaciones->estaOcultoParaUsuario($idHilo, $idYo)) {
                return ['ok' => true, 'codigo' => 'ok', 'mensaje' => 'Comunicación quitada de tu bandeja.'];
            }
            $this->comunicaciones->ocultarParaUsuario($idHilo, $idYo);

            return ['ok' => true, 'codigo' => 'ok', 'mensaje' => 'Comunicación quitada de tu bandeja.'];
        } catch (\Throwable) {
            $fallo['mensaje'] = 'No se pudo quitar de la bandeja. Ejecuta alter_comunicaciones_borrado.sql.';

            return $fallo;
        }
    }

    /**
     * @param array{id_usuario: int, nombre: string, apellidos: string, email: string, rol: string, foto: string} $autor
     * @param array<string, mixed> $hilo
     */
    /**
     * --------------------
     * token: Text --> listarNotificaciones() --> (ok, codigo, mensaje, notificaciones, sin_leer)
     * --------------------
     * H30: avisos activos del usuario de la sesión, los más recientes primero.
     */
    public function listarNotificaciones(string $token): array
    {
        $sesion = $this->comprobarSesion($token);
        if (!$sesion->ok || $this->notificaciones === null) {
            return [
                'ok' => false,
                'codigo' => $sesion->ok ? 'datos_invalidos' : $sesion->codigo,
                'mensaje' => $sesion->ok ? 'Notificaciones no disponibles.' : $sesion->mensaje,
                'notificaciones' => [],
                'sin_leer' => 0,
            ];
        }

        $idUsuario = (int) $sesion->usuario['id_usuario'];
        // H30: al consultar avisos se comprueba si el sensor sigue conectado.
        $this->actualizarAvisoSensor($idUsuario);

        return [
            'ok' => true,
            'codigo' => 'ok',
            'mensaje' => 'Notificaciones.',
            'notificaciones' => $this->notificaciones->listarActivas($idUsuario),
            'sin_leer' => $this->notificaciones->contarSinLeer($idUsuario),
        ];
    }

    /**
     * --------------------
     * token: Text, id_notificacion: N --> marcarNotificacionLeida() --> ResultadoAuth
     * --------------------
     */
    public function marcarNotificacionLeida(string $token, int $idNotificacion): ResultadoAuth
    {
        $sesion = $this->comprobarSesion($token);
        if (!$sesion->ok) {
            return ResultadoAuth::fallo($sesion->codigo, $sesion->mensaje);
        }
        if ($idNotificacion <= 0 || $this->notificaciones === null) {
            return ResultadoAuth::fallo('datos_invalidos', 'Notificación no válida.');
        }

        $this->notificaciones->marcarLeida($idNotificacion, (int) $sesion->usuario['id_usuario']);

        return ResultadoAuth::acierto('Notificación marcada como leída.', ResultadoAuth::usuarioVacio(), '');
    }

    /**
     * --------------------
     * token: Text --> borrarNotificaciones() --> ResultadoAuth
     * --------------------
     */
    public function borrarNotificaciones(string $token): ResultadoAuth
    {
        $sesion = $this->comprobarSesion($token);
        if (!$sesion->ok) {
            return ResultadoAuth::fallo($sesion->codigo, $sesion->mensaje);
        }
        if ($this->notificaciones === null) {
            return ResultadoAuth::fallo('datos_invalidos', 'Notificaciones no disponibles.');
        }

        $borradas = $this->notificaciones->borrarTodas((int) $sesion->usuario['id_usuario']);

        return ResultadoAuth::acierto(
            $borradas > 0 ? 'Notificaciones eliminadas.' : 'No había notificaciones que borrar.',
            ResultadoAuth::usuarioVacio(),
            ''
        );
    }

    /**
     * --------------------
     * token, asunto: Text, mensaje: Text --> crearIncidencia() --> ResultadoAuth
     * --------------------
     * H30: formulario de dudas/incidencias. Acuse al usuario y aviso a admins.
     */
    public function crearIncidencia(string $token, string $asunto, string $mensaje): ResultadoAuth
    {
        $sesion = $this->comprobarSesion($token);
        if (!$sesion->ok) {
            return ResultadoAuth::fallo($sesion->codigo, $sesion->mensaje);
        }
        if ($this->notificaciones === null) {
            return ResultadoAuth::fallo('datos_invalidos', 'Notificaciones no disponibles.');
        }

        $asunto = trim($asunto);
        $mensaje = trim($mensaje);
        if ($asunto === '' || mb_strlen($asunto) > 120) {
            return ResultadoAuth::fallo('datos_invalidos', 'El asunto es obligatorio (máx. 120).');
        }
        if ($mensaje === '' || mb_strlen($mensaje) > 500) {
            return ResultadoAuth::fallo('datos_invalidos', 'El mensaje es obligatorio (máx. 500).');
        }

        $this->notificaciones->crear(
            (int) $sesion->usuario['id_usuario'],
            'sistema',
            'Hemos recibido tu incidencia',
            'Gracias por avisar. Nuestro equipo revisará "' . $asunto . '" y te responderá lo antes posible.'
        );

        foreach ($this->repositorio->listarTodos() as $fila) {
            if (($fila['rol'] ?? '') !== 'admin' || empty($fila['activo'])) {
                continue;
            }
            $this->notificaciones->crear(
                (int) $fila['id_usuario'],
                'incidencia',
                'Incidencia: ' . $asunto,
                $mensaje . ' (de ' . $sesion->usuario['email'] . ')'
            );
        }

        return ResultadoAuth::acierto('Incidencia enviada al equipo de soporte.', ResultadoAuth::usuarioVacio(), '');
    }

    /**
     * Aviso admin (Comunicaciones): alcance todos, o hilo a un usuario
     * creado por el admin (no es una incidencia abierta por el portador).
     *
     * @param array{alcance?: string, id_usuario?: int|null, id_creador?: int} $hilo
     */
    private function esAvisoAdmin(array $hilo): bool
    {
        if (($hilo['alcance'] ?? '') === 'todos') {
            return true;
        }

        return ($hilo['alcance'] ?? '') === 'usuario'
            && (int) ($hilo['id_creador'] ?? 0) !== (int) ($hilo['id_usuario'] ?? 0);
    }

    /**
     * --------------------
     * autor, hilo, cuerpo --> crearAvisoApp() -->
     * --------------------
     *
     * Aviso en la tabla NOTIFICACION:
     * - Admin desde Comunicaciones → tipo «aviso» (solo bandeja Avisos).
     * - Admin responde una incidencia → tipo «mensaje» (abre Incidencias).
     * - Usuario escribe → aviso «mensaje» a admins.
     */
    private function crearAvisoApp(array $autor, array $hilo, string $cuerpo): void
    {
        if ($this->notificaciones === null) {
            return;
        }
        $idHilo = (int) ($hilo['id_hilo'] ?? 0);
        $asunto = (string) ($hilo['asunto'] ?? '');
        if ($idHilo < 1) {
            return;
        }
        $esAdmin = ($autor['rol'] ?? '') === 'admin';

        if ($esAdmin) {
            // Comunicaciones: aviso unidireccional; no se trata como respuesta de incidencia.
            if ($this->esAvisoAdmin($hilo)) {
                $titulo = 'Aviso: ' . $asunto;
                $texto = mb_substr($cuerpo, 0, 400);
                if (($hilo['alcance'] ?? '') === 'todos') {
                    foreach ($this->repositorio->listarTodos() as $u) {
                        if (!empty($u['activo']) && ($u['rol'] ?? '') === 'usuario') {
                            $this->notificaciones->crear(
                                (int) $u['id_usuario'],
                                'aviso',
                                $titulo,
                                $texto,
                                null
                            );
                        }
                    }

                    return;
                }
                $destino = (int) ($hilo['id_usuario'] ?? 0);
                if ($destino > 0) {
                    $this->notificaciones->crear($destino, 'aviso', $titulo, $texto, null);
                }

                return;
            }

            // Respuesta a una incidencia del usuario.
            $destino = (int) ($hilo['id_usuario'] ?? 0);
            if ($destino > 0) {
                $this->notificaciones->crear(
                    $destino,
                    'mensaje',
                    'Respuesta a tu incidencia',
                    'Hay una respuesta nueva en "' . $asunto . '".',
                    $idHilo
                );
            }

            return;
        }

        foreach ($this->repositorio->listarTodos() as $u) {
            if (!empty($u['activo']) && ($u['rol'] ?? '') === 'admin') {
                $this->notificaciones->crear(
                    (int) $u['id_usuario'],
                    'mensaje',
                    'Nueva incidencia: "' . $asunto . '"',
                    (string) ($autor['email'] ?? '') . ': ' . mb_substr($cuerpo, 0, 200),
                    $idHilo
                );
            }
        }
    }

    private function avisarNuevaComunicacion(array $autor, array $hilo, string $cuerpo, bool $esNuevoHilo): void
    {
        if ($hilo === []) {
            return;
        }
        // H31: aviso dentro de la app (el correo se mantiene aparte).
        $this->crearAvisoApp($autor, $hilo, $cuerpo);
        $extracto = mb_substr($cuerpo, 0, 200);
        $esAdmin = ($autor['rol'] ?? '') === 'admin';
        $base = rtrim($this->urlBase, '/');
        $esAviso = $esAdmin && $this->esAvisoAdmin($hilo);

        $asuntoMail = $esAviso
            ? 'QuéAire: aviso — ' . (string) ($hilo['asunto'] ?? '')
            : ($esNuevoHilo
                ? 'QuéAire: nueva comunicación — ' . (string) ($hilo['asunto'] ?? '')
                : 'QuéAire: nuevo mensaje — ' . (string) ($hilo['asunto'] ?? ''));

        if (!$esAdmin) {
            // Usuario escribe → correo a TODOS los admins activos.
            $enlaceAdmin = $base . '/admin.html#incidencias';
            $textoAdmins = "{$autor['nombre']} ha " . ($esNuevoHilo ? 'abierto' : 'respondido') .
                " una incidencia.\n\nAsunto: {$hilo['asunto']}\n\n{$extracto}\n\nAbrir panel: {$enlaceAdmin}\n";
            foreach ($this->repositorio->listarTodos() as $u) {
                if ($u['activo'] && $u['rol'] === 'admin' && $u['email'] !== '') {
                    $this->correo->enviar((string) $u['email'], $asuntoMail, $textoAdmins);
                }
            }

            // Acuse al propio usuario: confirmación de envío.
            $emailUsuario = trim((string) ($autor['email'] ?? ''));
            if ($emailUsuario !== '') {
                $enlaceUser = $base . '/comunicaciones.html';
                if ($esNuevoHilo) {
                    $asuntoUser = 'QuéAire: hemos recibido tu incidencia';
                    $textoUser =
                        "Hola {$autor['nombre']},\n\n" .
                        "Tu incidencia se ha enviado correctamente.\n\n" .
                        "Asunto: {$hilo['asunto']}\n\n" .
                        "La administración la atenderá lo antes posible. " .
                        "Te avisaremos por correo cuando haya una respuesta.\n\n" .
                        "Puedes consultar el estado aquí: {$enlaceUser}\n\n" .
                        "— Equipo QuéAire\n";
                } else {
                    $asuntoUser = 'QuéAire: mensaje enviado';
                    $textoUser =
                        "Hola {$autor['nombre']},\n\n" .
                        "Tu mensaje se ha enviado correctamente.\n\n" .
                        "Asunto: {$hilo['asunto']}\n\n" .
                        "Ver conversación: {$enlaceUser}\n\n" .
                        "— Equipo QuéAire\n";
                }
                $this->correo->enviar($emailUsuario, $asuntoUser, $textoUser);
            }

            return;
        }

        // Admin: aviso masivo/individual → solo bandeja Avisos (no Incidencias).
        if ($esAviso) {
            $enlace = $base . '/user.html';
            $texto =
                "Tienes un aviso de la administración.\n\n" .
                "Asunto: {$hilo['asunto']}\n\n{$extracto}\n\n" .
                "Ábrelo en Avisos dentro de la web o la app: {$enlace}\n";
            if (($hilo['alcance'] ?? '') === 'todos') {
                foreach ($this->repositorio->listarTodos() as $u) {
                    if ($u['activo'] && $u['rol'] === 'usuario' && $u['email'] !== '') {
                        $this->correo->enviar((string) $u['email'], $asuntoMail, $texto);
                    }
                }

                return;
            }
            $idDestino = (int) ($hilo['id_usuario'] ?? 0);
            if ($idDestino < 1) {
                return;
            }
            $dest = $this->repositorio->buscarPorId($idDestino);
            if ($dest === null || !$dest['activo'] || $dest['email'] === '') {
                return;
            }
            $this->correo->enviar((string) $dest['email'], $asuntoMail, $texto);

            return;
        }

        // Admin responde una incidencia → correo al usuario con enlace a Incidencias.
        $idDestino = (int) ($hilo['id_usuario'] ?? 0);
        if ($idDestino < 1) {
            return;
        }
        $dest = $this->repositorio->buscarPorId($idDestino);
        if ($dest === null || !$dest['activo'] || $dest['email'] === '') {
            return;
        }
        $enlace = $base . '/comunicaciones.html?hilo=' . (int) ($hilo['id_hilo'] ?? 0);
        $texto =
            "La administración ha respondido a tu incidencia.\n\n" .
            "Asunto: {$hilo['asunto']}\n\n{$extracto}\n\n" .
            "Ver respuesta: {$enlace}\n";
        $this->correo->enviar((string) $dest['email'], $asuntoMail, $texto);
    }

    /**
     * @param array{id_usuario: int, nombre: string, apellidos: string, email: string, rol: string, foto: string} $usuario
     * @param array{id_hilo: int, asunto: string, alcance: string, id_usuario: ?int, id_creador: int, estado: string, creado_en: string, actualizado_en: string, autor_nombre: string, ultimo_extracto: string} $hilo
     */
    private function puedeVerHilo(array $usuario, array $hilo): bool
    {
        $idYo = (int) $usuario['id_usuario'];
        try {
            if (
                $this->comunicaciones !== null
                && $this->comunicaciones->estaOcultoParaUsuario((int) $hilo['id_hilo'], $idYo)
            ) {
                return false;
            }
        } catch (\Throwable) {
            // Sin tabla COMUNICACION_OCULTA aún: no bloquea la lectura.
        }
        if (($usuario['rol'] ?? '') === 'admin') {
            return true;
        }
        // El portador solo ve sus incidencias (no avisos de Comunicaciones).
        return ($hilo['alcance'] ?? '') === 'usuario'
            && (int) ($hilo['id_usuario'] ?? 0) === $idYo
            && (int) ($hilo['id_creador'] ?? 0) === $idYo;
    }

    /** Cumple política: 8+, mayúscula, minúscula, número y signo. */
    private function generarPasswordTemporal(): string
    {

        $may = 'ABCDEFGHJKLMNPQRSTUVWXYZ';
        $min = 'abcdefghijkmnpqrstuvwxyz';
        $num = '23456789';
        $esp = '!@#$%&*';
        $chars = [
            $may[random_int(0, strlen($may) - 1)],
            $min[random_int(0, strlen($min) - 1)],
            $num[random_int(0, strlen($num) - 1)],
            $esp[random_int(0, strlen($esp) - 1)],
        ];
        $todos = $may . $min . $num . $esp;
        for ($i = 0; $i < 6; $i++) {
            $chars[] = $todos[random_int(0, strlen($todos) - 1)];
        }
        shuffle($chars);

        return implode('', $chars);
    }

    private function exigirAdmin(string $token): ?ResultadoAuth
    {
        $sesion = $this->comprobarSesion($token);
        if (!$sesion->ok) {
            return $sesion;
        }
        if (($sesion->usuario['rol'] ?? '') !== 'admin') {
            return ResultadoAuth::fallo('sin_permiso', 'Solo un administrador puede hacer esto.');
        }

        return null;
    }

    private function emailValido(string $email): bool
    {
        if (strlen($email) > 254 || preg_match('/\s/', $email) === 1) {
            return false;
        }

        return preg_match('/^[^@]+@[^@]+\.[^@]+$/', $email) === 1;
    }

    /**
     * Mínimo 8, mayúscula, minúscula, número y signo especial. Máximo 72 (bcrypt).
     */
    private function errorPassword(string $password): ?string
    {
        if ($password === '') {
            return 'La contraseña es obligatoria.';
        }
        if (strlen($password) < self::MIN_PASSWORD) {
            return 'La contraseña debe tener al menos 8 caracteres.';
        }
        if (strlen($password) > self::MAX_PASSWORD) {
            return 'La contraseña no puede superar 72 caracteres.';
        }
        if (preg_match('/[A-ZÁÉÍÓÚÜÑ]/u', $password) !== 1) {
            return 'La contraseña debe incluir al menos una mayúscula.';
        }
        if (preg_match('/[a-záéíóúüñ]/u', $password) !== 1) {
            return 'La contraseña debe incluir al menos una minúscula.';
        }
        if (preg_match('/[0-9]/', $password) !== 1) {
            return 'La contraseña debe incluir al menos un número.';
        }
        if (preg_match('/[^A-Za-zÁÉÍÓÚÜÑáéíóúüñ0-9]/u', $password) !== 1) {
            return 'La contraseña debe incluir al menos un signo especial.';
        }

        return null;
    }

    /**
     * @param array{id_usuario: int, nombre: string, apellidos: string, email: string, rol: string, foto_perfil?: string} $fila
     * @return array{id_usuario: int, nombre: string, apellidos: string, email: string, rol: string, foto: string}
     */
    private function publico(array $fila): array
    {
        $ruta = trim((string) ($fila['foto_perfil'] ?? ''));

        return [
            'id_usuario' => $fila['id_usuario'],
            'nombre' => $fila['nombre'],
            'apellidos' => $fila['apellidos'],
            'email' => $fila['email'],
            'rol' => $fila['rol'],
            'foto' => $ruta === '' ? '' : '/perfiles/' . basename($ruta),
        ];
    }

    /**
     * --------------------
     * token: Text --> estadoNodos() --> (ok, mensaje, nodos)
     * --------------------
     * Panel admin: listado real de nodos con tiempo sin comunicar.
     *
     * @return array{ok: bool, codigo: string, mensaje: string, nodos: list<array<string, mixed>>}
     */
    public function estadoNodos(string $token): array
    {
        $admin = $this->exigirAdmin($token);
        if ($admin !== null) {
            return [
                'ok' => false,
                'codigo' => $admin->codigo,
                'mensaje' => $admin->mensaje,
                'nodos' => [],
            ];
        }

        $ahora = time();
        $filas = [];
        foreach ($this->repositorioMediciones()->listarEstadoNodos() as $nodo) {
            $segundos = $this->segundosSinComunicar($nodo['ultima_comunicacion'] ?? null, $ahora);
            $estadoBd = strtolower((string) ($nodo['estado'] ?? ''));
            $enLinea = $segundos !== null && $segundos <= 3600 && $estadoBd === 'activo';
            if ($estadoBd === 'mantenimiento') {
                $estadoUi = 'mantenimiento';
            } elseif ($enLinea) {
                $estadoUi = 'activo';
            } else {
                $estadoUi = 'inactivo';
            }

            $lat = $nodo['latitud'] ?? null;
            $lon = $nodo['longitud'] ?? null;
            $ubicacion = ($lat !== null && $lon !== null)
                ? number_format((float) $lat, 4, '.', '') . ', ' . number_format((float) $lon, 4, '.', '')
                : 'Sin ubicación';

            $filas[] = [
                'id_nodo' => (int) $nodo['id_nodo'],
                'uuid' => (string) ($nodo['uuid'] ?? ''),
                'major' => (int) ($nodo['major'] ?? 0),
                'id_contaminante' => (int) ($nodo['id_contaminante'] ?? 0),
                'id_usuario' => $nodo['id_usuario'] === null ? null : (int) $nodo['id_usuario'],
                'activo' => (bool) ($nodo['activo'] ?? false),
                'estado_bd' => $estadoBd,
                'nombre' => (string) $nodo['nombre'],
                'ubicacion' => $ubicacion,
                'portador' => (string) ($nodo['portador'] ?? ''),
                'tiene_portador' => trim((string) ($nodo['portador'] ?? '')) !== ''
                    && strcasecmp(trim((string) ($nodo['portador'] ?? '')), 'Sin portador') !== 0,
                'ultima_comunicacion' => $nodo['ultima_comunicacion'] ?? null,
                'segundos_sin_comunicar' => $segundos,
                'tiempo_sin_comunicar' => $this->textoTiempoSinComunicar($segundos),
                'alerta' => $segundos === null || $segundos >= 86400,
                'estado' => $estadoUi,
            ];
        }

        // Orden por defecto: activos primero; luego más tiempo sin comunicar; luego id.
        usort(
            $filas,
            static function (array $a, array $b): int {
                $aActivo = $a['estado'] === 'activo' ? 1 : 0;
                $bActivo = $b['estado'] === 'activo' ? 1 : 0;
                if ($aActivo !== $bActivo) {
                    return $bActivo <=> $aActivo;
                }
                $sa = $a['segundos_sin_comunicar'];
                $sb = $b['segundos_sin_comunicar'];
                if ($sa === null && $sb === null) {
                    return $a['id_nodo'] <=> $b['id_nodo'];
                }
                if ($sa === null) {
                    return 1;
                }
                if ($sb === null) {
                    return -1;
                }
                if ($sa === $sb) {
                    return $a['id_nodo'] <=> $b['id_nodo'];
                }

                return $sb <=> $sa;
            }
        );

        return [
            'ok' => true,
            'codigo' => 'ok',
            'mensaje' => $filas === []
                ? 'No hay nodos registrados.'
                : 'Estado de los nodos cargado.',
            'nodos' => $filas,
        ];
    }

    /**
     * --------------------
     * token: Text, id_usuario: N? --> miSensor() --> (ok, mensaje, sensor)
     * --------------------
     * H18. Un admin puede consultar el sensor de otro usuario con id_usuario.
     *
     * @return array{ok: bool, codigo: string, mensaje: string, sensor: array<string, mixed>|null}
     */
    public function miSensor(string $token, ?int $idUsuarioObjetivo = null): array
    {
        $objetivo = $this->resolverUsuarioRecorridos($token, $idUsuarioObjetivo);
        if (!$objetivo['ok']) {
            return [
                'ok' => false,
                'codigo' => $objetivo['codigo'],
                'mensaje' => $objetivo['mensaje'],
                'sensor' => null,
            ];
        }

        $repo = $this->repositorioMediciones();
        $nodo = $repo->sensorDelUsuario($objetivo['id_usuario']);
        if ($nodo === null) {
            $sesion = $this->comprobarSesion($token);
            $esOtro = $idUsuarioObjetivo !== null
                && $idUsuarioObjetivo > 0
                && $idUsuarioObjetivo !== (int) ($sesion->usuario['id_usuario'] ?? 0);

            return [
                'ok' => true,
                'codigo' => 'ok',
                'mensaje' => $esOtro
                    ? 'Este usuario no tiene ningún sensor vinculado.'
                    : 'No tienes ningún sensor vinculado.',
                'sensor' => null,
            ];
        }

        $ultima = $repo->ultimaMedicion((int) $nodo['id_nodo']);
        $enchufado = $this->sensorEnchufado(
            (string) ($nodo['estado'] ?? ''),
            $nodo['ultima_comunicacion'] ?? null
        );

        // H30: aviso de desconexión solo para el propio portador (no cuando
        // un administrador consulta el sensor de otra persona).
        $sesion = $this->comprobarSesion($token);
        if ($sesion->ok && (int) ($sesion->usuario['id_usuario'] ?? 0) === (int) $objetivo['id_usuario']) {
            $this->avisarEstadoSensor(
                (int) $objetivo['id_usuario'],
                $nodo,
                $enchufado,
                $nodo['ultima_comunicacion'] ?? null
            );
        }

        $ultimaMedicion = null;
        if ($ultima !== null) {
            $ultimaMedicion = [
                'valor' => $ultima['valor'],
                'unidad' => $nodo['unidad'],
                'contaminante' => $nodo['contaminante'],
                'fecha_hora' => $ultima['fecha_hora'],
                'categoria' => $ultima['categoria'],
                'color' => $ultima['color'],
            ];
        }

        return [
            'ok' => true,
            'codigo' => 'ok',
            'mensaje' => $enchufado
                ? 'Sensor consultado correctamente.'
                : 'El sensor no está enviando datos.',
            'sensor' => [
                'id_nodo' => (int) $nodo['id_nodo'],
                'uuid' => (string) ($nodo['uuid'] ?? ''),
                'major' => (int) ($nodo['major'] ?? 0),
                'nombre' => (string) $nodo['nombre'],
                'vinculado' => true,
                'enchufado' => $enchufado,
                'ultima_medicion' => $ultimaMedicion,
            ],
        ];
    }

    /**
     * --------------------
     * token, uuid: Text, major: N --> vincularSensor() --> (ok, codigo, mensaje, sensor)
     * --------------------
     * H19: vincula el beacon escaneado por BLE a la cuenta si está libre.
     *
     * @return array{ok: bool, codigo: string, mensaje: string, sensor: array<string, mixed>|null}
     */
    public function vincularSensor(string $token, string $uuid, int $major): array
    {
        $sesion = $this->comprobarSesion($token);
        if (!$sesion->ok) {
            return $this->resultadoSensor(false, $sesion->codigo, $sesion->mensaje, null);
        }
        if ($this->mediciones === null) {
            return $this->resultadoSensor(false, 'datos_invalidos', 'Sensores no disponibles.', null);
        }

        $uuid = strtolower(trim($uuid));
        if (preg_match('/^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/', $uuid) !== 1) {
            return $this->resultadoSensor(false, 'datos_invalidos', 'El identificador del sensor no es válido.', null);
        }
        if ($major < 1 || $major > 65535) {
            return $this->resultadoSensor(false, 'datos_invalidos', 'El número de sensor (major) no es válido.', null);
        }

        $nodo = $this->mediciones->buscarNodoPorIdentidad($uuid, $major);
        if ($nodo === null) {
            return $this->resultadoSensor(
                false,
                'no_encontrado',
                'No reconocemos ese sensor. Comprueba que sea un nodo QuéAire y que esté encendido.',
                null
            );
        }
        if (!(bool) ($nodo['activo'] ?? false)) {
            return $this->resultadoSensor(false, 'datos_invalidos', 'Ese sensor está inactivo.', null);
        }

        $idYo = (int) $sesion->usuario['id_usuario'];
        $propietario = $nodo['id_usuario'] === null ? 0 : (int) $nodo['id_usuario'];
        if ($propietario === $idYo) {
            return $this->resultadoSensor(
                true,
                'ok',
                'Este sensor ya está vinculado a tu cuenta.',
                $this->sensorDesdeNodo($nodo)
            );
        }
        if ($propietario > 0) {
            return $this->resultadoSensor(
                false,
                'conflicto',
                'Ese sensor ya está vinculado a otra cuenta.',
                null
            );
        }

        if (!$this->mediciones->asignarSensor((int) $nodo['id_nodo'], $idYo)) {
            return $this->resultadoSensor(
                false,
                'datos_invalidos',
                'No se ha podido vincular el sensor. Inténtalo de nuevo.',
                null
            );
        }

        return $this->resultadoSensor(
            true,
            'ok',
            'Sensor vinculado correctamente.',
            $this->sensorDesdeNodo($nodo)
        );
    }

    /**
     * --------------------
     * token, id_nodo: N? --> desvincularSensor() --> (ok, codigo, mensaje, sensor)
     * --------------------
     * H19: libera el sensor del usuario para poder vincular otro.
     *
     * @return array{ok: bool, codigo: string, mensaje: string, sensor: array<string, mixed>|null}
     */
    public function desvincularSensor(string $token, ?int $idNodo = null): array
    {
        $sesion = $this->comprobarSesion($token);
        if (!$sesion->ok) {
            return $this->resultadoSensor(false, $sesion->codigo, $sesion->mensaje, null);
        }
        if ($this->mediciones === null) {
            return $this->resultadoSensor(false, 'datos_invalidos', 'Sensores no disponibles.', null);
        }

        $idYo = (int) $sesion->usuario['id_usuario'];
        if ($idNodo === null) {
            $sensor = $this->mediciones->sensorDelUsuario($idYo);
            if ($sensor === null) {
                return $this->resultadoSensor(false, 'no_encontrado', 'No tienes ningún sensor vinculado.', null);
            }
            $idNodo = (int) $sensor['id_nodo'];
        }

        if (!$this->mediciones->desasignarSensor($idNodo, $idYo)) {
            return $this->resultadoSensor(
                false,
                'no_encontrado',
                'Ese sensor no está vinculado a tu cuenta.',
                null
            );
        }

        if ($this->notificaciones !== null) {
            try {
                $this->notificaciones->resolverAvisosSensor($idYo, $idNodo);
            } catch (\Throwable) {
                // Sin tabla/columna de referencia: no impide desvincular.
            }
        }

        return $this->resultadoSensor(true, 'ok', 'Sensor desvinculado.', null);
    }

    /**
     * --------------------
     * token, datos --> crearNodoAdmin() --> ResultadoAuth
     * --------------------
     * H27: alta de sensores desde el panel de administración.
     */
    public function crearNodoAdmin(string $token, array $datos): ResultadoAuth
    {
        $fallo = $this->exigirAdmin($token);
        if ($fallo !== null) {
            return $fallo;
        }
        if ($this->mediciones === null) {
            return ResultadoAuth::fallo('datos_invalidos', 'Sensores no disponibles.');
        }

        $error = $this->validarNodoAdmin($datos, true);
        if ($error !== null) {
            return ResultadoAuth::fallo('datos_invalidos', $error);
        }

        $normal = $this->normalizarNodoAdmin($datos);
        try {
            $this->mediciones->crearNodo(
                (string) $normal['uuid'],
                (int) $normal['major'],
                (string) $normal['nombre'],
                (int) $normal['id_contaminante'],
                $normal['id_usuario'],
                (string) $normal['estado'],
                (bool) $normal['activo']
            );
        } catch (\Throwable $e) {
            return ResultadoAuth::fallo('datos_invalidos', 'No se ha podido crear el sensor: ' . $e->getMessage());
        }

        return ResultadoAuth::acierto('Sensor creado correctamente.', ResultadoAuth::usuarioVacio(), '');
    }

    /**
     * --------------------
     * token, id, datos --> actualizarNodoAdmin() --> ResultadoAuth
     * --------------------
     * H27: edición de nombre, contaminante, portador, estado y actividad.
     */
    public function actualizarNodoAdmin(string $token, int $idNodo, array $datos): ResultadoAuth
    {
        $fallo = $this->exigirAdmin($token);
        if ($fallo !== null) {
            return $fallo;
        }
        if ($this->mediciones === null || $idNodo < 1) {
            return ResultadoAuth::fallo('datos_invalidos', 'Sensor no válido.');
        }
        if ($this->mediciones->buscarNodoAdmin($idNodo) === null) {
            return ResultadoAuth::fallo('no_encontrado', 'El sensor no existe.');
        }

        $error = $this->validarNodoAdmin($datos, false);
        if ($error !== null) {
            return ResultadoAuth::fallo('datos_invalidos', $error);
        }

        $normal = $this->normalizarNodoAdmin($datos);
        try {
            $this->mediciones->actualizarNodo(
                $idNodo,
                (string) $normal['nombre'],
                (int) $normal['id_contaminante'],
                $normal['id_usuario'],
                (string) $normal['estado'],
                (bool) $normal['activo']
            );
        } catch (\Throwable $e) {
            return ResultadoAuth::fallo('datos_invalidos', 'No se ha podido guardar el sensor: ' . $e->getMessage());
        }

        return ResultadoAuth::acierto('Sensor actualizado correctamente.', ResultadoAuth::usuarioVacio(), '');
    }

    /**
     * --------------------
     * token, id --> desactivarNodoAdmin() --> ResultadoAuth
     * --------------------
     * H27: baja lógica del sensor para conservar sus mediciones.
     */
    public function desactivarNodoAdmin(string $token, int $idNodo): ResultadoAuth
    {
        $fallo = $this->exigirAdmin($token);
        if ($fallo !== null) {
            return $fallo;
        }
        if ($this->mediciones === null || $idNodo < 1) {
            return ResultadoAuth::fallo('datos_invalidos', 'Sensor no válido.');
        }
        $nodo = $this->mediciones->buscarNodoAdmin($idNodo);
        if ($nodo === null) {
            return ResultadoAuth::fallo('no_encontrado', 'El sensor no existe.');
        }
        if (!(bool) $nodo['activo']) {
            return ResultadoAuth::acierto('El sensor ya estaba desactivado.', ResultadoAuth::usuarioVacio(), '');
        }

        $this->mediciones->desactivarNodo($idNodo);

        return ResultadoAuth::acierto('Sensor desactivado correctamente.', ResultadoAuth::usuarioVacio(), '');
    }

    /**
     * --------------------
     * token --> contaminantesAdmin() --> (ok, codigo, mensaje, contaminantes)
     * --------------------
     */
    public function contaminantesAdmin(string $token): array
    {
        $fallo = $this->exigirAdmin($token);
        if ($fallo !== null || $this->mediciones === null) {
            return [
                'ok' => false,
                'codigo' => $fallo?->codigo ?? 'datos_invalidos',
                'mensaje' => $fallo?->mensaje ?? 'Sensores no disponibles.',
                'contaminantes' => [],
            ];
        }

        return [
            'ok' => true,
            'codigo' => 'ok',
            'mensaje' => 'Contaminantes.',
            'contaminantes' => $this->mediciones->listarContaminantes(),
        ];
    }

    /**
     * --------------------
     * token, id_medicion --> eliminarMedicionAdmin() --> ResultadoAuth
     * --------------------
     * H27: borra una medición errónea desde los informes.
     */
    public function eliminarMedicionAdmin(string $token, int $idMedicion): ResultadoAuth
    {
        $fallo = $this->exigirAdmin($token);
        if ($fallo !== null) {
            return $fallo;
        }
        if ($this->mediciones === null || $idMedicion < 1) {
            return ResultadoAuth::fallo('datos_invalidos', 'Medición no válida.');
        }
        if (!$this->mediciones->eliminarMedicion($idMedicion)) {
            return ResultadoAuth::fallo('no_encontrado', 'La medición no existe.');
        }

        return ResultadoAuth::acierto('Medición eliminada correctamente.', ResultadoAuth::usuarioVacio(), '');
    }

    /**
     * @param array<string, mixed> $datos
     */
    private function validarNodoAdmin(array $datos, bool $identidad): ?string
    {
        $nombre = trim((string) ($datos['nombre'] ?? ''));
        if ($nombre === '' || mb_strlen($nombre) > 100) {
            return 'El nombre es obligatorio (máx. 100 caracteres).';
        }

        $contaminantes = $this->mediciones?->listarContaminantes() ?? [];
        $ids = array_map(static fn (array $c): int => (int) $c['id_contaminante'], $contaminantes);
        if (!in_array((int) ($datos['id_contaminante'] ?? 0), $ids, true)) {
            return 'Selecciona un contaminante válido.';
        }

        $estado = strtolower(trim((string) ($datos['estado'] ?? 'activo')));
        if (!in_array($estado, ['activo', 'inactivo', 'mantenimiento'], true)) {
            return 'El estado del sensor no es válido.';
        }

        $idUsuario = (int) ($datos['id_usuario'] ?? 0);
        if ($idUsuario > 0 && $this->repositorio->buscarPorId($idUsuario) === null) {
            return 'El usuario indicado no existe.';
        }

        if ($identidad) {
            $uuid = strtolower(trim((string) ($datos['uuid'] ?? '')));
            if (preg_match('/^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/', $uuid) !== 1) {
                return 'El UUID del sensor no es válido.';
            }
            $major = (int) ($datos['major'] ?? 0);
            if ($major < 1 || $major > 65535) {
                return 'El major debe estar entre 1 y 65535.';
            }
        }

        return null;
    }

    /**
     * @param array<string, mixed> $datos
     * @return array<string, mixed>
     */
    private function normalizarNodoAdmin(array $datos): array
    {
        $idUsuario = (int) ($datos['id_usuario'] ?? 0);

        return [
            'uuid' => strtolower(trim((string) ($datos['uuid'] ?? ''))),
            'major' => (int) ($datos['major'] ?? 0),
            'nombre' => trim((string) ($datos['nombre'] ?? '')),
            'id_contaminante' => (int) ($datos['id_contaminante'] ?? 0),
            'id_usuario' => $idUsuario > 0 ? $idUsuario : null,
            'estado' => strtolower(trim((string) ($datos['estado'] ?? 'activo'))),
            'activo' => filter_var($datos['activo'] ?? true, FILTER_VALIDATE_BOOLEAN),
        ];
    }

    /**
     * --------------------
     * token, uuid, major, minor, fecha, lat, lon --> registrarMedicion() -->
     * (ok, codigo, mensaje, medicion)
     * --------------------
     * H2/H5: ingesta de una medición BLE del sensor vinculado al portador.
     *
     * @return array{ok: bool, codigo: string, mensaje: string, medicion: array<string, mixed>|null}
     */
    public function registrarMedicion(
        string $token,
        string $uuid,
        int $major,
        int $minor,
        string $fechaHora,
        float $latitud,
        float $longitud
    ): array {
        $sesion = $this->comprobarSesion($token);
        if (!$sesion->ok) {
            return $this->resultadoMedicion(false, $sesion->codigo, $sesion->mensaje, null);
        }
        if ($this->mediciones === null) {
            return $this->resultadoMedicion(false, 'datos_invalidos', 'Mediciones no disponibles.', null);
        }

        $uuid = strtolower(trim($uuid));
        if (preg_match('/^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/', $uuid) !== 1) {
            return $this->resultadoMedicion(false, 'datos_invalidos', 'El UUID del sensor no es válido.', null);
        }
        if ($major < 1 || $major > 65535) {
            return $this->resultadoMedicion(false, 'datos_invalidos', 'El major del sensor no es válido.', null);
        }
        if ($minor < 0 || $minor > 65535) {
            return $this->resultadoMedicion(false, 'datos_invalidos', 'El valor del beacon no es válido.', null);
        }
        if (!$this->coordenadaGpsValida($latitud, $longitud)) {
            return $this->resultadoMedicion(false, 'datos_invalidos', 'La ubicación de la medición no es válida.', null);
        }
        $fecha = $this->normalizarFechaHoraMedicion($fechaHora);
        if ($fecha === null) {
            return $this->resultadoMedicion(false, 'datos_invalidos', 'La fecha de la medición no es válida.', null);
        }

        $nodo = $this->mediciones->buscarNodoPorIdentidad($uuid, $major);
        if ($nodo === null) {
            return $this->resultadoMedicion(
                false,
                'no_encontrado',
                'Ese sensor no está registrado.',
                null
            );
        }
        if (!(bool) ($nodo['activo'] ?? false)) {
            return $this->resultadoMedicion(false, 'datos_invalidos', 'El sensor está inactivo.', null);
        }
        $idYo = (int) $sesion->usuario['id_usuario'];
        if ((int) ($nodo['id_usuario'] ?? 0) !== $idYo) {
            return $this->resultadoMedicion(false, 'sin_permiso', 'Ese sensor no está vinculado a tu cuenta.', null);
        }

        $idNodo = (int) $nodo['id_nodo'];
        $idContaminante = (int) $nodo['id_contaminante'];
        $valor = $this->valorDesdeMinor($minor, (string) $nodo['unidad']);

        // H4: EMA para reducir la variabilidad; el valor bruto se conserva.
        $anterior = $this->mediciones->ultimaCalibrada($idNodo, $idContaminante);
        $calibrado = $anterior === null
            ? $valor
            : round(self::EMA_ALPHA * $valor + (1.0 - self::EMA_ALPHA) * $anterior, 3);

        $existente = $this->mediciones->buscarMedicionIdPorClave($idNodo, $idContaminante, $fecha);
        if ($existente !== null) {
            $this->mediciones->actualizarUltimaComunicacion($idNodo, $fecha);
            return $this->resultadoMedicion(true, 'ok', 'Medición ya registrada.', [
                'id_medicion' => $existente,
                'id_nodo' => $idNodo,
                'valor' => $calibrado,
                'valor_bruto' => $valor,
                'unidad' => (string) $nodo['unidad'],
                'fecha_hora' => $fecha,
            ]);
        }

        $idMedicion = $this->mediciones->insertarMedicion(
            $idNodo,
            $idContaminante,
            $valor,
            $calibrado,
            $minor,
            $fecha,
            $latitud,
            $longitud
        );
        $this->mediciones->actualizarUltimaComunicacion($idNodo, $fecha);

        return $this->resultadoMedicion(true, 'ok', 'Medición registrada.', [
            'id_medicion' => $idMedicion,
            'id_nodo' => $idNodo,
            'valor' => $calibrado,
            'valor_bruto' => $valor,
            'unidad' => (string) $nodo['unidad'],
            'fecha_hora' => $fecha,
        ]);
    }

    /**
     * @param array<string, mixed>|null $medicion
     * @return array{ok: bool, codigo: string, mensaje: string, medicion: array<string, mixed>|null}
     */
    private function resultadoMedicion(bool $ok, string $codigo, string $mensaje, ?array $medicion): array
    {
        return [
            'ok' => $ok,
            'codigo' => $codigo,
            'mensaje' => $mensaje,
            'medicion' => $medicion,
        ];
    }

    /**
     * El firmware emite minor = O3(ppm) * 100. Se convierte a la unidad del
     * contaminante del nodo (O3 del proyecto está en ppb).
     */
    private function valorDesdeMinor(int $minor, string $unidad): float
    {
        $u = strtolower(trim($unidad));
        if (str_contains($u, 'ppb')) {
            return round($minor * 10.0, 3);
        }
        if (str_contains($u, 'µg') || str_contains($u, 'ug')) {
            return round($minor * 19.6, 3);
        }

        return round($minor / 100.0, 3);
    }

    private function normalizarFechaHoraMedicion(string $fechaHora): ?string
    {
        $texto = trim($fechaHora);
        if ($texto === '') {
            return gmdate('Y-m-d H:i:s');
        }
        $texto = str_replace('T', ' ', $texto);
        $texto = rtrim($texto, 'Zz');
        $texto = substr($texto, 0, 19);
        $marca = strtotime($texto . ' UTC');
        if ($marca === false) {
            return null;
        }
        $ahora = time();
        if ($marca > $ahora + 600 || $marca < $ahora - 7 * 86400) {
            $marca = $ahora;
        }

        return gmdate('Y-m-d H:i:s', $marca);
    }

    /**
     * @param array<string, mixed> $nodo
     * @return array<string, mixed>
     */
    private function sensorDesdeNodo(array $nodo): array
    {
        return [
            'id_nodo' => (int) ($nodo['id_nodo'] ?? 0),
            'nombre' => (string) ($nodo['nombre'] ?? ''),
            'vinculado' => true,
            'enchufado' => $this->sensorEnchufado(
                (string) ($nodo['estado'] ?? ''),
                $nodo['ultima_comunicacion'] ?? null
            ),
            'ultima_medicion' => null,
        ];
    }

    /**
     * @param array<string, mixed>|null $sensor
     * @return array{ok: bool, codigo: string, mensaje: string, sensor: array<string, mixed>|null}
     */
    private function resultadoSensor(bool $ok, string $codigo, string $mensaje, ?array $sensor): array
    {
        return [
            'ok' => $ok,
            'codigo' => $codigo,
            'mensaje' => $mensaje,
            'sensor' => $sensor,
        ];
    }

    /**
     * --------------------
     * token, lat, lon, radio_km, desde, hasta --> informeZona() --> (ok, filtros, resumen, mediciones)
     * --------------------
     * Solo admin. Devuelve mediciones dentro del radio y rango de fechas.
     *
     * @return array{ok: bool, codigo: string, mensaje: string, filtros: array<string,mixed>|null, resumen: array<string,mixed>|null, mediciones: list<array<string,mixed>>}
     */
    public function informeZona(string $token, float $latitud, float $longitud, float $radioKm, ?string $desde = null, ?string $hasta = null): array
    {
        $admin = $this->exigirAdmin($token);
        if ($admin !== null) {
            return ['ok' => false, 'codigo' => $admin->codigo, 'mensaje' => $admin->mensaje, 'filtros' => null, 'resumen' => null, 'mediciones' => []];
        }
        if ($latitud < -90 || $latitud > 90 || $longitud < -180 || $longitud > 180) {
            return ['ok' => false, 'codigo' => 'datos_invalidos', 'mensaje' => 'La ubicaci?n seleccionada no es v?lida.', 'filtros' => null, 'resumen' => null, 'mediciones' => []];
        }
        if ($radioKm < 0.1 || $radioKm > 50) {
            return ['ok' => false, 'codigo' => 'datos_invalidos', 'mensaje' => 'El radio debe estar entre 0,1 y 50 km.', 'filtros' => null, 'resumen' => null, 'mediciones' => []];
        }
        $desdeNorm = $this->normalizarFechaFiltro($desde, false);
        $hastaNorm = $this->normalizarFechaFiltro($hasta, true);
        if (($desde !== null && trim($desde) !== '' && $desdeNorm === null) || ($hasta !== null && trim($hasta) !== '' && $hastaNorm === null)) {
            return ['ok' => false, 'codigo' => 'datos_invalidos', 'mensaje' => 'Las fechas deben tener formato AAAA-MM-DD o AAAA-MM-DDTHH:MM.', 'filtros' => null, 'resumen' => null, 'mediciones' => []];
        }
        // No permitir filtros en el futuro (mismo reloj local que el datepicker del admin).
        $ahora = (new \DateTimeImmutable('now', new \DateTimeZone('Europe/Madrid')))->format('Y-m-d H:i:s');
        if ($desdeNorm !== null && $desdeNorm > $ahora) {
            return ['ok' => false, 'codigo' => 'datos_invalidos', 'mensaje' => 'La fecha inicial no puede ser posterior a ahora.', 'filtros' => null, 'resumen' => null, 'mediciones' => []];
        }
        if ($hastaNorm === null || $hastaNorm > $ahora) {
            $hastaNorm = $ahora;
        }
        if ($desdeNorm !== null && $desdeNorm > $hastaNorm) {
            return ['ok' => false, 'codigo' => 'datos_invalidos', 'mensaje' => 'La fecha inicial no puede ser posterior a la final.', 'filtros' => null, 'resumen' => null, 'mediciones' => []];
        }

        try {
            $mediciones = $this->repositorioMediciones()->medicionesInforme($latitud, $longitud, $radioKm, $desdeNorm, $hastaNorm, 5000);
        } catch (\Throwable $e) {
            return [
                'ok' => false,
                'codigo' => 'error_consulta',
                'mensaje' => 'Error al consultar mediciones: ' . $e->getMessage(),
                'filtros' => null,
                'resumen' => null,
                'mediciones' => [],
            ];
        }
        $valores = array_map(static fn (array $m): float => (float) $m['valor'], $mediciones);
        $total = count($mediciones);
        $nodos = [];
        $usuarios = [];
        foreach ($mediciones as $m) {
            $nodos[(int) $m['id_nodo']] = true;
            if (($m['id_usuario'] ?? null) !== null) {
                $usuarios[(int) $m['id_usuario']] = true;
            }
        }

        return [
            'ok' => true,
            'codigo' => 'ok',
            'mensaje' => $total === 0
                ? 'No hay mediciones de ningún sensor en esa zona y periodo.'
                : 'Informe generado con mediciones de todos los sensores de la zona.',
            'filtros' => [
                'latitud' => $latitud,
                'longitud' => $longitud,
                'radio_km' => $radioKm,
                'desde' => $desdeNorm,
                'hasta' => $hastaNorm,
            ],
            'resumen' => [
                'total' => $total,
                'sensores' => count($nodos),
                'usuarios' => count($usuarios),
                'valor_medio' => $total === 0 ? null : round(array_sum($valores) / $total, 2),
                'valor_min' => $total === 0 ? null : min($valores),
                'valor_max' => $total === 0 ? null : max($valores),
            ],
            'mediciones' => $mediciones,
        ];
    }

    /**
     * --------------------
     * fecha: Text, finDia: B --> normalizarFechaFiltro() --> Text|null
     * --------------------
     * Acepta AAAA-MM-DD o AAAA-MM-DDTHH:MM (hora local del filtro).
     */
    private function normalizarFechaFiltro(?string $fecha, bool $finDia): ?string
    {
        if ($fecha === null) {
            return null;
        }
        $fecha = trim($fecha);
        if ($fecha === '') {
            return null;
        }

        // Fecha + hora (datetime-local, con o sin segundos)
        $dt = \DateTimeImmutable::createFromFormat('Y-m-d\TH:i', $fecha, new \DateTimeZone('UTC'));
        if ($dt !== false && $dt->format('Y-m-d\TH:i') === $fecha) {
            return $dt->format('Y-m-d H:i:s');
        }
        $dt = \DateTimeImmutable::createFromFormat('Y-m-d\TH:i:s', $fecha, new \DateTimeZone('UTC'));
        if ($dt !== false && $dt->format('Y-m-d\TH:i:s') === $fecha) {
            return $dt->format('Y-m-d H:i:s');
        }
        $dt = \DateTimeImmutable::createFromFormat('Y-m-d H:i:s', $fecha, new \DateTimeZone('UTC'));
        if ($dt !== false && $dt->format('Y-m-d H:i:s') === $fecha) {
            return $dt->format('Y-m-d H:i:s');
        }

        // Solo fecha
        $dt = \DateTimeImmutable::createFromFormat('Y-m-d', $fecha, new \DateTimeZone('UTC'));
        $errores = \DateTimeImmutable::getLastErrors();
        if ($dt === false || $dt->format('Y-m-d') !== $fecha) {
            return null;
        }
        if (is_array($errores) && (($errores['warning_count'] ?? 0) > 0 || ($errores['error_count'] ?? 0) > 0)) {
            return null;
        }

        return $fecha . ($finDia ? ' 23:59:59' : ' 00:00:00');
    }

    /**
     * --------------------
     * filtros: * --> puntos() --> (ok: B, codigo: Text, mensaje: Text, puntos: *)
     * --------------------
     *
     * @param array<string, string> $filtros
     * @return array{ok: bool, codigo: string, mensaje: string, puntos: list<array<string, mixed>>}
     */
    public function puntos(array $filtros = []): array
    {
        $repo = $this->repositorioMediciones();
        $puntos = $repo->puntosMapa();
        foreach ($puntos as &$punto) {
            $punto['origen'] = 'portador';
        }
        unset($punto);
        $puntos = array_merge($puntos, $repo->puntosOficiales());

        if ($filtros !== []) {
            $puntos = array_values(array_filter($puntos, static function (array $punto) use ($filtros): bool {
                if (isset($filtros['contaminante'])
                    && strcasecmp((string) ($punto['contaminante'] ?? ''), $filtros['contaminante']) !== 0) {
                    return false;
                }
                if (isset($filtros['origen']) && $filtros['origen'] !== 'ambos'
                    && ($punto['origen'] ?? '') !== $filtros['origen']) {
                    return false;
                }
                if (isset($filtros['categoria'])
                    && ($punto['categoria'] ?? '') !== $filtros['categoria']) {
                    return false;
                }
                if (isset($filtros['desde'])) {
                    $fecha = (string) ($punto['fecha_hora'] ?? '');
                    if ($fecha === '' || strcmp($fecha, $filtros['desde']) < 0) {
                        return false;
                    }
                }
                return true;
            }));
        }

        return [
            'ok' => true,
            'codigo' => 'ok',
            'mensaje' => $puntos === []
                ? ($filtros === [] ? 'No hay mediciones disponibles.' : 'Sin datos para los filtros elegidos.')
                : 'Puntos del mapa cargados.',
            'puntos' => $puntos,
        ];
    }

    /**
     * --------------------
     * id_estacion: N --> detalleEstacionOficial() --> (ok, codigo, mensaje, zona)
     * --------------------
     *
     * @return array{ok: bool, codigo: string, mensaje: string, zona: array<string, mixed>|null}
     */
    public function detalleEstacionOficial(int $idEstacion): array
    {
        $detalle = $this->repositorioMediciones()
            ->detalleEstacionOficial($idEstacion, $this->historialMaximo);
        if ($detalle === null) {
            return [
                'ok' => false,
                'codigo' => 'no_encontrado',
                'mensaje' => 'No se ha encontrado la estación oficial.',
                'zona' => null,
            ];
        }

        return [
            'ok' => true,
            'codigo' => 'ok',
            'mensaje' => $detalle['actual'] === null
                ? 'La estación no tiene mediciones disponibles.'
                : 'Detalle de la estación oficial cargado.',
            'zona' => [
                'origen' => 'oficial',
                'id_estacion' => $detalle['id_estacion'],
                'id_nodo' => 0,
                'nombre' => $detalle['nombre'],
                'fuente' => $detalle['fuente'],
                'estado' => 'oficial',
                'contaminante' => $detalle['contaminante'],
                'unidad' => $detalle['unidad'],
                'latitud' => $detalle['latitud'],
                'longitud' => $detalle['longitud'],
                'actual' => $detalle['actual'],
                'historial' => $detalle['historial'],
            ],
        ];
    }

    /**
     * --------------------
     * id_nodo: N --> detalleZona() --> (ok: B, codigo: Text, mensaje: Text, zona: *)
     * --------------------
     *
     * @return array{ok: bool, codigo: string, mensaje: string, zona: array<string, mixed>|null}
     */
    public function detalleZona(int $idNodo): array
    {
        $repo = $this->repositorioMediciones();
        $nodo = $repo->buscarNodo($idNodo);
        if ($nodo === null) {
            return [
                'ok' => false,
                'codigo' => 'no_encontrado',
                'mensaje' => 'No se ha encontrado la zona.',
                'zona' => null,
            ];
        }

        $actual = $repo->ultimaMedicion($idNodo);
        $historial = $repo->historial($idNodo, $this->historialMaximo);

        return [
            'ok' => true,
            'codigo' => 'ok',
            'mensaje' => $actual === null
                ? 'La zona no tiene mediciones disponibles.'
                : 'Detalle de la zona cargado.',
            'zona' => [
                'id_nodo' => $nodo['id_nodo'],
                'nombre' => $nodo['nombre'],
                'estado' => $nodo['estado'],
                'contaminante' => $nodo['contaminante'],
                'unidad' => $nodo['unidad'],
                'latitud' => $nodo['latitud'],
                'longitud' => $nodo['longitud'],
                'actual' => $actual,
                'historial' => $historial,
            ],
        ];
    }

    /**
     * --------------------
     * token: Text, id_usuario: N? --> diasRecorridos() --> (ok, mensaje, dias)
     * --------------------
     * Un admin puede pedir los días de otro usuario con id_usuario.
     *
     * @return array{ok: bool, codigo: string, mensaje: string, dias: list<string>}
     */
    public function diasRecorridos(string $token, ?int $idUsuarioObjetivo = null): array
    {
        $objetivo = $this->resolverUsuarioRecorridos($token, $idUsuarioObjetivo);
        if (!$objetivo['ok']) {
            return [
                'ok' => false,
                'codigo' => $objetivo['codigo'],
                'mensaje' => $objetivo['mensaje'],
                'dias' => [],
            ];
        }

        return [
            'ok' => true,
            'codigo' => 'ok',
            'mensaje' => 'Días con recorridos cargados.',
            'dias' => $this->repositorioMediciones()->diasRecorridos($objetivo['id_usuario']),
        ];
    }

    /**
     * --------------------
     * token: Text, desde: Text?, hasta: Text?, id_usuario: N? --> recorridos() --> (ok, mensaje, dias, desde, hasta, distancia_total_m, tramos, mediciones)
     * --------------------
     * Un admin puede consultar los recorridos de otro usuario con id_usuario.
     *
     * @return array{ok: bool, codigo: string, mensaje: string, dias: list<string>, desde: ?string, hasta: ?string, distancia_total_m: float, tramos: list<array{id:int,puntos:list<array<string,mixed>>,distancia_m:float}>, mediciones: list<array<string,mixed>>}
     */
    public function recorridos(string $token, ?string $desde = null, ?string $hasta = null, ?int $idUsuarioObjetivo = null): array
    {
        $objetivo = $this->resolverUsuarioRecorridos($token, $idUsuarioObjetivo);
        if (!$objetivo['ok']) {
            return [
                'ok' => false,
                'codigo' => $objetivo['codigo'],
                'mensaje' => $objetivo['mensaje'],
                'dias' => [],
                'desde' => null,
                'hasta' => null,
                'distancia_total_m' => 0.0,
                'tramos' => [],
                'mediciones' => [],
            ];
        }

        $idUsuario = $objetivo['id_usuario'];
        $repo = $this->repositorioMediciones();
        $dias = $repo->diasRecorridos($idUsuario);

        $desdeFecha = $this->normalizarFecha($desde, false);
        $hastaFecha = $this->normalizarFecha($hasta, true);
        if ($desde !== null && $desde !== '' && $desdeFecha === null) {
            return $this->respuestaRecorridosInvalida('La fecha inicial no es válida.', $dias, null, null);
        }
        if ($hasta !== null && $hasta !== '' && $hastaFecha === null) {
            return $this->respuestaRecorridosInvalida('La fecha final no es válida.', $dias, $desdeFecha, null);
        }
        if ($desdeFecha !== null && $hastaFecha !== null && $desdeFecha > $hastaFecha) {
            return $this->respuestaRecorridosInvalida('El rango de fechas no es válido.', $dias, $desdeFecha, $hastaFecha);
        }

        $mediciones = array_values(array_filter(
            $repo->medicionesRecorridos($idUsuario, $desdeFecha, $hastaFecha),
            fn (array $m): bool => $this->coordenadaGpsValida(
                (float) ($m['latitud'] ?? 0),
                (float) ($m['longitud'] ?? 0)
            )
        ));
        $tramos = $this->agruparTramos($mediciones);
        // Distancia total: solo dentro de cada tramo/nodo, nunca entre nodos.
        $distancia = 0.0;
        foreach ($tramos as $tramo) {
            $distancia += (float) $tramo['distancia_m'];
        }

        return [
            'ok' => true,
            'codigo' => 'ok',
            'mensaje' => $mediciones === []
                ? 'No hay recorridos en el periodo seleccionado.'
                : 'Recorridos cargados.',
            'dias' => $dias,
            'desde' => $desdeFecha === null ? null : substr($desdeFecha, 0, 10),
            'hasta' => $hastaFecha === null ? null : substr($hastaFecha, 0, 10),
            'distancia_total_m' => round($distancia, 2),
            'tramos' => $tramos,
            'mediciones' => $mediciones,
        ];
    }

    /**
     * @param list<string> $dias
     * @return array{ok: bool, codigo: string, mensaje: string, dias: list<string>, desde: ?string, hasta: ?string, distancia_total_m: float, tramos: list<mixed>, mediciones: list<mixed>}
     */
    private function respuestaRecorridosInvalida(string $mensaje, array $dias, ?string $desde, ?string $hasta): array
    {
        return [
            'ok' => false,
            'codigo' => 'datos_invalidos',
            'mensaje' => $mensaje,
            'dias' => $dias,
            'desde' => $desde === null ? null : substr($desde, 0, 10),
            'hasta' => $hasta === null ? null : substr($hasta, 0, 10),
            'distancia_total_m' => 0.0,
            'tramos' => [],
            'mediciones' => [],
        ];
    }

    private function segundosSinComunicar(?string $ultimaComunicacion, ?int $ahora = null): ?int
    {
        if ($ultimaComunicacion === null || trim($ultimaComunicacion) === '') {
            return null;
        }
        $marca = strtotime($ultimaComunicacion . ' UTC');
        if ($marca === false) {
            $marca = strtotime($ultimaComunicacion);
        }
        if ($marca === false) {
            return null;
        }
        $ref = $ahora ?? time();

        return max(0, $ref - $marca);
    }

    private function textoTiempoSinComunicar(?int $segundos): string
    {
        if ($segundos === null) {
            return 'Sin datos';
        }
        if ($segundos < 60) {
            return $segundos . ' s';
        }
        if ($segundos < 3600) {
            return (int) floor($segundos / 60) . ' min';
        }
        if ($segundos < 86400) {
            return (int) floor($segundos / 3600) . ' h';
        }

        return (int) floor($segundos / 86400) . ' d';
    }

    /** Regla H18: activo y ultima_comunicacion en los últimos 3 minutos. */
    private function sensorEnchufado(string $estado, ?string $ultimaComunicacion): bool
    {
        if (strtolower($estado) !== 'activo' || $ultimaComunicacion === null || trim($ultimaComunicacion) === '') {
            return false;
        }
        $marca = strtotime($ultimaComunicacion . ' UTC');
        if ($marca === false) {
            $marca = strtotime($ultimaComunicacion);
        }
        if ($marca === false) {
            return false;
        }

        return (time() - $marca) <= 180;
    }

    /**
     * --------------------
     * id_usuario --> actualizarAvisoSensor() --> ()
     * --------------------
     * H30: crea un aviso si el sensor del usuario está desconectado y lo
     * resuelve cuando vuelve a enviar datos.
     */
    private function actualizarAvisoSensor(int $idUsuario): void
    {
        if ($this->notificaciones === null || $this->mediciones === null || $idUsuario < 1) {
            return;
        }

        try {
            $nodo = $this->mediciones->sensorDelUsuario($idUsuario);
            if ($nodo === null) {
                return;
            }
            $enchufado = $this->sensorEnchufado(
                (string) ($nodo['estado'] ?? ''),
                $nodo['ultima_comunicacion'] ?? null
            );
            $this->avisarEstadoSensor(
                $idUsuario,
                $nodo,
                $enchufado,
                $nodo['ultima_comunicacion'] ?? null
            );
        } catch (\Throwable) {
            // Sin tablas/columnas nuevas: no bloquea la bandeja de avisos.
        }
    }

    /**
     * @param array<string, mixed> $nodo
     */
    private function avisarEstadoSensor(
        int $idUsuario,
        array $nodo,
        bool $enchufado,
        ?string $ultimaComunicacion
    ): void {
        if ($this->notificaciones === null) {
            return;
        }
        $idNodo = (int) ($nodo['id_nodo'] ?? 0);
        if ($idNodo < 1) {
            return;
        }

        try {
            if ($enchufado) {
                $this->notificaciones->resolverAvisosSensor($idUsuario, $idNodo);
                return;
            }
            if ($this->notificaciones->existeAvisoSensorDesde($idUsuario, $idNodo, $ultimaComunicacion)) {
                return;
            }

            $nombre = trim((string) ($nodo['nombre'] ?? ''));
            if ($nombre === '') {
                $nombre = 'sensor ' . $idNodo;
            }
            $this->notificaciones->crear(
                $idUsuario,
                'sensor',
                'Sensor desconectado',
                'Tu sensor «' . $nombre . '» ha dejado de enviar datos. '
                    . 'Revisa que esté encendido y con cobertura.',
                $idNodo
            );
        } catch (\Throwable) {
            // Un fallo al avisar no debe romper la consulta del sensor/avisos.
        }
    }

    /**
     * --------------------
     * token, id_usuario? --> resolverUsuarioRecorridos() --> (ok, codigo, mensaje, id_usuario)
     * --------------------
     * Sin id (o el propio): cualquier sesión válida. Con id de otro: solo admin.
     *
     * @return array{ok: bool, codigo: string, mensaje: string, id_usuario: int}
     */
    private function resolverUsuarioRecorridos(string $token, ?int $idUsuarioObjetivo): array
    {
        $sesion = $this->comprobarSesion($token);
        if (!$sesion->ok) {
            return [
                'ok' => false,
                'codigo' => $sesion->codigo,
                'mensaje' => $sesion->mensaje,
                'id_usuario' => 0,
            ];
        }

        $idYo = (int) ($sesion->usuario['id_usuario'] ?? 0);
        if ($idUsuarioObjetivo === null || $idUsuarioObjetivo <= 0 || $idUsuarioObjetivo === $idYo) {
            return [
                'ok' => true,
                'codigo' => 'ok',
                'mensaje' => '',
                'id_usuario' => $idYo,
            ];
        }

        if (($sesion->usuario['rol'] ?? '') !== 'admin') {
            return [
                'ok' => false,
                'codigo' => 'sin_permiso',
                'mensaje' => 'Solo un administrador puede consultar la actividad de otro usuario.',
                'id_usuario' => 0,
            ];
        }

        $fila = $this->repositorio->buscarPorId($idUsuarioObjetivo);
        if ($fila === null) {
            return [
                'ok' => false,
                'codigo' => 'datos_invalidos',
                'mensaje' => 'Ese usuario no existe.',
                'id_usuario' => 0,
            ];
        }

        return [
            'ok' => true,
            'codigo' => 'ok',
            'mensaje' => '',
            'id_usuario' => $idUsuarioObjetivo,
        ];
    }

    private function normalizarFecha(?string $fecha, bool $finDia): ?string
    {
        $valor = trim((string) $fecha);
        if ($valor === '') {
            return null;
        }
        if (preg_match('/^(\d{4})-(\d{2})-(\d{2})$/', $valor, $m) !== 1) {
            return null;
        }
        if (!checkdate((int) $m[2], (int) $m[3], (int) $m[1])) {
            return null;
        }

        return $valor . ($finDia ? ' 23:59:59' : ' 00:00:00');
    }

    /**
     * Agrupa por nodo y parte el recorrido cuando hay un hueco de tiempo o una
     * velocidad imposible. Así no se une, por ejemplo, el paseo de dos sensores
     * distintos en una sola línea recta.
     *
     * @param list<array{id_medicion:int,id_nodo:int,nombre_nodo:string,valor:float,fecha_hora:string,latitud:float,longitud:float,contaminante:string,unidad:string,categoria:string,color:string}> $mediciones
     * @return list<array{id:int,id_nodo:int,nombre_nodo:string,puntos:list<array<string,mixed>>,distancia_m:float}>
     */
    private function agruparTramos(array $mediciones): array
    {
        if ($mediciones === []) {
            return [];
        }

        $porNodo = [];
        foreach ($mediciones as $medicion) {
            $porNodo[(int) $medicion['id_nodo']][] = $medicion;
        }
        ksort($porNodo);

        $tramos = [];
        foreach ($porNodo as $idNodo => $puntos) {
            usort(
                $puntos,
                static fn (array $a, array $b): int =>
                    strcmp((string) $a['fecha_hora'], (string) $b['fecha_hora'])
            );

            $actual = [];
            $anterior = null;
            foreach ($puntos as $punto) {
                if ($anterior !== null && !$this->esContinuo($anterior, $punto)) {
                    $tramos[] = $this->cerrarTramo(count($tramos) + 1, $idNodo, $actual);
                    $actual = [];
                }
                $actual[] = $punto;
                $anterior = $punto;
            }
            if ($actual !== []) {
                $tramos[] = $this->cerrarTramo(count($tramos) + 1, $idNodo, $actual);
            }
        }

        return $tramos;
    }

    /**
     * @param array{fecha_hora:string,latitud:float|int|string,longitud:float|int|string} $a
     * @param array{fecha_hora:string,latitud:float|int|string,longitud:float|int|string} $b
     */
    private function esContinuo(array $a, array $b): bool
    {
        $inicio = strtotime((string) $a['fecha_hora'] . ' UTC');
        $fin = strtotime((string) $b['fecha_hora'] . ' UTC');
        if ($inicio === false || $fin === false || $fin < $inicio) {
            return false;
        }
        $segundos = $fin - $inicio;
        if ($segundos > self::RECORRIDO_MAX_HUECO_S) {
            return false;
        }
        if ($segundos === 0) {
            return true;
        }
        $metros = $this->haversine(
            (float) $a['latitud'],
            (float) $a['longitud'],
            (float) $b['latitud'],
            (float) $b['longitud']
        );

        return ($metros / $segundos) <= self::RECORRIDO_MAX_VELOCIDAD_M_S;
    }

    /**
     * @param list<array{id_medicion:int,id_nodo:int,nombre_nodo:string,valor:float,fecha_hora:string,latitud:float,longitud:float,contaminante:string,unidad:string,categoria:string,color:string}> $puntos
     * @return array{id:int,id_nodo:int,nombre_nodo:string,puntos:list<array<string,mixed>>,distancia_m:float}
     */
    private function cerrarTramo(int $id, int $idNodo, array $puntos): array
    {
        $primero = $puntos[0] ?? [];

        return [
            'id' => $id,
            'id_nodo' => $idNodo,
            'nombre_nodo' => (string) ($primero['nombre_nodo'] ?? ''),
            'puntos' => $puntos,
            'distancia_m' => round($this->distanciaRecorrido($puntos), 2),
        ];
    }

    /**
     * @param list<array{latitud: float|int|string, longitud: float|int|string}> $puntos
     */
    private function distanciaRecorrido(array $puntos): float
    {
        $distancia = 0.0;
        $maxSalto = 50000.0; // solo descarta saltos imposibles (~continente)
        for ($i = 1; $i < count($puntos); $i++) {
            $tramo = $this->haversine(
                (float) $puntos[$i - 1]['latitud'],
                (float) $puntos[$i - 1]['longitud'],
                (float) $puntos[$i]['latitud'],
                (float) $puntos[$i]['longitud']
            );
            if ($tramo <= $maxSalto) {
                $distancia += $tramo;
            }
        }

        return $distancia;
    }

    private function haversine(float $lat1, float $lon1, float $lat2, float $lon2): float
    {
        $radio = 6371000.0;
        $dLat = deg2rad($lat2 - $lat1);
        $dLon = deg2rad($lon2 - $lon1);
        $a = sin($dLat / 2) ** 2
            + cos(deg2rad($lat1)) * cos(deg2rad($lat2)) * sin($dLon / 2) ** 2;

        return $radio * 2 * atan2(sqrt($a), sqrt(1 - $a));
    }

    /** Descarta (0,0) y coordenadas imposibles que rompen el trazado del recorrido. */
    private function coordenadaGpsValida(float $latitud, float $longitud): bool
    {
        if ($latitud < -90.0 || $latitud > 90.0 || $longitud < -180.0 || $longitud > 180.0) {
            return false;
        }

        return !(abs($latitud) < 0.01 && abs($longitud) < 0.01);
    }

    private function repositorioMediciones(): RepositorioMediciones
    {
        if ($this->mediciones === null) {
            throw new \LogicException('Repositorio de mediciones no configurado.');
        }

        return $this->mediciones;
    }

    private function enviarCorreoConfirmacion(string $email, string $nombre, string $token): void
    {
        $base = rtrim($this->urlBase, '/');
        $enlace = $base . '/confirmar.html?token=' . urlencode($token);
        $asunto = 'Confirma tu cuenta en QuéAire';
        $cuerpo = "Hola {$nombre},\n\n"
            . "Para activar tu cuenta en QuéAire, abre este enlace:\n\n"
            . "{$enlace}\n\n"
            . "Si no has creado esta cuenta, ignora este mensaje.\n";
        $this->correo->enviar($email, $asunto, $cuerpo);
    }

    private function enviarCorreoRecuperacion(string $email, string $nombre, string $token): void
    {
        $base = rtrim($this->urlBase, '/');
        $enlace = $base . '/restablecer.html?token=' . urlencode($token);
        $asunto = 'Restablece tu contraseña en QuéAire';
        $cuerpo = "Hola {$nombre},\n\n"
            . "Para elegir una nueva contraseña, abre este enlace:\n\n"
            . "{$enlace}\n\n"
            . "Si no has pedido recuperar la contraseña, ignora este mensaje.\n";
        $this->correo->enviar($email, $asunto, $cuerpo);
    }
}
