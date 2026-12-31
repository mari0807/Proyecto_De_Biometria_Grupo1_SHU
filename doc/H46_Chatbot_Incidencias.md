# H46 — Chatbot de primera respuesta para incidencias

| | |
|---|---|
| **Historia** | H46 - Chatbot de primera respuesta para incidencias |
| **Rol** | Portador (usuario con sensor) |
| **Sprint** | Sprint Backlog (Sprint 4) |
| **Versión** | 0.1 |
| **Fecha** | 31/12/2026 |
| **Estado** | Propuesta MVP lista para implementación |

---

## 1. Objetivo

Ofrecer una primera respuesta automática a incidencias frecuentes del portador para:

- resolver dudas rápidas sin esperar respuesta humana;
- reducir incidencias repetitivas al administrador;
- mantener siempre una salida clara a soporte humano cuando el caso no encaja.

El chatbot es un **asistente de triaje**, no un sistema de soporte autónomo.

## 2. Decisión de producto (MVP)

La versión recomendada es un chatbot **rule-based** (reglas cerradas), no una IA generativa.

| Decisión | Valor MVP |
|---|---|
| Tipo | Catálogo cerrado + coincidencia por categoría/palabras clave |
| Dónde aparece | Antes de enviar una incidencia (web y app) |
| Salida | Pasos concretos + enlace a guía + botón de escalar a humano |
| Fuente de verdad | Respuestas predefinidas revisadas por el equipo |
| Canal humano | El flujo actual de incidencias/hilos (`COMUNICACION_HILO`) |
| IA externa / LLM | No usar en el MVP |

Solo se planteará una versión con IA generativa si el MVP no cubre las incidencias reales y existe una decisión explícita sobre privacidad, coste y control de respuestas.

## 3. Fuera de alcance

- No diagnosticar fallos físicos reales del nodo, batería o carcasa.
- No calibrar el sensor ni modificar valores de medición.
- No prometer que una incidencia queda resuelta si solo se mostró una guía.
- No sustituir al administrador ni cerrar incidencias humanas automáticamente.
- No acceder a datos de otros usuarios.
- No enviar datos personales, ubicación, mediciones o contenido de incidencias a servicios externos.
- No inventar estado del sistema; si un dato no está disponible, el bot debe decirlo y ofrecer derivar a soporte.
- No crear un canal paralelo distinto al de incidencias/comunicaciones ya existente.

## 4. Cómo encaja con lo que ya existe

### Reutilizar

- **Backend de comunicaciones/incidencias**: `servidor/src/communication/ApiComunicaciones.php`, `servidor/src/communication/ApiAuth.php` (ruta de incidencias existente), `servidor/src/business_logic/Logica.php`, `servidor/src/database/ComunicacionRepositorio.php`.
- **App**: `android/app/src/main/java/com/grupo1/biometria/ui/SoporteActivity.java`, `ChatActivity.java`, `data/ClienteComunicaciones.java`.
- **Web**: `Pagina web/js/comunicacionesPagina.js`, `Pagina web/js/adminIncidencias.js`.
- **Guía de ayuda**: H7 / manual de usuario (cuando exista), y problemas frecuentes de `README.md`.

### Regla de arquitectura

Mantener la separación del proyecto:

- `communication`: recibe la petición HTTP y valida formato.
- `business_logic`: decide categoría, selecciona respuesta, registra métricas y prepara el borrador de incidencia.
- `database`: solo si se persiste catálogo/métrica/historial; no SQL en `communication`.
- UI (web/app): muestra sugerencias y botones; no contiene reglas de negocio.

### Compatibilidad con el flujo actual

- Si el usuario escala a humano, se crea una incidencia por el flujo actual y llega al admin.
- El contexto del chatbot se adjunta como texto estructurado del mensaje inicial (categoría, síntoma, respuesta sugerida, pasos ya probados).
- No se modifica el comportamiento de hilos/mensajes existentes salvo añadir el punto de entrada del asistente.

## 5. Flujo de usuario

### Flujo principal (resuelto por guía)

1. El portador abre «Soporte» / «Incidencias».
2. Elige una categoría o escribe un problema breve.
3. El sistema propone una o varias respuestas del catálogo.
4. El usuario ve:
   - resumen del problema detectado;
   - pasos numerados;
   - enlace a la guía H7 si aplica;
   - botones: `Me ha servido` / `No me ha servido, contactar soporte`.
5. Si pulsa `Me ha servido`, no se crea incidencia. Se registra solo la métrica local/servidor de resolución por guía.

### Flujo de escalado a humano

1. El usuario pulsa `No me ha servido, contactar soporte` (o elige `Otro problema`).
2. Se abre el formulario de incidencia con el contexto precargado.
3. El usuario puede editar el texto antes de enviarlo.
4. La incidencia se crea con el flujo actual (`COMUNICACION_HILO`) y notifica al admin como hoy.
5. El admin responde por el chat/incidencias normal.

### Criterio de diseño

