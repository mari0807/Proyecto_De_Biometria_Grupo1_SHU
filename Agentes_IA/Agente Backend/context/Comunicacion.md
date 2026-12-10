# Comunicación (API)

## ¿Qué es este fichero?
Aquí está el **diseño ya dado** del contrato API.
El agente **no** inventa endpoints: implementa según ## Diseño.
Capas: `communication` → `business_logic` → `database`. Notación lógica: `Software_Engineering_Spec.md` (tipos de `Logica.md`).

## Buenas prácticas
- Recibe HTTP y llama a la lógica.
- **No** escribe SQL.
- No inventes rutas fuera de lo escrito aquí.

## Cómo debe quedar el código
- Puede llamar a la lógica; no SQL.
- Traduce `CodigoAuth` → HTTP.
- El código debe coincidir con este diseño.

## Diseño

Implementación: `servidor/src/communication/` (`ApiAuth.php`, `ApiMapa.php`) + `servidor/public/index.php`.
`usuario` en JSON: `UsuarioPublico` (sin `password_hash` / sin columna `foto_perfil`).

```text
CodigoAuth → HTTP
  OK → 200
  DATOS_INVALIDOS → 400
  CORREO_REGISTRADO → 409
  CREDENCIALES_INVALIDAS | CUENTA_INACTIVA | SESION_INVALIDA | CORREO_NO_CONFIRMADO → 401
  TOKEN_CONFIRMACION_INVALIDO | TOKEN_RECUPERACION_INVALIDO → 400
  SIN_PERMISO → 403
  zona no encontrada → 404
```

### ApiAuth

```text
                 --------- ApiAuth ------------------
                 |
                 | logica: Logica
                 |
                 |
logica: Logica --> ApiAuth() -->
                 |
                 |
nombre: Text,
apellidos: Text,
email: Text,
password: Text --> registro() -->
resultado: ResultadoAuth <--
                 |  POST /api/registro
                 |  (sin JWT; mensaje pide confirmar el correo)
                 |
token: Text   --> confirmar_correo() -->
resultado: ResultadoAuth <--
                 |  GET /api/confirmar-correo?token=
                 |  POST /api/confirmar-correo  { token }
                 |
email: Text    --> recuperar() -->
resultado: ResultadoAuth <--
                 |  POST /api/recuperar
                 |
token: Text,
password: Text --> restablecer() -->
resultado: ResultadoAuth <--
                 |  POST /api/restablecer
                 |
email: Text,
password: Text --> login() -->
resultado: ResultadoAuth <--
                 |  POST /api/login
                 |
token: Text   --> logout() -->
ok: B        <--
                 |  POST /api/logout
                 |
token: Text   --> sesion() -->
resultado: ResultadoAuth <--
                 |  GET /api/sesion
                 |
token: Text,
nombre: Text,
apellidos: Text,
email: Text,
password: Text,
password_nueva: Text,
foto_base64: Text,
quitar_foto: B --> perfil() -->
resultado: ResultadoAuth <--
                 |  PUT /api/perfil
                 |  (foto: communication guarda fichero y pasa ruta a lógica)
                 |
token: Text,
password: Text --> cuenta() -->
resultado: ResultadoAuth <--
                 |  DELETE /api/cuenta
                 |
token: Text   --> listar_usuarios() -->
resultado: ResultadoListaUsuarios <--
                 |  GET /api/usuarios  (solo admin)
                 |
token: Text,
nombre: Text,
apellidos: Text,
email: Text,
rol: Text    --> crear_usuario() -->
resultado: ResultadoPasswordAdmin <--
                 |  POST /api/usuarios
                 |
token: Text,
id_usuario: N,
nombre: Text,
apellidos: Text,
email: Text,
activo: B,
rol: Text    --> actualizar_usuario() -->
resultado: ResultadoAuth <--
                 |  PUT /api/usuarios/{id}
                 |
token: Text,
id_usuario: N --> borrar_usuario() -->
resultado: ResultadoAuth <--
                 |  DELETE /api/usuarios/{id}
                 |
token: Text,
id_usuario: N --> generar_password() -->
resultado: ResultadoPasswordAdmin <--
                 |  POST /api/usuarios/{id}/password
                 |
token: Text   --> listar_hilos() -->
resultado: ResultadoHilos <--
                 |  GET /api/comunicaciones
                 |
token: Text,
id_hilo: N   --> obtener_hilo() -->
resultado: ResultadoHilo <--
                 |  GET /api/comunicaciones/{id}
                 |
token: Text,
asunto: Text,
cuerpo: Text,
alcance: Text,
id_usuario: N --> crear_hilo() -->
resultado: ResultadoHilo <--
                 |  POST /api/comunicaciones
                 |  (id_usuario opcional; admin + alcance usuario)
                 |
token: Text,
id_hilo: N,
cuerpo: Text --> responder_hilo() -->
resultado: ResultadoHilo <--
                 |  POST /api/comunicaciones/{id}/mensajes
                 |
                 --------------------------------------
```

