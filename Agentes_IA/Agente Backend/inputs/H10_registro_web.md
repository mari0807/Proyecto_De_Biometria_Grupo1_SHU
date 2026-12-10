# H10 - Registro Web

## Descripción

Como usuario, quiero poder registrarme desde la página web para crear una cuenta y acceder a las funcionalidades de la plataforma.

## Criterios de evaluación

- El formulario permite introducir los datos necesarios para crear una cuenta.
- Se comprueba que los campos obligatorios estén completos.
- Se valida que el correo electrónico tenga un formato correcto.
- Se informa al usuario si el correo ya está registrado (cuenta activa y ya confirmada).
- Tras registrarse se envía un correo de confirmación (SMTP) y se informa en pantalla.
- Hasta confirmar el correo no se puede iniciar sesión.
- Si se borra la cuenta y se vuelve a registrar el mismo correo, se envía de nuevo el correo de confirmación.
