# Base de datos QueAire

Scripts SQL del proyecto. Motor **MariaDB / MySQL** (Plesk UPV u otro hosting).

## Despliegue en Plesk

En phpMyAdmin de la BD creada en Plesk:

1. Importar `plesk/schema.sql`
2. Importar `plesk/seed.sql`
3. Si la BD ya existía sin confirmación/recuperación: `plesk/alter_confirmacion_email.sql`
4. Importar `plesk/estaciones_oficiales.sql` y, para ampliar Gandia/Playa, `plesk/seed_datos_gandia.sql` (aditivo: no borra notificaciones ni comunicaciones).

También existen `schema.sql` / `seed.sql` en esta carpeta (con `CREATE DATABASE`) por si hace falta un entorno local con permisos de crear BD.

## Usuarios demo (seed)

| Correo | Contraseña |
|---|---|
| `admin@email.com` | `1234` |
| `cliente@email.com` | `1234` |
| `tecnico@email.com` | `1234` |

Diseño de tablas: `Agentes_IA/Agente Backend/context/BBDD.md`.
