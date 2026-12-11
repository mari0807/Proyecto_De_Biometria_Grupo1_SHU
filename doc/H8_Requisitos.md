# QuéAire — Documento de requisitos del producto

| | |
|---|---|
| **Producto** | QuéAire — monitorización ciudadana de la calidad del aire |
| **Grupo** | Grupo 1 — Proyecto de Biometría (UPV) |
| **Versión** | 1.0 |
| **Fecha** | 11/12/2026 |
| **Estado** | Validado para el cierre del Sprint 2 |
| **Historias relacionadas** | H8 (este documento), H6 (carcasa), H1–H5, H16–H19, H25–H27, H30 |

---

## Índice

1. [Propósito del documento](#1-propósito-del-documento)
2. [Problema y oportunidad](#2-problema-y-oportunidad)
3. [Público objetivo y roles](#3-público-objetivo-y-roles)
4. [Alcance del producto](#4-alcance-del-producto)
5. [Requisitos funcionales](#5-requisitos-funcionales)
6. [Requisitos no funcionales](#6-requisitos-no-funcionales)
7. [Reglas de negocio](#7-reglas-de-negocio)
8. [Arquitectura y datos](#8-arquitectura-y-datos)
9. [Trazabilidad con el backlog](#9-trazabilidad-con-el-backlog)
10. [Validación de los requisitos](#10-validación-de-los-requisitos)
11. [Control de cambios](#11-control-de-cambios)
12. [Aprobación](#12-aprobación)

---

## 1. Propósito del documento

Este documento describe **qué necesita el producto y por qué**, antes de explicar cómo
se implementa. Sirve para:

- Alinear al equipo con las necesidades reales de los usuarios.
- Validar que el desarrollo va en la dirección correcta.
- Dejar explícito **qué entra y qué no entra** en el alcance.
- Servir de referencia para aceptar o rechazar una funcionalidad.

No es un manual de usuario ni una especificación técnica: los detalles de diseño están
en `Agentes_IA/` y en el código.

---

## 2. Problema y oportunidad

La calidad del aire se suele consultar en estaciones oficiales, que son pocas, están
separadas entre sí y publican datos agregados. Eso deja sin información las calles y
zonas concretas por las que se mueve una persona, y no permite comparar lo que se respira
en un punto con lo que se respira en otro.

**Problema:** un ciudadano no dispone de una forma sencilla de medir y visualizar la
calidad del aire en sus propios recorridos, ni de mezclar sus mediciones con las de las
estaciones oficiales.

**Oportunidad:** un nodo sensor de bajo coste que emite por BLE, junto con una app
Android y una web, permite:

- Llevar el sensor encima y medir mientras se camina o se pedalea.
- Ver en un mapa los puntos medidos por la comunidad y las estaciones oficiales.
- Consultar el histórico por zona, por recorrido y por sensor.
- Detectar sensores inactivos y avisar al portador.

---

## 3. Público objetivo y roles

| Rol | Quién es | Qué necesita |
|---|---|---|
| **Ciudadanía / visitante** | Persona sin cuenta | Ver el mapa y entender los niveles de calidad del aire. |
| **Portador (`cliente`)** | Usuario registrado con un nodo | Vincular su sensor, medir automáticamente, ver su historial, sus recorridos y sus notificaciones. |
| **Técnico (`tecnico`)** | Personal de soporte | Gestionar sensores y revisar la actividad de la plataforma. |
| **Administrador (`admin`)** | Responsable de la plataforma | Gestionar usuarios, sensores y mediciones; supervisar el sistema y generar informes. |
| **Equipo del proyecto / evaluadores** | Docentes y desarrollo | Validar requisitos, trazabilidad y funcionamiento de la demo. |

La misma cuenta funciona en la web y en la app Android (una única base de datos).

---

## 4. Alcance del producto

### 4.1 Dentro del alcance

- Web pública con mapa, leyenda, detalle de zona e histórico.
- App Android con mapa, detalle de zona, perfil e historial.
- Registro, inicio de sesión, cierre de sesión, recuperación de contraseña y perfil
  (web y app).
- Nodo sensor basado en Arduino con sensor de O3 y emisión BLE tipo iBeacon.
- Carcasa que protege el conjunto sensor + batería + módulo y deja pasar el aire (H6).
- Vinculación del nodo a la app y envío automático de mediciones al servidor.
- Ingesta en servidor con validación, conversión de unidades y suavizado EMA (H4).
- Estaciones oficiales de la Generalitat Valenciana integradas en el mapa.
- Historial de mediciones del portador, recorridos y notificaciones.
- Panel de administración: usuarios, sensores, mediciones, informes, actividad y
  resumen del sistema.
- Eliminación de la propia cuenta desde la app.

### 4.2 Fuera del alcance de esta entrega

- **H7 / pantalla “Aprender” o “Información” (Fase 5):** contenido divulgativo
  ampliado. No forma parte de este sprint.
- **Aplicaciones nativas para iOS u otras plataformas.** Solo Android.
- **Ingesta automática de datos oficiales.** Las estaciones oficiales se cargan con
  los datos publicados y un proceso de seed; no hay scraping ni integración en tiempo
  real con la API de la Generalitat.
- **Fabricación industrial o certificación metrológica** del nodo. Es un prototipo
  docente; la calibración es de software (EMA) y no sustituye a un patrón certificado.
- **Comunicaciones avanzadas entre usuarios** (H31): hilos y mensajería completa.
  En esta entrega solo se cubren las notificaciones del sistema (H30).
- **Multi-ciudad, multi-tenant, pagos o suscripciones.**
- **Aprendizaje automático** sobre las series de mediciones.

---

## 5. Requisitos funcionales

Prioridad: **M** = must (imprescindible), **S** = should (deseable), **C** = could
(opcional). La columna *Historia* enlaza con el backlog.

### 5.1 Cuenta y acceso

| ID | Requisito | Prioridad | Historia |
|---|---|---|---|
| RF-01 | Registrarse en la web con nombre, apellidos, correo y contraseña, validando campos y correo duplicado. | M | H9 |
| RF-02 | Registrarse desde la app con las mismas validaciones. | M | H28 |
| RF-03 | Iniciar y cerrar sesión en web y app; la sesión persiste hasta cerrar sesión o caducar. | M | H10, H11, H13, H24 |
| RF-04 | Recuperar la contraseña por correo electrónico desde web y app. | M | H10/H11 |
| RF-05 | Consultar y editar los datos permitidos del propio perfil. | M | H20, H21, H23 |
| RF-06 | Eliminar la propia cuenta desde la app, con confirmación y borrado de sus datos asociados. | S | H27 |
| RF-07 | El correo de confirmación y el de recuperación se envían **desde el servidor** (SMTP); la app nunca envía correo directamente. | M | H9 |

### 5.2 Mapa y datos públicos

| ID | Requisito | Prioridad | Historia |
|---|---|---|---|
| RF-08 | Ver en la web un mapa con los puntos de medición y una leyenda de niveles. | M | H12 |
| RF-09 | Ver en la app un mapa con los puntos de medición y una leyenda de niveles. | M | H15 |
| RF-10 | Distinguir visualmente los puntos **portadores** de las **estaciones oficiales** (color/aro y leyenda). | M | H1 |
| RF-11 | Abrir el detalle de una zona o punto con valor, unidad, fecha/hora, categoría y color. | M | H13, H17 |
| RF-12 | Consultar el histórico de una zona o punto (web y app). | M | H16, H17 |
| RF-13 | Ver la procedencia del dato: nodo portador o estación oficial (con su fuente). | M | H1 |
| RF-14 | Si no hay datos de una zona, indicarlo de forma clara. | M | H13/H17 |
| RF-15 | Mostrar la posición del usuario en el mapa y permitir recentrar la vista. | S | H26 |

### 5.3 Nodo sensor y mediciones

| ID | Requisito | Prioridad | Historia |
|---|---|---|---|
| RF-16 | El nodo mide O3 y emite la medida por BLE en el campo `minor` del iBeacon; su identidad es `(uuid, major)`. | M | H5 |
| RF-17 | La carcasa permite llevar juntos sensor, batería y módulo, resiste lluvia ligera y golpes, y deja pasar el aire. | M | H6 |
| RF-18 | Vincular y desvincular el nodo a la app mediante escaneo BLE. | M | H19 |
| RF-19 | Consultar si el sensor está vinculado, enchufado, midiendo y cuál fue su última medición. | M | H18 |
| RF-20 | Enviar mediciones automáticamente al servidor mientras el sensor está vinculado y la app en segundo plano, con GPS y cola persistente si falla la red. | M | H2/H5 |
| RF-21 | Rechazar mediciones de nodos que no pertenecen al usuario o que no están activos. | M | H2/H5 |
| RF-22 | Guardar valor bruto y valor calibrado (EMA α = 0,3) y usar el calibrado en mapa, detalle, recorridos e informes. | M | H4 |
| RF-23 | Convertir la medida del nodo a la unidad del contaminante antes de guardarla. | M | H2/H5 |
| RF-24 | Consultar el historial de mediciones propias ordenado por día, con media, mínimo y máximo. | M | H25 |
| RF-25 | Consultar los recorridos propios con trazado, distancia y mediciones asociadas. | M | H3 |
| RF-26 | Recibir una notificación si el sensor deja de enviar datos y que se resuelva al volver a medir. | S | H30 |

### 5.4 Administración

| ID | Requisito | Prioridad | Historia |
|---|---|---|---|
| RF-27 | Solo un administrador autenticado puede acceder al panel de administración. | M | H14 |
| RF-28 | Listar usuarios y consultar su información básica; crear usuarios y asignarles sensor. | M | H14 |
| RF-29 | Crear, editar y desactivar nodos sensores, y consultar los contaminantes disponibles. | M | H27 |
| RF-30 | Consultar, filtrar y eliminar mediciones desde el panel. | M | H27 |
| RF-31 | Consultar informes y actividad reciente (recorridos, mediciones, sensores). | M | H27 |
| RF-32 | Ver un resumen del sistema: usuarios, nodos activos/inactivos y volumen de mediciones. | M | H14 |

---

## 6. Requisitos no funcionales

| ID | Requisito | Cómo se cumple |
|---|---|---|
| RNF-01 | **Seguridad de credenciales.** Contraseñas con hash bcrypt; nunca en texto plano. | Backend y seeds. |
| RNF-02 | **Autorización por rol.** Cada operación comprueba el rol y la propiedad del recurso. | Capa de lógica + JWT. |
| RNF-03 | **Sesión sin estado.** Token JWT con caducidad efectiva de 12 h. | `servidor/public/index.php`. |
| RNF-04 | **Persistencia.** Usuarios, nodos, mediciones, notificaciones y estaciones sobreviven a reinicios. | MySQL/MariaDB en Plesk. |
| RNF-05 | **Integridad.** No se duplican mediciones con la misma clave `(nodo, contaminante, fecha/hora)`. | Restricción y comprobación en lógica. |
| RNF-06 | **Arquitectura en capas.** `communication → business_logic → database`, sin SQL en la comunicación ni HTTP en la lógica. | Tests de arquitectura. |
| RNF-07 | **Responsive.** La web se adapta a móvil, tablet y escritorio. | CSS y pruebas manuales. |
| RNF-08 | **Tolerancia a fallos de red.** La app encola mediciones y reintenta; no pierde datos si no hay cobertura. | Cola persistente + servicio en primer plano. |
| RNF-09 | **Privacidad.** Un portador solo ve sus mediciones y recorridos; no puede modificar datos de otro. | Comprobaciones de propiedad. |
| RNF-10 | **Unidades coherentes.** Se muestra siempre la unidad del contaminante (ppb, ppm o µg/m³). | Conversión y metadatos de contaminante. |
| RNF-11 | **Mantenibilidad.** Lógica cubierta por tests automáticos y documentación de las decisiones. | Suite PHP + documentos `doc/`. |
| RNF-12 | **Compatibilidad.** App Android sobre APIs soportadas; web en navegadores actuales. | Build Android + pruebas en dispositivo. |
| RNF-13 | **Rendimiento percibido.** El mapa responde con los puntos disponibles sin bloquear la interfaz. | Consultas agregadas y pintado asíncrono. |

---

## 7. Reglas de negocio

1. **Identidad del nodo:** `(uuid, major)` identifica un nodo. El `minor` transporta la
   medida; no identifica al nodo.
2. **Propiedad:** solo el usuario propietario de un nodo puede enviar mediciones con él.
   El administrador y el técnico pueden gestionar nodos, pero la ingesta automática es
   del portador.
3. **Unidades:** el nodo entrega O3 en ppm × 100. El servidor convierte a la unidad del
   contaminante (ppb = ×10, ppm = ÷100, µg/m³ ≈ ×19,6) antes de guardar.
4. **Calibración:** se aplica un EMA por nodo y contaminante con α = 0,3. La primera
   medición usa el valor bruto. Se conservan bruto y calibrado; la interfaz muestra el
   calibrado y la categoría/color se calcula con él.
5. **Estaciones oficiales:** son datos ya publicados; no se suavizan ni se mezclan con
   la propiedad de un usuario. Se identifican como `origen = oficial`.
6. **Notificaciones:** se genera una notificación cuando un nodo deja de comunicar; se
   evita duplicarla y se marca resuelta cuando vuelve a medir.
7. **Borrado de cuenta:** elimina la cuenta y sus datos asociados; las mediciones
   históricas de estaciones oficiales no se ven afectadas.

---

## 8. Arquitectura y datos

```
Nodo Arduino --BLE/iBeacon--> App Android --POST JSON--> API PHP --> MySQL
                                                          ^
                                              Web (GUI -> LogicaProxy)
```

- **Nodo:** Arduino + sensor de O3 + módulo BLE; emite iBeacon periódicamente.
- **App Android:** escaneo BLE, GPS, cola persistente, servicio en primer plano,
  pantallas de mapa, sensor, historial, perfil y administración.
- **Backend PHP:** capas `communication → business_logic → database`; API REST con JWT.
- **Web:** HTML/CSS/JS que consume la API a través de `LogicaProxy`.
- **Base de datos:** `USUARIO`, `ROLES`, `CONTAMINANTE`, `UMBRAL`, `NODO_SENSOR`,
  `MEDICION`, `NOTIFICACION`, `ESTACION_OFICIAL`, `MEDICION_OFICIAL` y tablas de
  comunicaciones.

Tablas y migraciones relevantes:

- `bd/plesk/schema.sql` — esquema desplegado.
- `bd/plesk/seed.sql` — datos de demo.
- `bd/plesk/estaciones_oficiales.sql` — estaciones y mediciones oficiales.
- `bd/plesk/alter_calibracion.sql` — columna `valor_calibrado`.

---

## 9. Trazabilidad con el backlog

| Historia | Requisito(s) | Estado |
|---|---|---|
| H1 — Datos reales en web y app | RF-08, RF-10, RF-13 | Hecho |
| H2/H5 — Registro, login y envío de mediciones | RF-01, RF-16, RF-20, RF-21, RF-23 | Hecho |
| H3 — Historial y recorridos | RF-25 | Hecho |
| H4 — Calibración | RF-22 | Hecho |
| H5 — Medir automáticamente | RF-16, RF-20 | Hecho |
| H6 — Carcasa del sensor | RF-17 | Hecho (carcasa física validada por el equipo) |
| H8 — Requisitos | Este documento | Hecho |
| H9–H11 — Registro, login y recuperación | RF-01, RF-03, RF-04, RF-07 | Hecho |
| H12–H17 — Mapas y detalle de zona | RF-08, RF-09, RF-11, RF-12, RF-14 | Hecho |
| H18/H19 — Estado y vinculación del sensor | RF-18, RF-19 | Hecho |
| H20/H21/H23 — Perfil | RF-05 | Hecho |
| H25 — Mediciones propias | RF-24 | Hecho |
| H26 — Situarme en el mapa | RF-15 | Hecho |
| H27 — Gestión admin y borrado de cuenta | RF-06, RF-29, RF-30, RF-31 | Hecho |
| H30 — Notificaciones | RF-26 | Hecho |
| H7 — Aprender / información | — | Fuera de alcance |
| H31 — Comunicaciones avanzadas | — | Fuera de alcance |

---

## 10. Validación de los requisitos

Cada requisito se valida con al menos una de estas vías:

- **Tests automáticos** del backend (`servidor/tests/`): autenticación, mapa,
  recorridos, notificaciones, sensores, administración, ingesta, estaciones oficiales y
  calibración.
- **Pruebas en dispositivo Android** con los usuarios de demo (`admin`, `tecnico`,
  `cliente`): vinculación BLE, envío automático, mapa, historial, perfil y borrado de
  cuenta.
- **Pruebas en producción** (`https://rsanrod1.upv.edu.es`): web, API y base de datos
  Plesk, incluidas estaciones oficiales y notificaciones.
- **Validación física de la carcasa** (H6): el equipo comprueba que el conjunto sensor +
  batería + módulo queda protegido, resiste lluvia ligera y golpes, y permite el paso de
  aire.
- **Revisión documental** de este documento y de `doc/H4_Calibracion.md`,
  `doc/H18_Android_MiSensor.md` y la documentación del Sprint 1.

Condición de aceptación global: el producto se considera válido si un portador puede
registrarse, vincular su nodo, medir, ver sus datos y recibir avisos; un administrador
puede gestionar usuarios, nodos y mediciones; y cualquier visitante puede interpretar el
mapa y el detalle de una zona.

---

## 11. Control de cambios

| Versión | Sprint | Cambios |
|---|---|---|
| 0.1 | Sprint 0 | Borrador inicial: problema, público y funcionalidades principales. |
| 0.2 | Sprint 1 | Se añaden registro/login web y app, mapa, perfil y persistencia. |
| 0.3 | Sprint 2 | Datos reales, estaciones oficiales, ingesta automática, calibración EMA, notificaciones, administración y borrado de cuenta. |
| 1.0 | Cierre Sprint 2 | Revisión final, alcance explícito (H7 y H31 fuera) y trazabilidad con el backlog. |

Este documento se actualiza cuando cambian los requisitos; la versión y la fecha de la
cabecera reflejan el último cambio aceptado.

---

## 12. Aprobación

| Rol | Nombre | Fecha |
|---|---|---|
| Responsable de producto | Grupo 1 | 11/12/2026 |
| Validación docente | — | Pendiente de revisión |

La validación final se realiza tras leer el documento y comprobar que el producto
descrito coincide con el comportamiento observable en web, app y API.
