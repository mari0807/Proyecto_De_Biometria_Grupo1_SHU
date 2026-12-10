# Lógica de negocio

## ¿Qué es este fichero?
Aquí está el **diseño ya dado** de la lógica del servidor.
El agente **no** inventa métodos: implementa según ## Diseño.
Notación: `Software_Engineering_Spec.md`.

## Buenas prácticas
- Esta capa accede a la BBDD.
- **Sin HTTP**, sin códigos de estado, sin frameworks web.
- Independiente del canal (local/remoto).
- Tests de métodos críticos.

## Cómo debe quedar el código
- Un fichero/clase: `servidor/src/business_logic/Logica.php`.
- Cabeceras `--------------------` por método.
- Alineada con `BBDD.md`.
- Cero imports hacia comunicación.
- El código debe coincidir con este diseño.

## Diseño

Implementación: `Logica.php` (+ `ResultadoAuth.php`, `Token.php`).
JWT sin tabla `SESION`. TTL por defecto: **600 s** en `servidor/config.php`.

```text
UsuarioPublico = (
  id_usuario: N,
  nombre: Text,
  apellidos: Text,
  email: Text,
  rol: Text,
  foto: Text
)

CodigoAuth = {
  OK,
  DATOS_INVALIDOS,
  CORREO_REGISTRADO,
  CORREO_NO_CONFIRMADO,
  TOKEN_CONFIRMACION_INVALIDO,
  TOKEN_RECUPERACION_INVALIDO,
  CREDENCIALES_INVALIDAS,
  CUENTA_INACTIVA,
  SESION_INVALIDA,
  SIN_PERMISO
}

ResultadoAuth = (
  ok: B,
  codigo: CodigoAuth,
  mensaje: Text,
  usuario: UsuarioPublico,
  token: Text
)

ResultadoListaUsuarios = (
  ok: B,
  codigo: CodigoAuth,
  mensaje: Text,
  usuarios: [ UsuarioPublico ]
)

ResultadoPasswordAdmin = (
  ok: B,
  codigo: CodigoAuth,
  mensaje: Text,
  password_temporal: Text,
  usuario: UsuarioPublico
)

ResultadoMapa = (
  ok: B,
  codigo: CodigoAuth,
  mensaje: Text,
  puntos: [ PuntoMapa ]
)

ResultadoZona = (
  ok: B,
  codigo: CodigoAuth,
  mensaje: Text,
  zona: ZonaDetalle
)

HiloPublico = (
  id_hilo: N,
  asunto: Text,
  alcance: Text,
  id_usuario: N,
  estado: Text,
  creado_en: Text,
  actualizado_en: Text,
  autor_nombre: Text,
  ultimo_extracto: Text
)

MensajePublico = (
  id_mensaje: N,
  id_hilo: N,
  id_autor: N,
  autor_nombre: Text,
  autor_rol: Text,
  cuerpo: Text,
  creado_en: Text
)

ResultadoHilos = (
  ok: B,
  codigo: CodigoAuth,
  mensaje: Text,
  hilos: [ HiloPublico ]
)

ResultadoHilo = (
  ok: B,
  codigo: CodigoAuth,
  mensaje: Text,
  hilo: HiloPublico,
  mensajes: [ MensajePublico ]
)
```

Si `ok` es falso: `usuario` vacío y `token` vacío. Sin `password_hash` ni columna `foto_perfil` en `UsuarioPublico`.

### Logica

```text
                 --------- Logica ------------------
                 |
                 | repositorio: RepositorioUsuarios
                 | mediciones: RepositorioMediciones
                 | correo: CorreoEnviador
                 | secreto: Text
                 | token_ttl: N
                 | confirmacion_ttl: N
                 | url_base: Text
                 | historial_maximo: N
                 |
                 |
repositorio: RepositorioUsuarios,
secreto: Text,
token_ttl: N,
mediciones: RepositorioMediciones,
correo: CorreoEnviador,
confirmacion_ttl: N,
url_base: Text
             --> Logica() -->
                 |
                 |
nombre: Text,
apellidos: Text,
email: Text,
password: Text --> registrar() -->
resultado: ResultadoAuth <--
                 |
                 |
token_confirmacion: Text --> confirmarCorreo() -->
resultado: ResultadoAuth <--
                 |
                 |
email: Text    --> solicitarRecuperacion() -->
resultado: ResultadoAuth <--
                 |
                 |
token_recuperacion: Text,
password: Text --> restablecerPassword() -->
resultado: ResultadoAuth <--
                 |
                 |
email: Text,
password: Text --> iniciarSesion() -->
resultado: ResultadoAuth <--
                 |
                 |
token: Text   --> cerrarSesion() -->
ok: B        <--
                 |
                 |
token: Text   --> comprobarSesion() -->
resultado: ResultadoAuth <--
                 |
                 |
token: Text,
nombre: Text,
apellidos: Text,
email: Text,
password: Text,
foto_perfil: Text,
password_nueva: Text,
quitar_foto: B --> actualizarPerfil() -->
resultado: ResultadoAuth <--
                 |
                 |
token: Text,
password: Text --> borrarCuenta() -->
resultado: ResultadoAuth <--
                 |
                 |
token: Text   --> listarUsuarios() -->
resultado: ResultadoListaUsuarios <--
                 |
                 |
token: Text,
nombre: Text,
apellidos: Text,
email: Text,
rol: Text    --> crearUsuarioAdmin() -->
resultado: ResultadoPasswordAdmin <--
                 |
                 |
token: Text,
id_usuario: N,
nombre: Text,
apellidos: Text,
email: Text,
activo: B,
rol: Text    --> actualizarUsuarioAdmin() -->
resultado: ResultadoAuth <--
                 |
                 |
token: Text,
id_usuario: N --> borrarUsuarioAdmin() -->
resultado: ResultadoAuth <--
                 |
                 |
token: Text,
id_usuario: N --> generarPasswordAdmin() -->
resultado: ResultadoPasswordAdmin <--
                 |
                 |
                 | puntos() -->
resultado: ResultadoMapa <--
                 |
                 |
id_nodo: N   --> detalleZona() -->
resultado: ResultadoZona <--
                 |
                 |
token: Text   --> listarHilos() -->
resultado: ResultadoHilos <--
                 |
                 |
token: Text,
id_hilo: N   --> obtenerHilo() -->
resultado: ResultadoHilo <--
                 |
                 |
token: Text,
asunto: Text,
cuerpo: Text,
alcance: Text,
id_usuario: N --> crearHilo() -->
resultado: ResultadoHilo <--
                 |  (id_usuario solo si admin y alcance=usuario)
                 |
                 |
token: Text,
id_hilo: N,
cuerpo: Text --> responderHilo() -->
resultado: ResultadoHilo <--
                 |
                 --------------------------------------
```