`rol` ∈ {`usuario`, `admin`}. Un admin no puede darse de baja, quitarse el rol ni borrarse.

### ApiMapa

```text
                 --------- ApiMapa ------------------
                 |
                 | logica: Logica
                 |
                 |
logica: Logica --> ApiMapa() -->
                 |
                 |
token: Text   --> puntos() -->
resultado: ResultadoMapa <--
                 |  GET /api/mapa
                 |
token: Text,
id_nodo: N   --> zona() -->
resultado: ResultadoZona <--
                 |  GET /api/mapa/zona/{id}
                 |
                 --------------------------------------
```

### Notificaciones e incidencias (H30)

Cabecera en todas: `Authorization: Bearer <token>`.

| Ruta | Método | Body | Acierto | Errores |
| :--- | :--- | :--- | :--- | :--- |
| `/api/notificaciones` | GET | — | 200 `{ok, mensaje, notificaciones: [{id_notificacion, tipo, titulo, mensaje, leida, fecha_creacion}], sin_leer}` | 401 sesión |
| `/api/notificaciones/{id}/leida` | POST | — | 200 `{ok, mensaje}` | 400 id, 401 |
| `/api/notificaciones` | DELETE | — | 200 `{ok, mensaje}` (borrado lógico, `activa = FALSE`) | 401 |
| `/api/incidencias` | POST | `{asunto, mensaje}` | 200 `{ok, mensaje}`; crea un acuse al usuario y un aviso `incidencia` a cada admin | 400 datos, 401 |

Los correos siguen enviándose solo desde el servidor (`config.php`: `correo_modo` php/smtp/archivo);
la app nunca manda correo, únicamente llama a estas rutas.

### Comunicaciones (H31)

Cabecera en todas: `Authorization: Bearer <token>`. El usuario accede a sus
conversaciones; un `admin` accede a todas.

| Ruta | Método | Body | Acierto | Errores |
| :--- | :--- | :--- | :--- | :--- |
| `/api/comunicaciones` | GET | — | 200 `{ok, conversaciones: [{id_conversacion, asunto, estado, fecha_inicio, fecha_cierre, id_usuario, email, ultimo_mensaje, ultima_fecha}]}` | 401 |
| `/api/comunicaciones` | POST | `{asunto, mensaje}` | 200 `{ok, mensaje, id_conversacion}` | 400 datos, 401 |
| `/api/comunicaciones/{id}` | GET | — | 200 `{ok, conversacion, mensajes: [{id_mensaje, id_autor, autor, email, texto, fecha}]}` | 401, 403, 400 |
| `/api/comunicaciones/{id}/mensajes` | POST | `{texto}` | 200 `{ok, mensaje}`; avisa a la otra parte con una notificación | 400 (cerrada), 401, 403 |
| `/api/comunicaciones/{id}/cerrar` | POST | — | 200 `{ok, mensaje}` | 400, 401, 403 |