El botón de escalado humano debe estar visible siempre. El bot no debe bloquear el contacto con soporte.

## 6. Catálogo MVP de incidencias

El catálogo inicial debe ser cerrado y revisado por el equipo. Cada caso tiene respuesta fija.

| ID | Categoría | Síntomas típicos | Respuesta esperada (resumen) | Escalar si |
|---|---|---|---|---|
| C01 | No encuentro / no vincula el sensor | no detecta beacon, no aparece en buscar, error al vincular | Revisar Bluetooth, permisos, ubicación, sensor encendido, nodo registrado en sistema; repetir búsqueda desde «Mi sensor» | El nodo sigue sin aparecer o el backend responde que no está registrado/vinculado a otra cuenta |
| C02 | No llegan mediciones al mapa | vinculado pero sin datos, mapa vacío, no aparecen puntos | Comprobar GPS, precisión, sesión iniciada, servicio de seguimiento activo, conexión a internet, cola pendiente | Hay GPS y sesión pero no llegan mediciones tras varios minutos |
| C03 | GPS / ubicación incorrecta | ubicación 0,0, no guarda recorrido, distancia rara | Activar ubicación precisa, salir a zona abierta, comprobar permisos; explicar que `(0,0)` se descarta | Sigue sin fix GPS o el recorrido sale incoherente |
| C04 | No recibo avisos | no llegan notificaciones, no avisa desconexión | Revisar permisos de notificaciones, sesión, sensor vinculado, estado del aviso en la app | El caso debería generar aviso y no aparece en notificaciones |
| C05 | No puedo iniciar sesión / cuenta | contraseña incorrecta, cuenta no confirmada, no llega correo | Comprobar correo/contraseña, confirmar cuenta, usar recuperar contraseña; enlazar a flujo H10/H11/H9 | El correo no llega o la cuenta queda bloqueada |
| C06 | Batería / sensor apagado | no emite, se desconecta, dura poco | Comprobar carga, encendido, LED/estado físico conocido, recolocar tras carga | El nodo no enciende o se apaga de forma repetida |
| C07 | Otro problema | no encaja en categorías anteriores | No intentar adivinar; pedir descripción breve y derivar a humano | Siempre |

### Reglas del catálogo

- Máximo 7 categorías en el MVP.
- Cada respuesta debe caber en una pantalla móvil.
- Lenguaje claro, sin tecnicismos innecesarios.
- Los pasos deben ser verificables por el usuario.
- Toda referencia técnica visible debe corresponder al comportamiento real de la app/sistema.

## 7. Modelo de respuesta (contrato propuesto)

### Petición de sugerencia

`POST /api/incidencias/sugerencias` (nombre orientativo)

```json
{
  "categoria": "C02",
  "texto": "He vinculado el sensor pero no me salen mediciones en el mapa",
  "canal": "app"
}
```

Campos:
- `categoria`: opcional si hay selector.
- `texto`: opcional pero recomendado; máximo corto (p. ej. 500 caracteres).
- `canal`: `app` o `web` para adaptar enlaces/textos.

### Respuesta

```json
{
  "ok": true,
  "caso": {
    "id": "C02",
    "titulo": "No llegan mediciones al mapa",
    "confianza": "alta",
    "resumen": "Tu sensor puede estar vinculado, pero la medición no se envía si falta GPS, sesión o conexión.",
    "pasos": [
      "Comprueba que el sensor está vinculado en «Mi sensor».",
      "Activa ubicación precisa y espera a tener señal GPS.",
      "Revisa que has iniciado sesión y tienes conexión a internet.",
      "Mantén la app abierta unos minutos y vuelve a comprobar el mapa."
    ],
    "enlace_ayuda": "/user.html#ayuda-sensor",
    "puede_escalar": true
  }
}
```

### Reglas de respuesta

- Si no hay coincidencia clara, devolver `C07` o una respuesta neutra de escalado.
- `confianza` puede ser `alta`, `media`, `baja`; solo `alta/media` muestran pasos específicos.
- No devolver trazas internas, SQL, IDs sensibles ni mensajes del sistema no pensados para usuario final.
- La respuesta debe ser determinista para la misma entrada y versión de catálogo.

## 8. Datos permitidos y prohibidos

### Datos permitidos

- Categoría elegida por el usuario.
- Texto breve del problema introducido por el usuario.
- Estado ya disponible y autorizado del propio usuario: sesión activa, sensor vinculado, última medición, permisos declarados por el cliente.
- Metadatos técnicos no sensibles: canal (`web/app`), versión de app, fecha/hora del evento.

### Datos prohibidos

- Contraseñas, tokens, códigos de recuperación o biometría.
- Ubicación precisa de otros usuarios.
- Mediciones o recorridos de otros usuarios.
- Datos enviados a servicios externos de IA/chat sin aprobación explícita.
- Cualquier secreto de servidor (`.env`, claves, tokens SMTP/API).

## 9. Criterios de aceptación