### Reglas

1. **Registro (web).** Obligatorios nombre/apellidos/email/password; hash bcrypt; rol `usuario`; `email_confirmado = FALSE`; genera `token_confirmacion` (64 hex) y caducidad UTC (`confirmacion_ttl`, p. ej. 86400 s); envía correo SMTP con enlace `{url_base}/confirmar.html?token=…`. No emite JWT. Si el email ya existe **activo y confirmado** → `CORREO_REGISTRADO`. Si existe **activo sin confirmar** → renueva token y reenvía correo. Si existe **inactivo** (baja) → reactiva (`activo = TRUE`), actualiza datos/password, `email_confirmado = FALSE`, nuevo token y reenvía correo.
2. **confirmarCorreo.** Token válido y no caducado → `email_confirmado = TRUE` y limpia token; si no → `TOKEN_CONFIRMACION_INVALIDO`.
3. **Login.** Solo `activo = TRUE` y `email_confirmado = TRUE`; si no confirmado → `CORREO_NO_CONFIRMADO`; JWT; actualiza `ultimo_acceso` (UTC).
4. **cerrarSesion.** Valida token; no borra filas (sin `SESION`).
5. **actualizarPerfil.** Exige password actual; foto vacía = no cambia; `quitar_foto` borra; binario lo guarda communication.
6. **borrarCuenta.** Soft delete (`activo = FALSE`); limpia token de confirmación.
7. **Admin.** Solo rol `admin`; `rol` ∈ {admin, usuario}; no puede bajarse/quitarse rol/borrarse a sí mismo; `password_temporal` al crear/regenerar; usuarios creados por admin nacen con `email_confirmado = TRUE`.
8. **Correo.** `CorreoEnviador` según `correo_modo` en config: `php` (`mail()` del hosting/Plesk), `smtp` (587 TLS), o `archivo` (`servidor/tmp/correos/` en dev/tests).
9. **solicitarRecuperacion.** Si la cuenta existe, está activa y confirmada: genera `token_recuperacion` (64 hex), caducidad `confirmacion_ttl`, envía enlace `{url_base}/restablecer.html?token=…`. La respuesta es siempre la misma (no revela si el email existe).
10. **restablecerPassword.** Token válido y no caducado + password válida → nuevo hash bcrypt, limpia token; si no → `TOKEN_RECUPERACION_INVALIDO`.
11. **puntos.** Última medición de cada nodo activo + umbral/color.
12. **detalleZona.** Nodo + actual + historial (máx. `historial_maximo`); si no existe → no encontrado.
13. **Comunicaciones.** Requiere sesión. `listarHilos`: usuario ve hilos con `id_usuario = yo` o `alcance = todos`; admin ve todos. `obtenerHilo` / `responderHilo`: misma regla de visibilidad; hilo cerrado → `DATOS_INVALIDOS`.
14. **crearHilo.** Usuario solo `alcance = usuario` (él es `id_usuario`/`id_creador`). Admin puede `usuario` (debe indicar `id_usuario` destino) o `todos`. Asunto 3–200 chars; cuerpo 1–4000. Primer mensaje = cuerpo.
15. **Correo comunicaciones.** Tras crear hilo o responder: si escribe un usuario → correo a todos los admins activos; si escribe un admin en hilo `usuario` → correo a ese usuario; si admin en `todos` → correo a todos los usuarios activos (rol `usuario`). El correo avisa de mensaje nuevo y enlace `{url_base}/comunicaciones.html` (usuario) o `{url_base}/admin.html#comunicaciones` (admin).
