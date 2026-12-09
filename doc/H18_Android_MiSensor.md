# H18 - Mi sensor (Android)

> **AVISO IMPORTANTE**
>
> Este documento describe el contrato que espera la app Android para mostrar el estado del sensor del usuario.
> La implementación de la app ya consume este contrato, pero **el endpoint todavía no existe en el backend**.
> La tarea de backend/integración debe **revisar este documento antes de implementarlo** y confirmar la ruta,
> los nombres de los campos y la regla de `enchufado`.
>
> Si el backend final usa otra ruta o nombres, solo hay que adaptar
> `ClienteSensor` y `SensorJson` en Android; la pantalla no debería cambiar.

## Alcance

- Historia H18: consultar el estado y los datos del sensor personal del usuario.
- **Solo se implementa en la app Android.**
- No se modifica el backend en esta tarea.
- La app muestra:
  - si el usuario tiene un sensor vinculado;
  - si el sensor está enchufado/conectado;
  - la última medición cuando existe.

## Estado actual

- La BBDD ya tiene los datos necesarios en `NODO_SENSOR` (`id_usuario`, `estado`,
  `ultima_comunicacion`) y `MEDICION`.
- No existe todavía un endpoint de "mi sensor".
- Android implementa la pantalla, el cliente HTTP, el parseo y los estados de error
  contra el contrato propuesto de este documento.

## Contrato propuesto

### Endpoint

```http
GET /api/mi-sensor
Authorization: Bearer <token>
Accept: application/json
```

- Autenticación obligatoria con el mismo Bearer que usan `/api/mapa` y `/api/recorridos`.
- No lleva parámetros de query ni cuerpo.
- El usuario se obtiene siempre de la sesión; nunca se envía `id_usuario` desde la app.
- Si el usuario tiene varios nodos, se devuelve **un solo sensor**: el más reciente por
  `ultima_comunicacion` (o el único activo). Si el producto quiere otro criterio, debe
  documentarse antes de implementar.

### Respuesta correcta: sensor enchufado con última medición

```json
{
  "ok": true,
  "mensaje": "Sensor consultado correctamente.",
  "sensor": {
    "id_nodo": 12,
    "nombre": "Sensor de casa",
    "vinculado": true,
    "enchufado": true,
    "ultima_medicion": {
      "valor": 612.4,
      "unidad": "ppm",
      "contaminante": "CO2",
      "fecha_hora": "2026-12-09 10:15:00",
      "categoria": "buena",
      "color": "#2ECC71"
    }
  }
}
```

### Respuesta correcta: sensor vinculado pero no enchufado

```json
{
  "ok": true,
  "mensaje": "El sensor no está enviando datos.",
  "sensor": {
    "id_nodo": 12,
    "nombre": "Sensor de casa",
    "vinculado": true,
    "enchufado": false,
    "ultima_medicion": null
  }
}
```

También es válido devolver una última medición antigua con `enchufado: false`.
La app mostrará el estado "Sin conexión" y, si existe, la última medición conocida.

### Respuesta correcta: usuario sin sensor vinculado

```json
{
  "ok": true,
  "mensaje": "No tienes ningún sensor vinculado.",
  "sensor": null
}
```

### Errores

- `401`: sesión no válida o caducada.

```json
{"ok": false, "mensaje": "La sesión no es válida."}
```

- `404` o `500`: error de integración/consulta. Android muestra el mensaje recibido
  y un botón de reintento.

## Semántica de los campos

- `vinculado`: el nodo pertenece al usuario autenticado. Si no hay sensor, la respuesta
  debe usar `sensor: null`.
- `enchufado`: el sensor está alimentado/conectado y comunicándose. Lo calcula el backend;
  Android **no** lo deduce.
  - Regla recomendada: `enchufado = true` si `NODO_SENSOR.estado = 'activo'` y
    `ultima_comunicacion` está dentro de los **últimos 3 minutos**.
  - La ventana de 3 minutos es un margen para no marcar "sin conexión" por un envío
    puntualmente retrasado. Si el sensor envía con menos frecuencia, la ventana debe
    ajustarse para que no parpadee.
  - Si el sensor acaba de arrancar y ya ha enviado una medición, debe aparecer enchufado
    inmediatamente.
- `ultima_medicion`: última medición del sensor, o `null` si no hay ninguna.
  - `valor`: número.
  - `unidad`: texto (`ppm`, `µg/m³`, etc.).
  - `contaminante`: texto (`CO2`, `NO2`, `PM2.5`, etc.).
  - `fecha_hora`: texto UTC `yyyy-MM-dd HH:mm:ss`.
  - `categoria`: `buena`, `moderada`, `mala`, `muy_mala` o `sin_datos`.
  - `color`: color de la categoría. Si falta, Android usa su paleta por defecto.

## Comportamiento de la app Android

- Al abrir "Mi sensor" se consulta el endpoint automáticamente.
- Hay un botón "Actualizar" para volver a consultar.
- Estados visuales:
  - cargando;
  - error con "Reintentar";
  - sin sensor vinculado;
  - sensor vinculado con chips "Vinculado / Enchufado";
  - sensor vinculado con chips "Vinculado / Sin conexión";
  - última medición con valor, unidad, contaminante y fecha;
  - "Sin mediciones" si el sensor no tiene ninguna;
  - aviso si está vinculado pero no enchufado.
- Un `401` limpia la sesión local y vuelve al login, igual que en el resto de la app.
- La pantalla se abre desde el botón flotante "Mi sensor" del mapa (`MainActivity`).

## Archivos Android implicados

- `android/app/src/main/java/com/grupo1/biometria/sensor/ClienteSensor.java`
- `android/app/src/main/java/com/grupo1/biometria/sensor/SensorJson.java`
- `android/app/src/main/java/com/grupo1/biometria/sensor/model/MiSensor.java`
- `android/app/src/main/java/com/grupo1/biometria/sensor/model/UltimaMedicion.java`
- `android/app/src/main/java/com/grupo1/biometria/ui/MiSensorActivity.java`
- `android/app/src/main/res/layout/activity_mi_sensor.xml`
- `android/app/src/main/java/com/grupo1/biometria/ui/MainActivity.java`
- `android/app/src/main/res/layout/activity_main.xml`
- `android/app/src/main/AndroidManifest.xml`
- `android/app/src/main/res/values/strings.xml`
- `android/app/src/test/java/com/grupo1/biometria/sensor/SensorJsonTest.java`

## Checklist para la tarea de backend/integración

1. Revisar y confirmar este contrato.
2. Implementar `GET /api/mi-sensor` con autenticación Bearer.
3. Obtener el usuario desde el token y buscar su nodo en `NODO_SENSOR`.
4. Calcular `enchufado` con la regla acordada (ventana de 3 minutos recomendada).
5. Devolver `sensor: null` si no hay nodo vinculado.
6. Devolver la última medición con los campos indicados.
7. Respetar `401` para sesión inválida.
8. Añadir tests del endpoint y avisar a Android si cambia algún nombre de campo.
