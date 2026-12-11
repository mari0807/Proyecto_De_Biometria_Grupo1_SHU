# Proyecto de Biometría — Grupo 1 (QueAire)

Sistema de monitorización de la calidad del aire: nodos sensores BLE, aplicación
Android, backend con API y web con mapa.

## Cómo desplegar (Plesk UPV)

Hosting del grupo: **`https://rsanrod1.upv.edu.es`**  
Panel Plesk: `https://rsanrod1.upv.edu.es:8443/` (solo administración).

1. Plesk → **Databases** → crear MySQL e importar `bd/plesk/schema.sql` + `bd/plesk/seed.sql`.
2. **Files** → `httpdocs` → subir web + `config.php` + `src/` + `api/`.
3. `config.php` desde `servidor/config.plesk.example.php` (BD Plesk + SMTP).

| Qué | URL |
|---|---|
| Web | `https://rsanrod1.upv.edu.es/user.html` |
| API | `https://rsanrod1.upv.edu.es/api/` |
| Android (Servidor) | `https://rsanrod1.upv.edu.es` |

### Usuarios de prueba

| Usuario | Contraseña | Rol |
|---|---|---|
| `admin@email.com` | `1234` | admin |
| `cliente@email.com` | `1234` | usuario |
| `tecnico@email.com` | `1234` | tecnico (demo) |

## Estructura del repositorio

| Carpeta | Contenido |
|---|---|
| `bd/` | Esquema SQL, seed y guía Plesk (`bd/plesk/`) |
| `servidor/` | API PHP (`public` → carpeta `api/` en el hosting) |
| `Pagina web/` | Frontend |
| `android/` | App móvil: BLE, REST y pantallas |
| `arduino/` | Firmware del nodo sensor (BLE) |
| `Agentes_IA/` | Contexto de los agentes de desarrollo |

## Documentación

- `doc/H8_Requisitos.md` — problema, público, alcance, requisitos y trazabilidad.
- `doc/H4_Calibracion.md` — suavizado EMA y valores bruto/calibrado.
- `doc/H18_Android_MiSensor.md` — estado y vinculación del sensor en Android.

## Flujo del sistema

```
Nodo Arduino --BLE/iBeacon--> App Android --POST JSON--> Backend --> BBDD
                                                            ^
                                              Web (GUI -> LogicaProxy)
```

- El nodo emite la medida en el `minor` del beacon; la identidad del nodo es `(uuid, major)`.
- El backend usa capas `communication -> business_logic -> database`.
- La web llama a la API a través de `LogicaProxy`.
