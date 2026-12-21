# QuéAire — monitorización ciudadana de la calidad del aire

**Grupo 1 — Proyecto de Biometría (UPV)**

**Autores:**

Mari Dapcheva

Javier Acevedo

Raul Sanabria

Andreu Aliaga

David Ferra

QuéAire es un sistema completo para medir, enviar y visualizar la calidad del
aire. Un nodo sensor basado en Arduino emite las mediciones por Bluetooth LE;
una app Android las recoge y las envía al backend; la web y la app muestran el
mapa, el histórico, los recorridos, los avisos y las herramientas de
administración.

> Esta es la documentación principal para incorporarse al proyecto. Si solo
> quieres probar la demo, empieza por [Puesta en marcha rápida](#5-puesta-en-marcha).

---

## Índice

1. [Qué incluye](#1-qué-incluye)
2. [Arquitectura](#2-arquitectura)
3. [Roles y cuentas de prueba](#3-roles-y-cuentas-de-prueba)
4. [Estructura del repositorio](#4-estructura-del-repositorio)
5. [Puesta en marcha](#5-puesta-en-marcha)
6. [Base de datos](#6-base-de-datos)
7. [Cómo funciona una medición](#7-cómo-funciona-una-medición)
8. [API REST](#8-api-rest)
9. [Funcionalidades](#9-funcionalidades)
10. [Tests](#10-tests)
11. [Despliegue en Plesk](#11-despliegue-en-plesk)
12. [Cómo contribuir](#12-cómo-contribuir)
13. [Problemas frecuentes](#13-problemas-frecuentes)
14. [Alcance y limitaciones](#14-alcance-y-limitaciones)
15. [Documentación adicional](#15-documentación-adicional)

---

## 1. Qué incluye

- **Nodo sensor**: Arduino + sensor de O3 + módulo BLE. Emite un iBeacon con la
  identidad `(uuid, major)` y la medida en `minor`.
- **App Android**: mapa, detalle de zona, histórico, recorridos, estado del
  sensor, envío automático en segundo plano, avisos, incidencias/chat y panel de
  administración.
- **Web**: mapa público, detalle de zona con histórico, perfil, recorridos,
  mediciones, avisos, incidencias/chat y panel de administración con informes y
  PDF.
- **Backend PHP**: API REST con capas, autenticación JWT, gestión de usuarios,
  sensores, mediciones, estaciones oficiales, notificaciones y comunicaciones.
- **Base de datos MySQL/MariaDB**: usuarios, nodos, mediciones, umbrales,
  estaciones oficiales, notificaciones y comunicaciones.
- **Estaciones oficiales**: datos de la Generalitat Valenciana integrados en el
  mismo mapa, separados de los nodos portadores.

La app y la web comparten la misma base de datos y las mismas cuentas.

---

## 2. Arquitectura

```
┌──────────────────────┐
│ Nodo Arduino         │
│ sensor O3 + BLE      │
│ iBeacon (uuid,major) │
└──────────┬───────────┘
           │ BLE
           ▼
┌──────────────────────┐        POST /api/mediciones        ┌──────────────────┐
│ App Android          │ ──────────────────────────────────▶ │ API PHP          │
│ servicio en 2.º plano│                                   │ communication    │
│ GPS + cola persist.  │ ◀────────────────────────────────── │      ↓           │
└──────────────────────┘        JSON + JWT                  │ business_logic   │
                                                            │      ↓           │
┌──────────────────────┐        misma API                   │ database         │
│ Web (HTML/CSS/JS)    │ ──────────────────────────────────▶ │      ↓           │
│ LogicaProxy          │ ◀────────────────────────────────── │ MySQL / MariaDB  │
└──────────────────────┘                                   └──────────────────┘
```

### Capas del backend

El servidor sigue siempre este orden:

```
communication  →  business_logic  →  database
```

- **communication**: recibe HTTP, valida el cuerpo y devuelve códigos/JSON. **No
  escribe SQL.**
- **business_logic**: reglas del negocio (permisos, validaciones, EMA,
  notificaciones, informes). **No conoce HTTP ni SQL.**
- **database**: repositorios y consultas SQL.

Los tests de arquitectura comprueban que no se rompa esta separación.

### Tecnologías

| Parte | Tecnología |
|---|---|
| App | Java, Android SDK 36, osmdroid, BLE |
| Web | HTML, CSS, JavaScript (módulos), Leaflet |
| Backend | PHP 8.3, PDO |
| Base de datos | MySQL / MariaDB (InnoDB, utf8mb4) |
| Correo | SMTP o `mail()` del servidor (nunca desde la app) |
| Autenticación | JWT sin estado + bcrypt |

---

## 3. Roles y cuentas de prueba

| Rol | Qué puede hacer |
|---|---|
| **admin** | Gestionar usuarios, sensores y mediciones; informes; comunicaciones; supervisar la plataforma. |
| **tecnico** | Mantenimiento de nodos y consulta de actividad. |
| **usuario / portador** | Vincular su sensor, enviar mediciones, ver su histórico, recorridos, avisos e incidencias. |

Cuentas de demo (contraseña `1234`):

| Correo | Rol |
|---|---|
| `admin@email.com` | admin |
| `tecnico@email.com` | tecnico |
| `cliente@email.com` | usuario / portador |

> La política de contraseña segura (8+, mayúscula, minúscula, número y signo)
> se aplica al **registro**. Las cuentas de demo existentes usan `1234`.

---

## 4. Estructura del repositorio

```
.
├── android/                 App Android (Gradle)
│   └── app/src/main/java/com/grupo1/biometria/
│       ├── ui/              Pantallas (Activities)
│       ├── data/            Clientes REST, sesión, modelos
│       ├── mapa/            Mapa, capas, detalle y gráficas
│       ├── sensor/          BLE, servicio y cola de mediciones
│       └── util/            Validadores, rol, JWT
├── arduino/                 Firmware del nodo (iBeacon)
├── bd/                      Esquema, seed, migraciones y datos demo
│   └── plesk/               Versión para Plesk/producción
├── doc/                     Documentación de historias y requisitos
├── Pagina web/              Frontend web (HTML/CSS/JS)
├── servidor/                API PHP
│   ├── public/              Punto de entrada (`index.php`) → `/api`
│   ├── src/                 communication / business_logic / database
│   ├── tests/               Tests PHP
│   └── config.php           Configuración local (secretos por variables)
├── Agentes_IA/              Contexto de los agentes de desarrollo
└── README.md                Este documento
```

---

## 5. Puesta en marcha

### 5.1 Demo en producción

| Qué | URL |
|---|---|
| Web | `https://rsanrod1.upv.edu.es/user.html` |
| Panel admin | `https://rsanrod1.upv.edu.es/admin.html` |
| API | `https://rsanrod1.upv.edu.es/api/` |

La app Android ya viene apuntando a `https://rsanrod1.upv.edu.es`; no hay que
escribir ninguna IP ni URL en el login.

### 5.2 Backend local

Requisitos: PHP 8.x con PDO MySQL, MySQL/MariaDB y, opcionalmente, XAMPP.

1. Crea la base de datos e importa los scripts:

   ```powershell
   mysql -u root -e "CREATE DATABASE queaire_biometria CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;"
   mysql -u root queaire_biometria -e "source bd/plesk/schema.sql"
   mysql -u root queaire_biometria -e "source bd/plesk/seed.sql"
   mysql -u root queaire_biometria -e "source bd/plesk/estaciones_oficiales.sql"
   mysql -u root queaire_biometria -e "source bd/plesk/seed_datos_gandia.sql"
   ```

2. Revisa `servidor/config.php`. Por defecto espera:
   - host `127.0.0.1`
   - base `QueAire_Biometria` (cámbiala a `queaire_biometria` si usas el nombre
     del ejemplo)
   - usuario `root` sin contraseña

   También puedes usar variables de entorno: `QUEAIRE_DB_HOST`,
   `QUEAIRE_DB_PORT`, `QUEAIRE_DB_NAME`, `QUEAIRE_DB_USER`,
   `QUEAIRE_DB_PASSWORD`, `QUEAIRE_AUTH_SECRETO`, `QUEAIRE_URL_BASE` y las
   variables `QUEAIRE_SMTP_*`.

3. Arranca la API:

   ```powershell
   C:\xampp\php\php.exe -S 127.0.0.1:8080 servidor/public/index.php
   ```

   Prueba rápida:

   ```powershell
   curl.exe -s -X POST -H "Content-Type: application/json" ^
     -d '{\"email\":\"admin@email.com\",\"password\":\"1234\"}' ^
     http://127.0.0.1:8080/api/login
   ```

### 5.3 Web local

La web llama a la API en **el mismo origen** (`/api/...`). Para probar web + API
en local, sirve ambos desde el mismo Apache/XAMPP:

```
htdocs/
├── index.html, user.html, admin.html, ...
├── api/       ← copia de servidor/public
├── src/       ← copia de servidor/src
└── config.php
```

Después abre `http://localhost/user.html`.

Si solo necesitas probar la web contra producción, abre directamente
`https://rsanrod1.upv.edu.es/user.html`.

### 5.4 App Android

Requisitos: Android Studio o JDK 17+ y Android SDK con `compileSdk 36`.

```powershell
cd android
.\gradlew.bat test
.\gradlew.bat assembleDebug
adb install -r app\build\outputs\apk\debug\app-debug.apk
```

La URL del backend está fijada en `android/app/build.gradle`:

```gradle
def apiBase = "https://rsanrod1.upv.edu.es"
```

Si trabajas con un backend local, cambia esa línea y recompila. El login ya no
tiene campo “Servidor”.

Para el nodo BLE necesitas:

- Bluetooth y ubicación activados.
- Permisos de Bluetooth, ubicación y notificaciones.
- El sensor vinculado desde **Mi sensor**.
- El interruptor de envío automático activado.

El servicio `SeguimientoSensorService` escanea, obtiene GPS, guarda en una cola
persistente y reintenta si falla la red.

---

## 6. Base de datos

### Tablas principales

| Tabla | Contenido |
|---|---|
| `USUARIO`, `ROLES` | Cuentas, hash bcrypt, rol y estado. |
| `CONTAMINANTE`, `UMBRAL` | Catálogo y colores/categorías. |
| `NODO_SENSOR` | Sensores BLE: `uuid`, `major`, nombre, dueño, estado. |
| `MEDICION` | Valor bruto, valor calibrado, fecha, GPS y nodo. |
| `ESTACION_OFICIAL`, `MEDICION_OFICIAL` | Datos oficiales separados de los portadores. |
| `NOTIFICACION` | Avisos por usuario. |
| `COMUNICACION_HILO`, `COMUNICACION_MENSAJE`, `COMUNICACION_OCULTA` | Chat/incidencias usuario ↔ administración. |

### Scripts

| Archivo | Uso |
|---|---|
| `bd/plesk/schema.sql` | Esquema completo. |
| `bd/plesk/seed.sql` | Roles, usuarios demo, contaminantes, umbrales y mediciones de ejemplo. |
| `bd/plesk/estaciones_oficiales.sql` | Estaciones oficiales y sus series. |
| `bd/plesk/seed_datos_gandia.sql` | Datos adicionales de Gandia y Playa de Gandia. **Aditivo.** |
| `bd/plesk/alter_*.sql` | Migraciones para bases de datos ya creadas. |

> **Cuidado:** `seed.sql` borra y recrea notificaciones y comunicaciones de
> demo. No lo ejecutes sobre una base de producción con datos reales. Para
> ampliar datos usa `seed_datos_gandia.sql`.

---

## 7. Cómo funciona una medición

1. El nodo mide O3 y emite un iBeacon:
   - `uuid` + `major` identifican el nodo.
   - `minor` lleva la medida: `round(O3_ppm × 100)`.
2. La app escanea el beacon, obtiene la posición GPS y envía:

   ```json
   {
     "uuid": "45505347-2D47-5449-202D-4F3320202020",
     "major": 1,
     "minor": 250,
     "fecha_hora": "2026-12-11 10:30:00",
     "latitud": 38.99646,
     "longitud": -0.16603
   }
   ```

   con cabecera `Authorization: Bearer <token>`.

3. El servidor:
   - Comprueba que el nodo pertenece al usuario y está activo.
   - Convierte la medida a la unidad del contaminante.
   - Aplica un **EMA** (media móvil exponencial, α = 0,3) por nodo y
     contaminante.
   - Guarda `valor` (bruto) y `valor_calibrado`.
   - Actualiza la última comunicación del nodo.

4. El mapa, el detalle, los recorridos y los informes muestran el valor
   calibrado; el bruto queda para auditoría.

### Estaciones oficiales

Las estaciones oficiales no se mezclan con los nodos de usuario:

- Se guardan en `ESTACION_OFICIAL` / `MEDICION_OFICIAL`.
- En el mapa se muestran con aro morado y leyenda propia.
- No se suavizan con EMA: son datos ya publicados.
- Los datos actuales son una carga de demo/seed, no una integración en vivo.

---

## 8. API REST

Todas las rutas van bajo `/api`. Las protegidas usan:

```http
Authorization: Bearer <token>
```

### Autenticación y cuenta

| Método | Ruta | Uso |
|---|---|---|
| POST | `/api/registro` | Alta con `nombre`, `apellidos`, `email`, `password`, `id_nodo`. |
| GET/POST | `/api/confirmar-correo` | Confirmar cuenta con token. |
| POST | `/api/recuperar` | Solicitar recuperación de contraseña. |
| POST | `/api/restablecer` | Elegir contraseña nueva. |
| POST | `/api/login` | Iniciar sesión; devuelve JWT. |
| POST | `/api/logout` | Cerrar sesión. |
| GET | `/api/sesion` | Validar token y obtener usuario. |
| PUT | `/api/perfil` | Editar perfil. |
| DELETE | `/api/cuenta` | Borrar la propia cuenta. |
| GET/POST/PUT/DELETE | `/api/usuarios...` | Gestión de usuarios (admin). |
| GET/POST | `/api/notificaciones...` | Avisos y marcado como leído. |
| POST | `/api/incidencias` | Crear incidencia/consulta. |

### Mapa y recorridos

| Método | Ruta | Uso |
|---|---|---|
| GET | `/api/mapa` | Puntos portadores + oficiales. |
| GET | `/api/mapa/zona/{id}` | Detalle e histórico de un nodo. |
| GET | `/api/mapa/estacion/{id}` | Detalle e histórico de una estación. |
| GET | `/api/recorridos` | Recorridos por día; tramos separados por nodo. |
| GET | `/api/recorridos/dias` | Días con recorridos. |

### Sensores y mediciones

| Método | Ruta | Uso |
|---|---|---|
| GET | `/api/mi-sensor` | Estado del sensor del usuario. |
| POST | `/api/mi-sensor/vincular` | Vincular por `uuid` + `major`. |
| DELETE | `/api/mi-sensor` | Desvincular. |
| POST | `/api/mediciones` | Ingesta de una medición BLE. |
| GET/POST/PUT/DELETE | `/api/nodos...` | CRUD de sensores (admin). |
| GET | `/api/nodos/contaminantes` | Catálogo de contaminantes. |

### Informes y comunicaciones

| Método | Ruta | Uso |
|---|---|---|
| GET | `/api/informes` | Informe por zona, radio y fechas. |
| DELETE | `/api/informes/mediciones/{id}` | Borrar una medición (admin). |
| GET/POST | `/api/comunicaciones` | Listar/crear hilos. |
| GET | `/api/comunicaciones/{id}` | Ver hilo y mensajes. |
| POST | `/api/comunicaciones/{id}/mensajes` | Responder. |
| DELETE | `/api/comunicaciones/{id}` | Quitar de la bandeja. |

---

## 9. Funcionalidades

### Usuario / portador

- Registro, login, recuperación de contraseña y perfil.
- Mapa con puntos portadores y estaciones oficiales.
- Detalle de zona con valor, unidad, categoría, fecha e histórico.
- Vincular/desvincular el nodo BLE.
- Envío automático en segundo plano con GPS y cola persistente.
- Historial de mediciones por día.
- Recorridos con trazado, distancia y mediciones.
- Avisos y notificaciones.
- Incidencias/chat con administración.
- Eliminar la propia cuenta.

### Administrador

- Panel de usuarios, sensores y mediciones.
- Actividad por usuario: recorridos, mediciones y sensor.
- Informes por zona y fecha, con tabla, gráfico y PDF (web).
- Filtro de informes por contaminante para que las unidades sean comparables.
- Comunicaciones a uno, varios o todos los usuarios (web).
- Gestión de incidencias.
- Resumen del estado de la plataforma.

### Técnico

- Consulta y mantenimiento de sensores.
- Acceso a la actividad de la plataforma.

---

## 10. Tests

### Backend PHP

```powershell
Get-ChildItem servidor/tests/*Test.php | ForEach-Object {
  & C:\xampp\php\php.exe $_.FullName
}
```

Cubren autenticación, mapa, recorridos, notificaciones, sensores,
administración, ingesta, estaciones oficiales y calibración.

### Android

```powershell
cd android
.\gradlew.bat test
```

Cubren validadores, JWT, sesión, respuestas HTTP, rol, mapa, beacons,
calibración del halo y modelos de administración.

### Web

```powershell
node --test "Pagina web/js/logicaProxy.test.mjs"
```

---

## 11. Despliegue en Plesk

- Hosting: `https://rsanrod1.upv.edu.es`
- Panel: `https://fsanpra.upv.edu.es:8443`
- Rama de despliegue: `conexion-plesk` (contiene la web en la raíz y la API
  como `api/` + `src/`).
- Flujo:
  1. Integrar el código en `correcciones-finales`.
  2. Generar/actualizar `conexion-plesk`.
  3. En Plesk → Git → **Pull now**.
  4. En Plesk → Git → **Deploy now**.
- No se despliegan `develop` ni `main` directamente a Plesk.
- `servidor/config.php` de producción no se versiona con secretos; se configura
  en el hosting o con variables de entorno.

---

## 12. Cómo contribuir

1. Crea una rama desde `develop`:
   ```powershell
   git checkout develop
   git pull
   git checkout -b feature/mi-cambio
   ```
2. Respeta las capas del backend:
   - `communication` no escribe SQL.
   - `business_logic` no conoce HTTP.
   - `database` solo contiene acceso a datos.
3. Añade o actualiza tests.
4. No subas:
   - contraseñas reales,
   - `config.php` de producción,
   - keystores `.jks`,
   - APKs,
   - artefactos de `build/`.
5. Haz commits pequeños y con mensaje claro.
6. Abre una Pull Request hacia `develop`.

### Dónde tocar según la tarea

| Quiero... | Dónde |
|---|---|
| Añadir/modificar un endpoint | `servidor/src/communication` + `Logica` + repositorio |
| Cambiar una regla de negocio | `servidor/src/business_logic/Logica.php` |
| Cambiar una consulta SQL | `servidor/src/database` |
| Cambiar el mapa web | `Pagina web/js/mapa.js` |
| Cambiar una pantalla Android | `android/app/src/main/java/.../ui` |
| Cambiar el servicio BLE | `android/.../sensor/SeguimientoSensorService.java` |
| Añadir datos demo | `bd/plesk/` (script aditivo) |

---

## 13. Problemas frecuentes

| Síntoma | Causa probable / solución |
|---|---|
| La app no conecta | Comprueba que `BuildConfig.API_BASE` apunta al servidor correcto. |
| 401 “sesión no válida” | Token caducado; vuelve a iniciar sesión. |
| El mapa no muestra puntos | Faltan datos en `MEDICION` o el nodo está inactivo. |
| El sensor no envía | Bluetooth/ubicación/permisos, sensor no vinculado o envío apagado. |
| No llega el correo | Revisa `correo_modo`/SMTP en la configuración del servidor y spam. |
| La web local no carga datos | Web y API deben servirse desde el mismo origen. |
| El informe no muestra el diagrama | No hay mediciones del contaminante elegido. |
| Plesk no actualiza | Haz Pull now y después Deploy now en la rama `conexion-plesk`. |

---

## 14. Alcance y limitaciones

- **H7 / pantalla “Aprender” o información ampliada**: fuera de esta entrega.
- **Datos oficiales**: son una carga de demo/seed; no hay integración en vivo
  con la API de la Generalitat.
- **Calibración**: el EMA reduce variabilidad, pero no sustituye una calibración
  metrológica con patrones certificados.
- **Informes en app**: la app muestra tabla, resumen y gráfico; la exportación
  PDF está implementada en la web.
- **Comunicaciones masivas**: la web permite avisos a uno/varios/todos; en la
  app el usuario usa el chat de incidencias.
- **Plataforma**: app Android; no hay app iOS.
- **Nodo**: prototipo docente, no un producto industrial certificado.

---

## 15. Documentación adicional

- [`doc/H8_Requisitos.md`](doc/H8_Requisitos.md) — requisitos, alcance y
  trazabilidad.
- [`doc/H4_Calibracion.md`](doc/H4_Calibracion.md) — EMA y valores
  bruto/calibrado.
- [`doc/H18_Android_MiSensor.md`](doc/H18_Android_MiSensor.md) — sensor en
  Android.
- [`bd/README.md`](bd/README.md) — scripts SQL y despliegue de base de datos.
- [`android/README.md`](android/README.md) — notas específicas de Android.
- [`Agentes_IA/`](Agentes_IA/) — contexto de diseño usado por los agentes.

---

**QuéAire · Grupo 1 · Proyecto de Biometría · UPV**
