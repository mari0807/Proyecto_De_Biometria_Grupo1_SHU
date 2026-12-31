# Manual de usuario de QuéAire

Guía rápida de uso para portadores y visitantes. Complementa la explicación de colores y consejos del mapa (H35) y los criterios de aceptación de H7.

## 1. Cuenta y acceso
- Regístrate con el ID del nodo que te dieron, confirma tu correo e inicia sesión.
- Si el dispositivo lo permite, puedes entrar con huella dactilar.
- En la app, el registro y la huella se gestionan desde las pantallas de acceso; en la web, desde «Iniciar sesión».

## 2. Sensor y mediciones
- Vincula tu nodo desde «Mi sensor», colócalo al aire libre y consulta tus lecturas y recorridos.
- El valor mostrado es el **valor calibrado** (media móvil exponencial, EMA, α = 0,3; véase `doc/H4_Calibracion.md`).
- El **valor bruto** es la lectura directa del sensor, sin suavizar; el calibrado reduce picos puntuales.
- Las **estaciones oficiales** (Generalitat Valenciana) publican su medición tal cual, sin suavizado EMA.

## 3. Colores, límites y consejos
- Los colores siguen los umbrales del contaminante principal definidos en `bd/plesk/schema.sql` (`UMBRAL`): `buena`, `moderada`, `mala`, `muy_mala`; si no hay datos recientes, `sin_datos`.
- En el mapa (web y app) puedes abrir «Entender los colores y consejos» desde la leyenda y desde el detalle de cada zona, y elegir perfil: público general, niños y mayores, o problemas respiratorios.
- Los colores y consejos son **orientativos**, no un diagnóstico médico.

## 4. Ayuda e incidencias
- Si no conecta el sensor o faltan datos, revisa la batería y la cobertura del nodo.
- Puedes comunicar un fallo desde «Incidencias» (web y app); el soporte dispone del historial de lecturas y estado del nodo.
