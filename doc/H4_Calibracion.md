# H4 — Calibración y suavizado de las mediciones

## Qué se aplica

1. **En el nodo (firmware)**
   - Cada lectura del ADC se toma 32 veces y se promedia antes de calcular el O3.
   - Se aplica la recta del sensor (`O3 = (Vgas - (Vref + Voffset)) / M`) y se emite
     `minor = round(O3_ppm × 100)` por el beacon BLE.

2. **En el servidor (plataforma)**
   - Al registrar una medición se calcula un **EMA (media móvil exponencial)** por
     nodo y contaminante:

     ```
     calibrado_n = α · bruto_n + (1 − α) · calibrado_(n−1)
     α = 0,3
     ```

   - La primera medición de una serie usa el valor bruto como calibrado.
   - Se guardan **ambos** valores en `MEDICION`:
     - `valor` → valor bruto recibido (auditoría).
     - `valor_calibrado` → valor suavizado que se muestra en mapa, detalle,
       recorridos e informes.
   - La categoría/color se calcula con el **valor calibrado**, para que el color
     mostrado coincida con el número mostrado.
   - Las mediciones antiguas (sin `valor_calibrado`) usan el bruto como respaldo;
     la migración `alter_calibracion.sql` las rellena con el bruto.
   - Las **estaciones oficiales** no se suavizan: son datos ya agregados/publicados
     por la fuente oficial.

## Por qué reduce la variabilidad

Ejemplo con la serie bruta `1000, 2000, 1000, 2000, 1000 ppb`:

| n | Bruto | Calibrado (α = 0,3) |
|---:|---:|---:|
| 1 | 1000 | 1000 |
| 2 | 2000 | 1300 |
| 3 | 1000 | 1210 |
| 4 | 2000 | 1447 |
| 5 | 1000 | 1313 |

La varianza de la serie calibrada es menor que la de la serie bruta. El test
`servidor/tests/CalibracionTest.php` comprueba esta propiedad y que el valor bruto
se conserva.

## Dónde se ve

- `GET /api/mapa`: `valor` = calibrado, `valor_bruto` = bruto.
- `GET /api/mapa/zona/{id}` y `/api/mapa/estacion/{id}`: actual e histórico.
- `GET /api/recorridos`: mediciones calibradas.
- `GET /api/informes`: mediciones calibradas.
- `POST /api/mediciones` devuelve ambos valores.

## Límites

- El EMA suaviza, pero no corrige una desviación sistemática del sensor; para eso
  habría que recalibrar el nodo con patrones conocidos.
- Un cambio brusco real tarda varias muestras en reflejarse por completo; el valor
  bruto sigue disponible para auditoría.