- [ ] Antes de enviar una incidencia, puedo describir mi problema y recibir sugerencias automáticas para casos frecuentes (vinculación BLE, permisos, GPS, sin datos, batería, login).
- [ ] Cada respuesta incluye pasos concretos y un enlace a la guía H7 cuando exista.
- [ ] Si el bot no resuelve el caso o el usuario lo pide, puedo crear/enviar la incidencia al equipo humano con el contexto del problema.
- [ ] El bot no inventa datos del sistema: solo usa respuestas predefinidas y, opcionalmente, estado ya disponible de la cuenta/sensor.
- [ ] Las incidencias creadas siguen el flujo actual (`COMUNICACION_HILO`) y llegan al admin.
- [ ] No se comparten datos personales con servicios externos sin decisión explícita.

## 10. Limitaciones

- No sustituye una prueba con el nodo físico.
- No puede confirmar si el fallo es de hardware, BLE, GPS, red móvil o backend sin evidencia.
- Su calidad depende de mantener actualizado el catálogo y la guía H7.
- El matching por palabras clave puede no entender descripciones ambiguas; en ese caso debe escalar.
- No aprende automáticamente de conversaciones en el MVP.
- No cubre incidencias administrativas complejas ni casos multiusuario.

## 11. Riesgos y mitigaciones

| Riesgo | Impacto | Mitigación |
|---|---|---|
| Respuesta incorrecta o incompleta | El usuario pierde tiempo y confianza | Catálogo cerrado, revisado, con textos cortos y comprobables; escalado siempre visible |
| Falsa sensación de resolución | Incidencias reales sin registrar | `Me ha servido` solo registra ayuda; no cierra incidencias humanas ni confirma reparación real |
| Dependencia de H7 incompleta | El bot enlaza a ayuda insuficiente | No publicar enlaces rotos; texto mínimo autónomo en cada respuesta |
| Fuga de datos por usar IA externa | Problema de privacidad/RGPD | MVP sin servicios externos; cualquier integración futura requiere decisión explícita |
| Duplicidad con el canal actual | Dos sistemas de soporte inconexos | Reutilizar `COMUNICACION_HILO` y adjuntar contexto al escalar |
| Catálogo desactualizado | Respuestas obsoletas tras cambios de app/backend | Revisar catálogo en cada cambio de login, BLE, permisos, mapa o notificaciones |
| Ambigüedad del texto del usuario | Mala clasificación | Botones de categoría + opción `Otro problema` + fallback a humano |

## 12. Métricas de seguimiento

Registrar solo lo necesario para mejorar el catálogo:

- número de consultas por categoría;
- número de clics en `Me ha servido`;
- número de escalados a soporte humano;
- categorías más frecuentes por semana;
- porcentaje de escalado por categoría.

No registrar texto libre sensible salvo que se convierta en incidencia por el flujo normal.

## 13. Plan de implementación

### H46-T1 · Catálogo y contenido

- Definir las 7 categorías MVP y sus textos.
- Revisar pasos con el comportamiento real de H44/H45/H7.
- Crear el catálogo en una estructura mantenible (JSON/PHP array) versionada.

### H46-T2 · Backend de triaje

- Añadir endpoint de sugerencias en `communication`.
- Implementar selección de respuesta en `business_logic` (categoría directa o coincidencia por palabras clave).
- Devolver respuesta estructurada y segura.
- Añadir tests de clasificación y de escalado.

### H46-T3 · UI web y app

- Web: integrar en la pantalla de incidencias/comunicaciones.
- App: integrar en `SoporteActivity.java` antes de crear la incidencia.
- Mostrar pasos, enlace a ayuda y botones de resolución/escalado.
- Al escalar, precargar el contexto en el mensaje de incidencia.

### H46-T4 · Métricas y revisión

- Contar consultas, resueltas por guía y derivadas.
- Revisar categorías con más escalado.
- Ajustar catálogo antes de plantear cualquier ampliación.

## 14. Pruebas mínimas

- **Unidad (backend)**: cada categoría devuelve la respuesta esperada; texto ambiguo devuelve `C07`.
- **API**: petición válida, categoría inexistente, texto vacío, texto largo, canal inválido.
- **UI web**: se ven sugerencias, enlace de ayuda, botón de escalar y creación de incidencia con contexto.
- **UI app**: mismo flujo en `SoporteActivity`; no bloquea el envío manual.
- **Regresión**: crear incidencia humana sigue funcionando igual sin usar chatbot.
- **Privacidad**: no se realizan llamadas HTTP a dominios externos en el flujo del chatbot.
- **Contenido**: revisión manual de los pasos por alguien que conozca H44/H7.

## 15. Definición de hecho

H46 se considera hecha cuando:

- el MVP cubre las 7 categorías acordadas;
- el usuario puede resolver por guía o escalar a humano en web y app;
- las incidencias escaladas llegan al flujo actual de soporte;
- no hay llamadas externas ni exposición de datos sensibles;
- el catálogo y este documento quedan actualizados.
