<?php

declare(strict_types=1);

namespace QueAire\BusinessLogic;

use QueAire\Database\CorreoYaRegistrado;
use QueAire\Database\ConversacionRepositorio;
use QueAire\Database\NotificacionRepositorio;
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
        private ?NotificacionRepositorio $notificaciones = null,
        private ?ConversacionRepositorio $conversaciones = null
    ) {
        $this->reloj = $reloj ?? static fn (): int => time();
        $this->correo = $correo ?? new CorreoArchivo(dirname(__DIR__, 2) . '/tmp/correos');
    }

    /**
     * --------------------
     * nombre: Text, apellidos: Text, email: Text, password: Text --> registrar() --> ResultadoAuth
     * --------------------
     * Crea cuenta pendiente de confirmar correo (SMTP). Sin JWT hasta confirmar.
     */
    public function registrar(string $nombre, string $apellidos, string $email, string $password): ResultadoAuth
    {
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
            $usuarios[] = [
                'id_usuario' => $fila['id_usuario'],
                'nombre' => $fila['nombre'],
                'apellidos' => $fila['apellidos'],
                'email' => $fila['email'],
                'rol' => $fila['rol'],
                'activo' => $fila['activo'],
                'foto' => $this->publico($fila)['foto'],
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
     * Borrado físico en BD. No puede borrarse a sí mismo.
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

    /** Cumple política: 8+, mayúscula, minúscula, número y signo. */
    /**
     * --------------------
     * token: Text --> listarNotificaciones() --> (ok, codigo, mensaje, notificaciones, sin_leer)
     * --------------------
     * H30: avisos activos del usuario de la sesión, los más recientes primero.
     */
    public function listarNotificaciones(string $token): array
    {
        $usuario = $this->usuarioDelToken($token);
        if ($usuario === null) {
            return [
                'ok' => false,
                'codigo' => 'sesion_invalida',
                'mensaje' => 'La sesión no es válida.',
                'notificaciones' => [],
                'sin_leer' => 0,
            ];
        }

        $repositorio = $this->repositorioNotificaciones();
        $idUsuario = (int) $usuario['id_usuario'];

        return [
            'ok' => true,
            'codigo' => 'ok',
            'mensaje' => 'Notificaciones.',
            'notificaciones' => $repositorio->listarActivas($idUsuario),
            'sin_leer' => $repositorio->contarSinLeer($idUsuario),
        ];
    }

    /**
     * --------------------
     * token: Text, id_notificacion: N --> marcarNotificacionLeida() --> ResultadoAuth
     * --------------------
     */
    public function marcarNotificacionLeida(string $token, int $idNotificacion): ResultadoAuth
    {
        $usuario = $this->usuarioDelToken($token);
        if ($usuario === null) {
            return ResultadoAuth::fallo('sesion_invalida', 'La sesión no es válida.');
        }
        if ($idNotificacion <= 0) {
            return ResultadoAuth::fallo('datos_invalidos', 'Notificación no válida.');
        }

        $this->repositorioNotificaciones()->marcarLeida($idNotificacion, (int) $usuario['id_usuario']);

        return ResultadoAuth::acierto('Notificación marcada como leída.', ResultadoAuth::usuarioVacio(), '');
    }

    /**
     * --------------------
     * token: Text --> borrarNotificaciones() --> ResultadoAuth
     * --------------------
     * Borrado lógico (activa = FALSE) de todos los avisos del usuario.
     */
    public function borrarNotificaciones(string $token): ResultadoAuth
    {
        $usuario = $this->usuarioDelToken($token);
        if ($usuario === null) {
            return ResultadoAuth::fallo('sesion_invalida', 'La sesión no es válida.');
        }

        $borradas = $this->repositorioNotificaciones()->borrarTodas((int) $usuario['id_usuario']);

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
     * H30: formulario de dudas/incidencias. Se guarda un acuse para el usuario
     * y una notificación para cada administrador.
     */
    public function crearIncidencia(string $token, string $asunto, string $mensaje): ResultadoAuth
    {
        $usuario = $this->usuarioDelToken($token);
        if ($usuario === null) {
            return ResultadoAuth::fallo('sesion_invalida', 'La sesión no es válida.');
        }

        $asunto = trim($asunto);
        $mensaje = trim($mensaje);
        if ($asunto === '') {
            return ResultadoAuth::fallo('datos_invalidos', 'El asunto es obligatorio.');
        }
        if (mb_strlen($asunto) > 120) {
            return ResultadoAuth::fallo('datos_invalidos', 'El asunto es demasiado largo (máx. 120).');
        }
        if ($mensaje === '') {
            return ResultadoAuth::fallo('datos_invalidos', 'El mensaje es obligatorio.');
        }
        if (mb_strlen($mensaje) > 500) {
            return ResultadoAuth::fallo('datos_invalidos', 'El mensaje es demasiado largo (máx. 500).');
        }

        $repositorio = $this->repositorioNotificaciones();
        $idUsuario = (int) $usuario['id_usuario'];

        $repositorio->crear(
            $idUsuario,
            'sistema',
            'Hemos recibido tu incidencia',
            'Gracias por avisar. Nuestro equipo revisará "' . $asunto . '" y te responderá lo antes posible.'
        );

        foreach ($this->repositorio->listarTodos() as $fila) {
            if (($fila['rol'] ?? '') !== 'admin' || empty($fila['activo'])) {
                continue;
            }
            $repositorio->crear(
                (int) $fila['id_usuario'],
                'incidencia',
                'Incidencia: ' . $asunto,
                $mensaje . ' (de ' . $usuario['email'] . ')'
            );
        }

        return ResultadoAuth::acierto(
            'Incidencia enviada al equipo de soporte.',
            ResultadoAuth::usuarioVacio(),
            ''
        );
    }

    /**
     * --------------------
     * token: Text --> listarConversaciones() --> (ok, codigo, mensaje, conversaciones)
     * --------------------
     * H31: el usuario ve las suyas; el administrador, todas.
     */
    public function listarConversaciones(string $token): array
    {
        $usuario = $this->usuarioDelToken($token);
        if ($usuario === null) {
            return ['ok' => false, 'codigo' => 'sesion_invalida',
                'mensaje' => 'La sesión no es válida.', 'conversaciones' => []];
        }

        $repositorio = $this->repositorioConversaciones();
        $conversaciones = $this->esAdmin($usuario)
                ? $repositorio->listarTodas()
                : $repositorio->listarDeUsuario((int) $usuario['id_usuario']);

        return ['ok' => true, 'codigo' => 'ok', 'mensaje' => 'Conversaciones.',
            'conversaciones' => $conversaciones];
    }

    /**
     * --------------------
     * token, asunto, mensaje --> crearConversacion() --> (ok, codigo, mensaje, id_conversacion)
     * --------------------
     */
    public function crearConversacion(string $token, string $asunto, string $mensaje): array
    {
        $usuario = $this->usuarioDelToken($token);
        if ($usuario === null) {
            return ['ok' => false, 'codigo' => 'sesion_invalida',
                'mensaje' => 'La sesión no es válida.', 'id_conversacion' => 0];
        }

        $asunto = trim($asunto);
        $mensaje = trim($mensaje);
        if ($asunto === '') {
            return ['ok' => false, 'codigo' => 'datos_invalidos',
                'mensaje' => 'El asunto es obligatorio.', 'id_conversacion' => 0];
        }
        if (mb_strlen($asunto) > 150) {
            return ['ok' => false, 'codigo' => 'datos_invalidos',
                'mensaje' => 'El asunto es demasiado largo (máx. 150).', 'id_conversacion' => 0];
        }
        if ($mensaje === '') {
            return ['ok' => false, 'codigo' => 'datos_invalidos',
                'mensaje' => 'El mensaje es obligatorio.', 'id_conversacion' => 0];
        }
        if (mb_strlen($mensaje) > 1000) {
            return ['ok' => false, 'codigo' => 'datos_invalidos',
                'mensaje' => 'El mensaje es demasiado largo (máx. 1000).', 'id_conversacion' => 0];
        }

        $id = $this->repositorioConversaciones()->crear((int) $usuario['id_usuario'], $asunto, $mensaje);
        $this->avisarAdmins('Nueva consulta: ' . $asunto,
                $usuario['email'] . ' ha abierto una consulta de soporte.');

        return ['ok' => true, 'codigo' => 'ok',
            'mensaje' => 'Consulta enviada. Te responderemos por aquí.',
            'id_conversacion' => $id];
    }

    /**
     * --------------------
     * token, id_conversacion --> verConversacion() --> (ok, codigo, mensaje, conversacion, mensajes)
     * --------------------
     */
    public function verConversacion(string $token, int $idConversacion): array
    {
        $usuario = $this->usuarioDelToken($token);
        if ($usuario === null) {
            return ['ok' => false, 'codigo' => 'sesion_invalida',
                'mensaje' => 'La sesión no es válida.', 'conversacion' => null, 'mensajes' => []];
        }

        $repositorio = $this->repositorioConversaciones();
        $conversacion = $repositorio->obtener($idConversacion);
        if ($conversacion === null) {
            return ['ok' => false, 'codigo' => 'datos_invalidos',
                'mensaje' => 'No se ha encontrado esa consulta.', 'conversacion' => null, 'mensajes' => []];
        }
        if (!$this->puedeVer($usuario, $conversacion)) {
            return ['ok' => false, 'codigo' => 'sin_permiso',
                'mensaje' => 'No tienes acceso a esa consulta.', 'conversacion' => null, 'mensajes' => []];
        }

        return ['ok' => true, 'codigo' => 'ok', 'mensaje' => 'Conversación.',
            'conversacion' => $conversacion, 'mensajes' => $repositorio->mensajes($idConversacion)];
    }

    /**
     * --------------------
     * token, id_conversacion, texto --> enviarMensaje() --> ResultadoAuth
     * --------------------
     */
    public function enviarMensaje(string $token, int $idConversacion, string $texto): ResultadoAuth
    {
        $usuario = $this->usuarioDelToken($token);
        if ($usuario === null) {
            return ResultadoAuth::fallo('sesion_invalida', 'La sesión no es válida.');
        }

        $texto = trim($texto);
        if ($texto === '') {
            return ResultadoAuth::fallo('datos_invalidos', 'El mensaje no puede estar vacío.');
        }
        if (mb_strlen($texto) > 1000) {
            return ResultadoAuth::fallo('datos_invalidos', 'El mensaje es demasiado largo (máx. 1000).');
        }

        $repositorio = $this->repositorioConversaciones();
        $conversacion = $repositorio->obtener($idConversacion);
        if ($conversacion === null) {
            return ResultadoAuth::fallo('datos_invalidos', 'No se ha encontrado esa consulta.');
        }
        if (!$this->puedeVer($usuario, $conversacion)) {
            return ResultadoAuth::fallo('sin_permiso', 'No tienes acceso a esa consulta.');
        }
        if (($conversacion['estado'] ?? '') === 'cerrada') {
            return ResultadoAuth::fallo('datos_invalidos', 'La consulta está cerrada.');
        }

        $repositorio->agregarMensaje($idConversacion, (int) $usuario['id_usuario'], $texto);

        // H31: se avisa a la otra parte de que hay un mensaje nuevo.
        if ($this->esAdmin($usuario)) {
            $this->repositorioNotificaciones()->crear(
                (int) $conversacion['id_usuario'],
                'mensaje',
                'Respuesta de soporte',
                'Tienes una nueva respuesta en "' . $conversacion['asunto'] . '".'
            );
        } else {
            $this->avisarAdmins(
                'Nuevo mensaje en "' . $conversacion['asunto'] . '"',
                $usuario['email'] . ': ' . mb_substr($texto, 0, 200)
            );
        }

        return ResultadoAuth::acierto('Mensaje enviado.', ResultadoAuth::usuarioVacio(), '');
    }

    /**
     * --------------------
     * token, id_conversacion --> cerrarConversacion() --> ResultadoAuth
     * --------------------
     */
    public function cerrarConversacion(string $token, int $idConversacion): ResultadoAuth
    {
        $usuario = $this->usuarioDelToken($token);
        if ($usuario === null) {
            return ResultadoAuth::fallo('sesion_invalida', 'La sesión no es válida.');
        }

        $repositorio = $this->repositorioConversaciones();
        $conversacion = $repositorio->obtener($idConversacion);
        if ($conversacion === null) {
            return ResultadoAuth::fallo('datos_invalidos', 'No se ha encontrado esa consulta.');
        }
        if (!$this->puedeVer($usuario, $conversacion)) {
            return ResultadoAuth::fallo('sin_permiso', 'No tienes acceso a esa consulta.');
        }
        if (($conversacion['estado'] ?? '') === 'cerrada') {
            return ResultadoAuth::fallo('datos_invalidos', 'La consulta ya estaba cerrada.');
        }

        $repositorio->cerrar($idConversacion);

        return ResultadoAuth::acierto('Consulta cerrada.', ResultadoAuth::usuarioVacio(), '');
    }

    /** -------------------- usuario --> es_admin: B -------------------- */
    private function esAdmin(array $usuario): bool
    {
        return strtolower((string) ($usuario['rol'] ?? '')) === 'admin';
    }

    /** -------------------- usuario, conversacion --> puede_ver: B -------------------- */
    private function puedeVer(array $usuario, array $conversacion): bool
    {
        return $this->esAdmin($usuario)
                || (int) $conversacion['id_usuario'] === (int) $usuario['id_usuario'];
    }

    /** -------------------- titulo, mensaje --> avisar_admins() --> () -------------------- */
    private function avisarAdmins(string $titulo, string $mensaje): void
    {
        foreach ($this->repositorio->listarTodos() as $fila) {
            if (($fila['rol'] ?? '') !== 'admin' || empty($fila['activo'])) {
                continue;
            }
            $this->repositorioNotificaciones()->crear(
                (int) $fila['id_usuario'],
                'mensaje',
                $titulo,
                $mensaje
            );
        }
    }

    /** -------------------- --> repositorio: ConversacionRepositorio -------------------- */
    private function repositorioConversaciones(): ConversacionRepositorio
    {
        if ($this->conversaciones === null) {
            throw new \RuntimeException('ConversacionRepositorio no configurado.');
        }

        return $this->conversaciones;
    }

    /** -------------------- token: Text --> usuario: array | NULL -------------------- */
    private function usuarioDelToken(string $token): ?array
    {
        $datos = (new Token())->leer($token, $this->secreto, ($this->reloj)());
        if ($datos === null) {
            return null;
        }
        $fila = $this->repositorio->buscarPorId((int) $datos['id_usuario']);
        if ($fila === null || !$fila['activo']) {
            return null;
        }

        return $fila;
    }

    /** -------------------- --> repositorio: NotificacionRepositorio -------------------- */
    private function repositorioNotificaciones(): NotificacionRepositorio
    {
        if ($this->notificaciones === null) {
            throw new \RuntimeException('NotificacionRepositorio no configurado.');
        }

        return $this->notificaciones;
    }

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
     * --> puntos() --> (ok: B, codigo: Text, mensaje: Text, puntos: *)
     * --------------------
     *
     * @return array{ok: bool, codigo: string, mensaje: string, puntos: list<array<string, mixed>>}
     */
    public function puntos(): array
    {
        $puntos = $this->repositorioMediciones()->puntosMapa();

        return [
            'ok' => true,
            'codigo' => 'ok',
            'mensaje' => $puntos === []
                ? 'No hay mediciones disponibles.'
                : 'Puntos del mapa cargados.',
            'puntos' => $puntos,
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
