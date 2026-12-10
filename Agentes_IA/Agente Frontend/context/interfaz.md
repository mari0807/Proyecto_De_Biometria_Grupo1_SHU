# Interfaz web (GUI)

## ¿Qué es este fichero?
Aquí está el **diseño ya dado** de las pantallas de la web.
El agente **no** inventa pantallas: implementa según ## Diseño.
Notación lógica: `Software_Engineering_Spec.md`. La GUI solo llama a `LogicaProxy`.

## Buenas prácticas
- Sin HTTP/`fetch` en pantallas.
- Identidad visual del producto.
- El código debe coincidir con este diseño.

## Cómo debe quedar el código
- Pantallas → `LogicaProxy` → API.

## Diseño

Identidad: QuéAire, logo, DM Sans / Manrope, `#155b91` / `#198db1`.
Entrada: `index.html` / `landing.html` redirigen a `user.html`.

### PaginaUsuario (`user.html`)

```text
                 --------- PaginaUsuario ------------------
                 |
                 | proxy: LogicaProxy
                 |
                 |
                 | mostrar_acceso() -->
                 |
                 |
email: Text,
password: Text --> iniciar_sesion() -->
                 |
                 |
nombre: Text,
apellidos: Text,
email: Text,
password: Text --> registrar() -->
                 |
                 |
                 | mostrar_exito_registro() -->
                 |  (pide revisar el correo; no inicia sesión)
                 |
                 |
token: Text   --> confirmar_correo() -->
                 |  confirmar.html?token=
                 |
                 |
                 | mostrar_recuperacion() -->
                 |
email: Text    --> solicitar_recuperacion() -->
                 |
                 |
token: Text,
password: Text --> restablecer_password() -->
                 |  restablecer.html?token=
                 |
                 |
                 | abrir_menu_perfil() -->
                 |
                 |
                 | ir_a_perfil() -->
                 |
                 |
token: Text   --> cerrar_sesion() -->
                 |
                 |
                 | obtener_puntos_mapa() -->
                 |
                 |
id_nodo: N   --> obtener_detalle_zona() -->
                 |
                 |
                 | ir_a_admin() -->
                 |
                 |
                 | ir_a_comunicaciones() -->
                 |  (menú perfil, bajo «Mis notificaciones»)
                 |
                 --------------------------------------
```

Login OK → `admin.html` si rol `admin`, si no sigue en `user.html`.
Registro OK → aviso «revisa tu correo para confirmar»; no entra hasta confirmar.
Confirmación OK (`confirmar.html`) → mensaje y enlace a login.
Recuperar: formulario con email → correo SMTP con enlace; `restablecer.html` pide nueva contraseña.
Biometría visible, no autentica.
Menú perfil: Perfil → Mis notificaciones (puede estar deshabilitado) → **Comunicaciones** → Cerrar sesión.

### PaginaPerfil (`perfil.html`)

```text
                 --------- PaginaPerfil ------------------
                 |
                 | proxy: LogicaProxy
                 | desde: Text
                 |
                 |
                 | cargar() -->
                 |
                 |
nombre: Text,
apellidos: Text,
email: Text,
password: Text,
password_nueva: Text,
foto_base64: Text,
quitar_foto: B --> guardar() -->
                 |
                 |
password: Text --> borrar_cuenta() -->
                 |
                 |
token: Text   --> cerrar_sesion() -->
                 |
                 |
                 | volver() -->
                 |
                 --------------------------------------
```

Exige sesión. `desde` = `user` | `admin`.

### PaginaAdmin (`admin.html`)

```text
                 --------- PaginaAdmin ------------------
                 |
                 | proxy: LogicaProxy
                 |
                 |
token: Text   --> comprobar_acceso() -->
                 |
                 |
                 | listar_usuarios() -->
                 |
                 |
nombre: Text,
apellidos: Text,
email: Text,
rol: Text    --> crear_usuario() -->
                 |
                 |
id_usuario: N,
nombre: Text,
apellidos: Text,
email: Text,
activo: B,
rol: Text    --> actualizar_usuario() -->
                 |
                 |
id_usuario: N --> borrar_usuario() -->
                 |
                 |
id_usuario: N --> generar_password() -->
                 |
                 |
                 | ver_pagina_ciudadana() -->
                 |
                 |
                 | gestionar_comunicaciones() -->
                 |  (lista hilos, broadcast a todos, responder)
                 |
                 |
token: Text   --> cerrar_sesion() -->
                 |
                 --------------------------------------
```

Solo rol `admin`; si no → `user.html#login` o `user.html`.

### PaginaComunicaciones (`comunicaciones.html`)

```text
                 --------- PaginaComunicaciones ------------------
                 |
                 | proxy: LogicaProxy
                 |
                 |
                 | cargar_hilos() -->
                 |
                 |
asunto: Text,
cuerpo: Text --> crear_hilo() -->
                 |
                 |
id_hilo: N   --> abrir_hilo() -->
                 |
                 |
id_hilo: N,
cuerpo: Text --> responder() -->
                 |
                 |
                 | volver() -->
                 |
                 --------------------------------------
```

Exige sesión. Estilo QuéAire (mismo lenguaje visual que perfil/acceso). Usuario solo crea hilos `alcance=usuario`.
