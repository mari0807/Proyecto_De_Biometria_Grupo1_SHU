# QuéAire — Historias de usuario (Sprint 4 y Product Backlog)

| | |
|---|---|
| **Producto** | QuéAire — monitorización ciudadana de la calidad del aire |
| **Grupo** | Grupo 1 — Proyecto de Biometría (UPV) |
| **Versión** | 1.1 |
| **Fecha** | 29/12/2026 |
| **Relación** | Continúa la numeración de `doc/H8_Requisitos.md` (H1–H31) y del tablero de Trello |
| **Estado** | Propuesta consolidada para Sprint 4 y Product Backlog |

---

## Índice

1. [Criterios de selección](#1-criterios-de-selección)
2. [Resumen](#2-resumen)
3. [Sprint 4](#3-sprint-4)
   - [H44 - Medir, vincular y consultar el recorrido de mi sensor](#h44---medir-vincular-y-consultar-el-recorrido-de-mi-sensor)
   - [H7 - Consultar cómo usar el sistema](#h7---consultar-cómo-usar-el-sistema)
   - [H32 - Filtrar las capas y los puntos del mapa](#h32---filtrar-las-capas-y-los-puntos-del-mapa)
   - [H33 - Comparar mi sensor con la estación oficial más cercana](#h33---comparar-mi-sensor-con-la-estación-oficial-más-cercana)
   - [H34 - Recibir avisos cuando una zona supera un umbral](#h34---recibir-avisos-cuando-una-zona-supera-un-umbral)
   - [H35 - Entender el índice de calidad y los consejos](#h35---entender-el-índice-de-calidad-y-los-consejos)
   - [H36 - Buscar una ubicación en el mapa](#h36---buscar-una-ubicación-en-el-mapa)
   - [H37 - Descargar mis mediciones e informes](#h37---descargar-mis-mediciones-e-informes)
   - [H38 - Compartir el estado de una zona](#h38---compartir-el-estado-de-una-zona)
4. [Product Backlog](#4-product-backlog)
   - [H39 - Consultar mi exposición acumulada en los recorridos](#h39---consultar-mi-exposición-acumulada-en-los-recorridos)
   - [H40 - Datos oficiales sincronizados automáticamente](#h40---datos-oficiales-sincronizados-automáticamente)
   - [H41 - Recibir un resumen semanal por correo](#h41---recibir-un-resumen-semanal-por-correo)
   - [H42 - Notificar incidencias ambientales en una zona](#h42---notificar-incidencias-ambientales-en-una-zona)
   - [H43 - Planificar una ruta con menor exposición](#h43---planificar-una-ruta-con-menor-exposición)
5. [Fuera de alcance](#5-fuera-de-alcance)
6. [Pendientes de decisión sobre el tablero](#6-pendientes-de-decisión-sobre-el-tablero)
7. [Consolidación del Sprint Backlog](#7-consolidación-del-sprint-backlog)

---

## 1. Criterios de selección

Las historias siguen el formato del tablero de Trello (`Hn - Título`, `Como <rol>, quiero…, para…`,
checklist de criterios de aceptación y descomposición en tareas `Hn-T1`, `Hn-T2`, …) y respetan:

- **Roles existentes:** ciudadano/visitante, portador (`cliente`), técnico y administrador (`doc/H8_Requisitos.md:67`).
- **Arquitectura en capas:** `communication → business_logic → database`, sin SQL en `communication` ni HTTP en `business_logic` (`RNF-06`).
- **Reglas de negocio:** identidad `(uuid, major)`, EMA α = 0,3, datos oficiales sin suavizar, propiedad de las mediciones y unidades coherentes (`doc/H8_Requisitos.md:195`).
- **Reutilización del código actual:** `/api/mapa`, `/api/mapa/zona/{id}`, `/api/mapa/estacion/{id}`, `/api/recorridos`, `/api/notificaciones`, `/api/mediciones`, `/api/informes`, `CapaCalor`, `graficaEvolucion`, Nominatim (ya integrado en `adminInformes.js`) e infraestructura SMTP.
- **Alcance docente:** sin fabricación industrial, certificación metrológica, iOS, multi-tenant ni aprendizaje automático.

---

## 2. Resumen

| ID | Historia | Rol | Etiquetas | Esfuerzo | Destino | Aporte al proyecto | Decisión |
|---|---|---|---|---|---|---|---|
| **H44** | Medir, vincular y consultar el recorrido de mi sensor *(definitiva)* | portador | Web, App, Backend, BD | M | Sprint 4 | Cierra el ciclo real nodo BLE → vínculo → ingesta → EMA → mapa y recorridos; es la condición de aceptación global (`doc/H8_Requisitos.md:284`). | **Incluir** |
| **H7** | Consultar cómo usar el sistema *(reactivar)* | portador | Web, App, Documentación | M | Sprint 4 | Reduce soporte y explica sensor, EMA y límites para usar H44 sin fallos. | **Incluir** (ligada a H44) |
| **H32** | Filtrar las capas y los puntos del mapa | ciudadano | Web, App, Backend | S | Sprint 4 | Permite consultar solo lo relevante por contaminante, origen y fecha sobre datos reales. | Incluir |
| **H33** | Comparar mi sensor con la estación oficial más cercana | portador | Web, App, Backend | S | Sprint 4 | Contrasta el nodo propio con la red oficial sin mezclar unidades ni suavizar los datos oficiales. | Incluir (alto valor) |
| **H34** | Recibir avisos cuando una zona supera un umbral | portador | Backend, BD, Web, App | M | Sprint 4 | Pasa de consulta pasiva a aviso proactivo aprovechando `NOTIFICACION.tipo='suscripcion'`. | Incluir si se acepta la migración |
| **H35** | Entender el índice de calidad y los consejos | ciudadano | Web, App | S | Sprint 4 | Traduce la escala para público no técnico y enlaza con H7. | Incluir (coste bajo) |
| **H36** | Buscar una ubicación en el mapa | ciudadano | Web, App | S | Sprint 4 | Acceso directo a un lugar concreto reutilizando Nominatim. | Incluir (coste bajo) |
| **H37** | Descargar mis mediciones e informes | portador | Web, App, Backend | M | Sprint 4 | Portabilidad de datos y cierra la limitación de PDF solo en web (`README.md:527-528`). | Incluir o diferir (M) |
| **H38** | Compartir el estado de una zona | ciudadano | Web, App | S | Sprint 4 | Difunde el estado de una zona sin exponer datos de terceros. | Incluir (coste bajo) |
| **H39** | Consultar mi exposición acumulada en los recorridos | portador | Web, App, Backend | S | Product Backlog | Añade una estimación de exposición a los recorridos de H44, no solo distancia. | Diferir (depende de H44) |
| **H40** | Datos oficiales sincronizados automáticamente | administrador | Backend, BD | M/L | Product Backlog | Elimina la carga manual y mejora la frescura de las estaciones oficiales. | Diferir (cron en Plesk) |
| **H41** | Recibir un resumen semanal por correo | portador | Backend | M | Product Backlog | Información pasiva reutilizando la infraestructura SMTP existente. | Diferir |
| **H42** | Notificar incidencias ambientales en una zona | portador / administrador | Web, App, Backend, BD | M | Product Backlog | Aporta contexto cualitativo contrastable con las mediciones. | Diferir |
| **H43** | Planificar una ruta con menor exposición *(spike)* | ciudadano | Web, Backend | L | Product Backlog | Diferenciador con red viaria, de mayor riesgo y esfuerzo. | Spike en Backlog |

---

## 3. Sprint 4

### H44 - Medir, vincular y consultar el recorrido de mi sensor

`Como portador, quiero encender mi nodo, vincularlo al móvil, ver sus mediciones calibradas y consultar mis recorridos, para controlar mi exposición real con un sistema que funciona de principio a fin.`

**Criterios de aceptación**

*Vínculo y estado del sensor*
- [ ] Puedo buscar sensores BLE cercanos compatibles y ver los encontrados por `(uuid, major)` (`BleSensorScanner.java`, `IBeaconParser.java`).
- [ ] Puedo elegir el mío, vincularlo y recibir confirmación; si falla, veo el motivo (nodo no registrado, inactivo o vinculado a otra cuenta, `Logica.php:1642-1707`).
- [ ] Antes de vincularlo, el nodo no envía mediciones a mi cuenta y puedo desvincularlo cuando quiera (`ApiMiSensor.php`).
- [ ] En «Mi sensor» veo si está vinculado, enchufado y la última medición con contaminante, valor, unidad, fecha y categoría, con aviso claro si está desconectado (`MiSensorActivity.java`).

*Medición, envío y avisos*
- [ ] Al encenderlo, el nodo mide O3 automáticamente y emite `minor = round(O3_ppm × 100)` por iBeacon sin configuración ni entrada manual (`HolaMundoIBeacon.ino:242-301`).
- [ ] La app detecta el beacon, obtiene GPS válido y encola la medición con ubicación, fecha UTC, contaminante e identificador del nodo; si falla el GPS o la red, la conserva y reintenta (`SeguimientoSensorService.java`, `ColaMediciones.java`).
- [ ] `POST /api/mediciones` valida sesión, propiedad y estado activo del nodo, rechaza coordenadas `(0,0)` y guarda `valor` y `valor_calibrado` (`ApiMediciones.php`, `Logica.php:1979-2074`).
- [ ] Si el guardado falla o el sensor deja de emitir, recibo un aviso claro que se resuelve al volver a medir (`NOTIFICACION`, `H30`).

*Calibración*
- [ ] La serie mostrada es más estable que la cruda gracias al EMA α = 0,3 y se conserva el valor bruto para auditoría (`Logica.php:2035-2039`, `servidor/tests/CalibracionTest.php`).
- [ ] Queda documentado el tratamiento aplicado, incluidos `M`, `Voffset` y los 60 min de estabilización pendientes de calibrar del firmware (`doc/H4_Calibracion.md`, `HolaMundoIBeacon.ino:34-47`).

*Datos reales en web y app*
- [ ] Las mediciones del nodo real aparecen en el mapa web y en el de la app con ubicación, fecha y hora, contaminante, valor calibrado, unidad y categoría (`UMBRAL`).
- [ ] Se distingue la información de estaciones oficiales de la de sensores de portadores, y los datos oficiales no reciben EMA.

*Mis recorridos (con las correcciones del sprint)*
- [ ] Desde el perfil (web y app) se accede a «Mis recorridos» con mapa, calendario de días con datos y botón «último día» (`recorridosPagina.js:244,354`, `RecorridosActivity.java`).
- [ ] El trazado separa los tramos por nodo sensor, sin unir puntos de sensores distintos (`recorridosPagina.js:156`, `Logica.php:2739-2762`).
- [ ] El mapa y la tabla descartan lecturas con GPS sin fix `(0,0)` (`recorridosPagina.js:112-118`).
- [ ] El filtro por día o periodo muestra el recorrido y la distancia total coherentes con las mediciones listadas (`recorridosPagina.js:96,228-238`, `distancia_total_m`).
- [ ] Cada fila indica nodo, contaminante, valor calibrado, unidad, fecha y coordenadas; si no hay datos, se muestra un mensaje claro.
- [ ] La misma vista funciona para el administrador desde «Actividad» (`?desde=admin&id_usuario=`) sin mezclar datos de otros portadores (RNF-09).

*Validación extremo a extremo*
- [ ] Con el beacon físico encendido y el nodo registrado en `NODO_SENSOR` (`bd/plesk/beacon_mari.sql`), el flujo completo funciona y queda registrado el dispositivo Android, la versión del APK y la fecha de la prueba.

**Descomposición**
- `H44-T1` Verificar el registro del nodo real `(uuid, major)` en `NODO_SENSOR` y la vinculación (`bd/plesk/beacon_mari.sql`, `Logica.php:1642-1707`, `ApiMiSensor.php`).
- `H44-T2` Verificar permisos BLE, escaneo y estado del sensor en `AndroidManifest.xml:12-20`, `BleSensorScanner.java`, `IBeaconParser.java` y `MiSensorActivity.java`.
- `H44-T3` Verificar servicio en primer plano, GPS, cola e ingesta (`SeguimientoSensorService.java`, `ColaMediciones.java`, `ApiMediciones.php`, `Logica.php:1979-2074`).
- `H44-T4` Verificar EMA, documentación y firmware (`Logica.php:2035-2039`, `servidor/tests/CalibracionTest.php`, `doc/H4_Calibracion.md`, `HolaMundoIBeacon.ino`).
- `H44-T5` Corregir y verificar «Mis recorridos» en `recorridosPagina.js`, `Logica.php:2437-2499,2739-2762`, `ApiRecorridos.php`, `RecorridosActivity.java` y `servidor/tests/RecorridosTest.php`.
- `H44-T6` Prueba física extremo a extremo y aviso de desconexión (`H30`, `notificaciones.js`, `NotificacionesActivity.java`).

---

### H7 - Consultar cómo usar el sistema

`Como portador, quiero un manual del sensor y de la aplicación, para usar el sistema correctamente e interpretar los datos con sus limitaciones.`

**Criterios de aceptación**
- [ ] Entiendo cómo crear una cuenta y acceder (incluida la biometría, si está disponible).
- [ ] Entiendo cómo vincular el sensor, colocarlo y cargarlo.
- [ ] Veo ejemplos visuales actualizados de las funciones principales de la app y de la web.
- [ ] Sé interpretar colores, unidades, valor calibrado (EMA α = 0,3) y sus limitaciones (`doc/H4_Calibracion.md`).
- [ ] Encuentro ayuda ante fallos típicos (no conecta, sin datos, batería baja) y un contacto de soporte.
- [ ] El manual se abre desde el perfil (web y app) y desde la leyenda del mapa.

**Descomposición**
- `H7-T1` Guía de uso en la web (`Pagina web/user.html`, `index.html`).
- `H7-T2` Guía de uso en la app (`android/.../ui/PerfilActivity.java`).
- `H7-T3` `doc/Manual_Usuario.md` y ampliación de la tabla de problemas frecuentes (`README.md:505`).

---

### H32 - Filtrar las capas y los puntos del mapa

`Como ciudadano, quiero filtrar los puntos del mapa por contaminante, procedencia y fecha, para consultar solo la información relevante para mí.`

**Criterios de aceptación**
- [ ] Puedo elegir contaminante (catálogo `CONTAMINANTE`), origen (portador / estación oficial / ambos) y categoría de calidad.
- [ ] Puedo limitar la antigüedad de los puntos (últimas 24 h / 7 d / 30 d / todo).
- [ ] Puedo activar o desactivar por separado la capa de calor, los marcadores y las estaciones oficiales.
- [ ] Los filtros se aplican tanto en la web como en la app y la leyenda refleja solo lo visible.
- [ ] Si un filtro deja sin puntos, se muestra un mensaje claro («Sin datos para los filtros elegidos») según RF-14.

**Descomposición** (backend para filtrar datos, capas solo cliente, catálogo local estático)
- `H32-T1` `GET /api/mapa` acepta `contaminante`, `origen`, `categoria` y `desde` validados (`servidor/src/communication/ApiMapa.php`) y aplica un filtrado puro sobre los puntos ya fusionados (`servidor/src/business_logic/Logica.php`), sin tocar SQL ni `RepositorioMediciones`.
- `H32-T2` Catálogo local y consulta UTC en `Pagina web/js/filtrosMapa.js`; `obtenerPuntosMapa(filtros)` en `logicaProxy.js:706`; panel de filtros, switches de capas, leyenda y estado vacío en `user.html`, `user.css` y `mapa.js`.
- `H32-T3` Lógica pura de consulta y capas en `android/.../mapa/FiltrosMapa.java`, panel `FiltrosMapaDialog.java` + `dialog_filtros_mapa.xml`, transporte en `ClienteMapa.java`, leyenda en `LeyendaView.java` y cableado con `cargarSeq` en `MainActivity.java` + `activity_main.xml`.
- `H32-T4` Tests: `servidor/tests/MapaTest.php`, `Pagina web/js/tests/filtrosMapaTest.mjs`, `logicaProxyTest.mjs`, `logicaProxy.test.mjs` y `android/.../mapa/MapaJsonTest.java`.

---

### H33 - Comparar mi sensor con la estación oficial más cercana

`Como portador, quiero ver junto a mi zona la medición de la estación oficial más cercana, para saber si lo que mido es coherente con los datos oficiales.`

**Criterios de aceptación**
- [ ] Al abrir el detalle de un nodo se muestra la estación oficial activa más cercana (si está a menos de 10 km) con nombre, distancia y fuente.
- [ ] Veo ambos valores con sus unidades, categorías y la diferencia absoluta o porcentual.
- [ ] La gráfica incluye las dos series solo si corresponden al mismo contaminante; si no coinciden, se indica y no se mezclan unidades (RNF-10).
- [ ] Si no hay estación dentro del radio, el bloque se oculta sin producir error.
- [ ] Los datos oficiales siguen sin aplicar EMA (regla 5 de `doc/H8_Requisitos.md:208`).

**Descomposición**
- `H33-T1` Ampliar `/api/mapa/zona/{id}` con la estación oficial cercana y su histórico (`ApiMapa.php`, `Logica.php`).
- `H33-T2` Bloque comparativo y gráfica de dos series en `pintarZona()` (`Pagina web/js/mapa.js:387`, `graficaEvolucion` en `:343`).
- `H33-T3` Detalle comparativo en la app (`DetalleZonaBottomSheet.java`, `GraficaEvolucionView.java`).
- `H33-T4` Tests de detalle y estaciones oficiales (`MapaTest.php`, `EstacionesOficialesTest.php`).

---

### H34 - Recibir avisos cuando una zona supera un umbral

`Como portador, quiero guardar mis zonas habituales y recibir un aviso cuando la calidad del aire empeore en ellas, para evitar o planificar mi exposición.`

**Criterios de aceptación**
- [ ] Puedo dar de alta, editar y borrar zonas favoritas (nombre, latitud, longitud, radio y contaminante).
- [ ] Puedo activar alertas por categoría (por ejemplo, «avisar al pasar a Mala o Muy mala») por zona.
- [ ] El servidor genera `NOTIFICACION` con `tipo='suscripcion'` (`bd/plesk/schema.sql:153`) al superar el umbral, sin duplicarla mientras el nivel se mantenga, y la marca resuelta al volver a bajar.
- [ ] El aviso permite abrir directamente el detalle de la zona mediante `id_referencia`.
- [ ] Solo veo y gestiono mis propias zonas y avisos (RNF-09).

**Descomposición**
- `H34-T1` Migración aditiva `bd/plesk/alter_zona_favorita.sql`.
- `H34-T2` Endpoints `/api/zonas-favoritas` y regla de generación/resolución en `Logica.php` y `database/NotificacionRepositorio.php`.
- `H34-T3` Gestión de zonas y avisos en la web (`Pagina web/user.html`, `js/notificaciones.js`, `logicaProxy.js`).
- `H34-T4` Gestión de zonas y avisos en la app (`NotificacionesActivity.java`, `AdaptadorNotificaciones.java`).
- `H34-T5` Tests: `servidor/tests/NotificacionesTest.php`.

---

### H35 - Entender el índice de calidad y los consejos

`Como ciudadano, quiero una etiqueta sencilla de nivel de calidad y consejos según mi perfil, para interpretar los colores sin conocimientos técnicos.`

**Criterios de aceptación**
- [ ] Cada zona muestra categoría y color coherentes con `UMBRAL` (`bd/plesk/schema.sql:75`), calculados sobre el valor calibrado, con unidad y fecha.
- [ ] La recomendación se adapta a público general, niños/mayores y personas con problemas respiratorios.
- [ ] Se explica la diferencia entre valor bruto y calibrado (EMA) y que las estaciones oficiales no se suavizan.
- [ ] La explicación es accesible desde la leyenda del mapa y el detalle de zona en web y app, y enlaza a H7.

**Descomposición** (catálogo solo cliente, sin tocar backend ni BD)
- `H35-T1` Catálogo estático de categorías, consejos por perfil y explicación EMA en `Pagina web/js/guiaCalidad.js` + `logicaProxy.js` y `android/.../mapa/GuiaCalidad.java` (sin cambios de `Logica.php` ni `escalaMapa.js`).
- `H35-T2` Selector local de perfil y tarjeta de consejos en `Pagina web/js/mapa.js`, `LeyendaView.java`, `DetalleZonaBottomSheet.java` y `fragment_detalle_zona.xml`.
- `H35-T3` Destino mínimo de H7 (`doc/Manual_Usuario.md`, `#manual` en `user.html`, `GuiaCalidadDialog.java` y `btn_perfil_manual`) enlazado desde la leyenda y el detalle en web y app.

---

### H36 - Buscar una ubicación en el mapa

`Como ciudadano, quiero buscar una calle o lugar en el mapa, para consultar la calidad del aire de un sitio concreto sin tener que localizarlo a mano.`

**Criterios de aceptación**
- [ ] Un campo de búsqueda devuelve sugerencias y, al elegir una, centra el mapa con el zoom adecuado.
- [ ] Funciona en la web y en la app reutilizando el mismo proveedor ya integrado (Nominatim en `Pagina web/js/adminInformes.js:369`).
- [ ] Si la búsqueda falla o no hay resultados, se muestra un mensaje comprensible y el mapa sigue usable.
- [ ] La búsqueda no rompe los filtros de H32 ni el seguimiento de la propia ubicación (H26).

**Descomposición**
- `H36-T1` Método `buscarUbicacionMapa()` en `Pagina web/js/logicaProxy.js` (Nominatim, sin fetch en la GUI), integración en `mapa.js`, `user.html` y `user.css`, y tests en `Pagina web/js/tests/logicaProxyTest.mjs`.
- `H36-T2` Cliente `android/.../mapa/BuscadorUbicacion.java` y UI en `MainActivity.java`, `activity_main.xml` y `strings.xml`.

---

### H37 - Descargar mis mediciones e informes

`Como portador, quiero exportar mi histórico y los informes de mis zonas, para conservarlos o compartirlos con terceros.`

**Criterios de aceptación**
- [ ] Puedo descargar en CSV y JSON las mediciones de un rango de fechas (valor bruto, valor calibrado, unidad, coordenadas y origen).
- [ ] La exportación respeta la propiedad de los datos: un portador solo exporta los suyos; el administrador puede exportar el informe por zona (`obtenerInformeZona` en `logicaProxy.js:863`).
- [ ] La exportación PDF de informes está disponible también en la app Android (hoy solo en la web, `README.md:527-528`), con resumen, gráfico y tabla.
- [ ] Los ficheros incluyen fecha de generación y filtros aplicados, con escapado correcto de comas y comillas.

**Descomposición**
- `H37-T1` Endpoint `/api/mediciones/exportar` (`servidor/src/communication/ApiMediciones.php`, `Logica.php`, `MedicionRepositorio.php`).
- `H37-T2` Botones CSV/JSON en `Pagina web/js/medicionesPagina.js` y junto al PDF en `adminInformes.js:675`.
- `H37-T3` Generación de PDF en la app (`android/.../ui/InformesActivity.java`, `GraficoInformeView.java`).
- `H37-T4` Tests de exportación y autorización (`servidor/tests/`).

---

### H38 - Compartir el estado de una zona

`Como ciudadano, quiero compartir un enlace a una zona o a la vista actual del mapa, para mostrar a otra persona la calidad del aire de ese punto.`

**Criterios de aceptación**
- [ ] Existe un botón «Compartir zona» en el detalle que copia un enlace con `?id_nodo=` o `?id_estacion=` (y `?lat=&lon=&zoom=` para la vista del mapa).
- [ ] Al abrir el enlace, la web centra el mapa y abre el detalle correspondiente, pidiendo sesión si hace falta.
- [ ] Si el enlace apunta a un nodo inexistente o sin permiso, se muestra un mensaje claro sin filtrar datos de otros usuarios (RNF-09).
- [ ] Se ofrece compartir mediante `navigator.share` con fallback a copiar al portapapeles; en la app, mediante `Intent.ACTION_SEND`.

**Descomposición** (solo el enlace, sin valores de mediciones: RNF-09; un único botón de zona que incluye la vista)
- `H38-T1` Módulo puro `Pagina web/js/compartirZona.js` (`parsearEnlace`/`construirEnlace`) y lectura de `?id_nodo=`, `?id_estacion=` y `?lat=&lon=&zoom=` en `iniciar()` de `Pagina web/js/mapa.js`, con sesión previa y mensaje claro si el API responde 404/401.
- `H38-T2` Botón «Compartir zona» en `#zona-detalle` (`mapa.js`, `user.css`) que usa `navigator.share` con fallback a `navigator.clipboard.writeText`; enlace construido desde `location.origin`/`location.pathname`, sin host fijo.
- `H38-T3` Módulo puro `android/.../mapa/CompartirZona.java` y botón `detalle_compartir` en `DetalleZonaBottomSheet.java` + `fragment_detalle_zona.xml` con `Intent.ACTION_SEND`/`createChooser` sobre `UrlServidor.url()`.
- Tests: `Pagina web/js/tests/compartirZonaTest.mjs`, `android/.../mapa/CompartirZonaTest.java` y cobertura 404/401 de `servidor/tests/MapaTest.php`.

---

## 4. Product Backlog

### H39 - Consultar mi exposición acumulada en los recorridos

`Como portador, quiero ver la exposición estimada de cada recorrido además de la distancia, para comparar qué días o rutas he transitado con peor calidad del aire.`

**Criterios de aceptación**
- [ ] Junto a la distancia (`Pagina web/js/recorridosPagina.js:96`) se muestra la exposición estimada (suma de valor calibrado × tiempo entre lecturas consecutivas) con su unidad y un aviso de que es una estimación.
- [ ] La cifra se puede comparar por día, semana o mes y se acompaña de una gráfica de barras.
- [ ] Se indican los puntos o tramos con mayor valor dentro del recorrido.
- [ ] Solo se calcula sobre las mediciones propias del portador (RNF-09).

**Descomposición**
- `H39-T1` Cálculo en `Logica.php` / `ApiRecorridos.php` y test en `servidor/tests/RecorridosTest.php`.
- `H39-T2` Resumen y gráfica en `recorridosPagina.js` y `recorridos.html`.
- `H39-T3` Resumen en `android/.../ui/RecorridosActivity.java`.

---

### H40 - Datos oficiales sincronizados automáticamente

`Como administrador, quiero que las estaciones oficiales se actualicen sin cargar ficheros a mano, para que el mapa muestre datos recientes y fiables.`

**Criterios de aceptación**
- [ ] Un proceso programado consulta la fuente abierta de la Generalitat Valenciana y actualiza `MEDICION_OFICIAL` respetando `uq_oficial_estacion_cont_fecha` (`bd/plesk/schema.sql:242`).
- [ ] Si la fuente falla, se conservan los últimos datos y se registra el incidente; nunca se borran las series históricas.
- [ ] Los datos oficiales siguen separados de los nodos portadores y no reciben EMA (regla 5).
- [ ] La interfaz indica la fecha y hora de la última sincronización y la fuente (`ESTACION_OFICIAL.fuente`).

**Descomposición**
- `H40-T1` Script `servidor/scripts/actualizar_oficiales.php` y configuración de cron en Plesk.
- `H40-T2` Tests de ingesta e idempotencia en `servidor/tests/EstacionesOficialesTest.php`.
- `H40-T3` Indicador de frescura en `Pagina web/js/mapa.js:484` y en la app.

---

### H41 - Recibir un resumen semanal por correo

`Como portador, quiero recibir un resumen semanal de mis mediciones por correo, para estar informado sin tener que entrar en la app cada día.`

**Criterios de aceptación**
- [ ] El correo se envía desde el servidor con la infraestructura existente (`CorreoSmtp.php` / `CorreoEnviador.php`), nunca desde la app (RF-07).
- [ ] Incluye número de mediciones, media, mínimo, máximo, días activos, estado del sensor y la zona con peor calidad de la semana.
- [ ] El portador puede activar o desactivar el resumen desde su perfil.
- [ ] El envío es idempotente (una vez por semana y usuario) y no se realiza si no hubo mediciones nuevas.

**Descomposición**
- `H41-T1` Preferencia de resumen en `USUARIO` (`bd/plesk/alter_resumen_semanal.sql`).
- `H41-T2` Job semanal y plantilla de correo en `servidor/src/business_logic/`.
- `H41-T3` Test de envío con `CorreoArchivo.php`.

---

### H42 - Notificar incidencias ambientales en una zona

`Como portador, quiero señalar una molestia ambiental (olor, humo, obra) en un punto del mapa, para que el administrador pueda contrastarla con las mediciones de la zona.`

**Criterios de aceptación**
- [ ] Puedo crear una observación con ubicación, tipo, descripción opcional y fecha, tomando el punto del mapa o de mi posición actual.
- [ ] Las observaciones aparecen en el mapa con un icono diferenciado de los sensores y las estaciones oficiales, y no alteran ningún valor medido.
- [ ] El administrador puede revisarlas, marcarlas como «revisada» u ocultarlas, y consultar las mediciones cercanas en el mismo rango de fechas.
- [ ] No se publican datos personales del portador y puedo eliminar mis propias observaciones.

**Descomposición**
- `H42-T1` Tabla `OBSERVACION_CIUDADANA` (migración aditiva) y endpoints en `servidor/src/`.
- `H42-T2` Capa de observaciones en `Pagina web/js/mapa.js` y en el mapa de la app.
- `H42-T3` Panel de moderación en `Pagina web/admin.html` y `js/adminPanel.js`.

---

### H43 - Planificar una ruta con menor exposición

`Como ciudadano, quiero comparar dos rutas entre un origen y un destino por su exposición estimada, para elegir el trayecto con mejor calidad del aire.`

**Criterios de aceptación**
- [ ] Se calculan la ruta más corta y la de menor exposición usando la red viaria (OSRM/Overpass) ponderada con las mediciones recientes del mapa.
- [ ] Se muestran ambas rutas en el mapa con distancia, duración y exposición estimada, indicando claramente que es una estimación con los datos disponibles, no una medición real del trayecto.
- [ ] Si no hay suficientes mediciones en el área, se avisa y no se ofrece una recomendación fiable.
- [ ] No sustituye a la navegación habitual ni expone la ruta personal de ningún portador.

**Descomposición**
- `H43-T1` Spike de viabilidad de la fuente viaria, límites de uso y caché.
- `H43-T2` Servicio de ponderación en `servidor/src/business_logic/Logica.php`.
- `H43-T3` UI comparativa de rutas en la web.

---

## 5. Fuera de alcance

| Idea | Motivo |
|---|---|
| Gamificación (retos, insignias, ranking) | Añade estado y moderación sin aportar a los requisitos validados en `doc/H8_Requisitos.md`. |
| Notificaciones push reales (FCM) | Infraestructura y permisos adicionales; las notificaciones en app y por correo ya cubren H30 y H41. |
| Aplicación nativa iOS | Explícitamente fuera de alcance (`doc/H8_Requisitos.md:101`, `README.md:531`). |
| Aprendizaje automático sobre series | Explícitamente fuera de alcance (`doc/H8_Requisitos.md:111`). |
| Fabricación industrial o calibración metrológica | El nodo es un prototipo docente (`doc/H8_Requisitos.md:107`). |

---

## 6. Pendientes de decisión sobre el tablero

- **H30** incluye el ítem «Que se notifique cuando la suscripción esté cerca de terminar», que no tiene implementación ni lógica de suscripciones de pago en `servidor/`: eliminarlo del checklist o abrir una historia específica. El aviso de desconexión del sensor ya queda cubierto en **H44**.
- **H31 - Comunicaciones** aparece cerrada en el tablero, pero `doc/H8_Requisitos.md:109` la declara fuera de alcance mientras el código sí implementa hilos y chat (`COMUNICACION_HILO`, `ChatActivity`): alinear documento y tablero.
- **H7** está incluida en el Sprint 4 de este documento: moverla en el tablero de «Product Backlog» a «Sprint Backlog» y retirar la marca de fuera de alcance de `README.md:522`.
- Limpieza del tablero: listas duplicadas «Hecho Sprint 3» (una cerrada con 24 tarjetas y otra abierta vacía), dos tarjetas idénticas de interpolación 20–50 m en Mapa Web y dos versiones de H27; asignar nombre a las 5 etiquetas sin nombre (`Web`, `App`, `Backend`, `BD`, `Documentación`, `Mejora`, `Prioridad Alta`).

---

## 7. Consolidación del Sprint Backlog

El análisis de este documento se ha hecho **únicamente sobre el código y los ficheros actuales** (firmware Arduino, Android, PHP, SQL y tests), sin usar el historial de git. Las tarjetas del sensor y de todo su recorrido que siguen sin marcar en el tablero se unifican en **H44** como la historia nueva y definitiva del Sprint 4. **H6 queda excluida**: corresponde a la corrección en progreso del sprint anterior.

### 7.1 Mapa de tarjetas → H44

| Tarjeta sin marcar en `Sprint Backlog` | Aporte a H44 | Estado observado en el código |
|---|---|---|
| `H5 - Medir contaminante automáticamente con el nodo` | Medición automática de O3 y emisión iBeacon | Implementado en `HolaMundoIBeacon.ino`; calibración de `M`/`Voffset` y 60 min pendiente en el propio firmware (`:34-47,230`). |
| `H19 - Vincular mi sensor al móvil` | Escaneo, vinculación y desvinculación | Implementado (`BleSensorScanner.java`, `IBeaconParser.java`, `MiSensorActivity.java`, `ApiMiSensor.php`, `Logica.php:1642-1707`); requiere que el nodo exista en `NODO_SENSOR`. |
| `H18 - Consultar el estado y datos de mi sensor` | Estado de conexión y última medición | Implementado en `MiSensorActivity.java` y `/api/mi-sensor`. |
| `H2 - Enviar mediciones al servidor` | Envío con GPS, cola persistente y avisos | Implementado (`SeguimientoSensorService.java`, `ColaMediciones.java`, `ApiMediciones.php`, `Logica.php:1979-2074`); sin GPS reciente las mediciones quedan en cola (`:368-388,418-423`). |
| `H3 - Historial de mediciones del portador` | Registro con ubicación, fecha, contaminante e id de nodo | Implementado (`/api/mediciones` y `MEDICION`). |
| `H4 - Calibración de las mediciones` | EMA α = 0,3, valor bruto y calibrado | Implementado (`Logica.php:25,2035-2039`, `servidor/tests/CalibracionTest.php`, `doc/H4_Calibracion.md`). |
| `H1 - Mostrar los datos en web y en la app (datos reales)` | Mapa web/app con origen y fecha distinguibles | Implementado (`mapa.js`, `logicaProxy.js`, `ApiMapa.php`); pendiente comprobar datos del nodo real frente al seed de Gandia. |
| `H3 - Apartado mis recorridos` | Trazado, calendario, filtro y distancia | Implementado con bases en `recorridosPagina.js` y `Logica.php:2437-2499,2739-2762`; hay que verificar y ajustar los detalles recogidos en H44. |
| `H25 - Ver las mediciones de mi sensor` | Listado de mediciones propias y estado | Implementado (`medicionesPagina.js`, `MiSensorActivity.java`, `/api/mi-sensor`). |
| `H30 - Mis notificaciones` *(solo ítem de desconexión)* | Aviso si el sensor deja de emitir y resolución al volver | El resto de ítems de H30 siguen en su tarjeta; ver sección 6. |

Las demás tarjetas de `Sprint Backlog` (`H8`, `H2 - Registrarse e iniciar sesión`, `H13`, `H16`, `H17`, `H27`, `H31`) mantienen su alcance propio y no se fusionan en H44.

### 7.2 Correcciones para este sprint

1. **Sustituir las 10 tarjetas del mapa por H44** en el tablero: archivar o mover a «Hecho Sprint 3» las tarjetas absorbidas y crear **H44 - Medir, vincular y consultar el recorrido de mi sensor** en «Sprint Backlog» con los criterios de la sección 3 y la etiqueta `Pendiente validación`. Marcar en H44 lo ya verificado por tests y dejar sin marcar la prueba física y los ajustes de recorridos.
2. **Aplicar las correcciones de «Mis recorridos»** ya desglosadas en H44: separación de tramos por nodo, descarte de `(0,0)`, coherencia de distancia y filtro de fechas, calendario y «último día», mensaje sin datos, y revisión en `RecorridosActivity.java` y en la vista de administrador (`?desde=admin`).
3. **Comprobar las causas de conexión visibles en el código** antes de cerrar H44:
   - `bd/plesk/beacon_mari.sql` debe estar ejecutado en Plesk; si falta, `Logica.php:1660-1668` devuelve 404 «No reconocemos ese sensor» al intentar vincular.
   - Permisos BLE de `AndroidManifest.xml:12-20` y solicitud en `MiSensorActivity.java:344-360` (Android 12+ exige `BLUETOOTH_SCAN`/`BLUETOOTH_CONNECT`; versiones anteriores, `ACCESS_FINE_LOCATION`).
   - GPS con `precision <= 200f` en `SeguimientoSensorService.java:368-388,418-423` y rechazo de `(0,0)` en `Logica.php:2006-2008`: sin fix, la cola no envía.
   - Calibración del firmware (`M`, `Voffset` y 60 min de estabilización en `HolaMundoIBeacon.ino:34-47,230`). `Publicador.h` y `Medidor.h` son ficheros heredados que el `.ino` no incluye (UUID de CO2): no intervienen en el beacon del proyecto.
4. **Dejar H30 y H31 listas para cerrar**: retirar de H30 el ítem de suscripción sin implementar (sección 6) y alinear H31 con `doc/H8_Requisitos.md:109`.
5. **Alinear `doc/H8_Requisitos.md:244-260`** con el tablero una vez creada H44: las filas absorbidas deben pasar a «Consolidada en H44 · Pendiente validación física», para que documento, README y Trello no se contradigan.
6. **Limpieza del tablero** (sección 6): listas duplicadas «Hecho Sprint 3», tarjetas repetidas de interpolación 20–50 m y de H27, y nombres de las 5 etiquetas sin nombre.

---

**QuéAire · Grupo 1 · Proyecto de Biometría · UPV**
