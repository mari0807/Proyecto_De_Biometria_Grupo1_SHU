
#include <bluefruit.h>
#include <math.h>

// ------------------------------------------------------
// PINES DEL SENSOR
// ------------------------------------------------------

#define VGAS_PIN 5
#define VREF_PIN 28

// ------------------------------------------------------
// CONFIGURACION DEL ADC
// ------------------------------------------------------

const float VCC = 3.3;

// Rango nominal del ADC con AR_DEFAULT
// en el core Adafruit nRF52.
const float ADC_RANGE = 3.6;

const int ADC_BITS = 12;
const float ADC_MAX = 4095.0;

const int NUM_MUESTRAS = 32;

// ------------------------------------------------------
// DATOS DEL SENSOR ULPSM-O3 968-046
// ------------------------------------------------------

// Ganancia del amplificador TIA (kV/A)
const float TIA_GAIN = 499.0;

// Sensibilidad tipica NEGATIVA (V/ppm)
// Pendiente de calibrar con el codigo del sensor.
const float M = -0.030;

// Offset inicial.
// Modificar despues de calibrar en aire sin ozono.
const float Voffset = 0.037542;

// Rango de medida del sensor
const float O3_MIN = 0.0;
const float O3_MAX = 20.0;

// Tiempo recomendado de estabilizacion: 60 minutos
const unsigned long TIEMPO_ESTABILIZACION = 3600000UL;

unsigned long tiempoInicio;

// ------------------------------------------------------
// UUID DEL BEACON
// ------------------------------------------------------

uint8_t beaconUUID[16] = {
  'E', 'P', 'S', 'G',
  '-', 'G', 'T', 'I', ' ',
  '-', 'O', '3', ' ', ' ',
  ' ', ' '
};

// ------------------------------------------------------
// CONFIGURACION DEL BEACON
// ------------------------------------------------------

const uint16_t MAJOR = 1;
const int8_t RSSI = -59;

// ------------------------------------------------------
// LEER ADC Y REDUCIR RUIDO
// ------------------------------------------------------

float leerADC(int pin) {

  uint32_t suma = 0;

  // Descartar primera lectura al cambiar de canal
  analogRead(pin);

  for (int i = 0; i < NUM_MUESTRAS; i++) {

    suma += analogRead(pin);

    delay(5);
  }

  return (float)suma / NUM_MUESTRAS;
}

// ------------------------------------------------------
// COMPROBAR ESTABILIZACION
// ------------------------------------------------------

bool sensorEstabilizado() {

  return (millis() - tiempoInicio)
         >= TIEMPO_ESTABILIZACION;
}

// ------------------------------------------------------
// LEER SENSOR Y CALCULAR OZONO
// ------------------------------------------------------

float medirO3() {

  // Leer y promediar Vgas
  float lecturaGas = leerADC(VGAS_PIN);

  // Leer y promediar Vref
  float lecturaRef = leerADC(VREF_PIN);

  // Convertir ADC a voltios
  float Vgas = (lecturaGas * ADC_RANGE) / ADC_MAX;
  float Vref = (lecturaRef * ADC_RANGE) / ADC_MAX;

  // ----------------------------------------------------
  // CALCULO DEL OZONO SEGUN DATASHEET
  // ----------------------------------------------------
  //
  // Vgas0 = Vref + Voffset
  //
  // O3 = (Vgas - Vgas0) / M
  //
  // M es NEGATIVO para el sensor de ozono.
  //
  // ----------------------------------------------------

  float Vgas0 = Vref + Voffset;

  float diferencia = Vgas - Vgas0;

  float O3 = diferencia / M;

  // ----------------------------------------------------
  // MOSTRAR DATOS EN EL MONITOR SERIE
  // ----------------------------------------------------

  Serial.println();
  Serial.println("--------------------------------");

  Serial.print("ADC GAS   = ");
  Serial.println(lecturaGas, 2);

  Serial.print("Vgas      = ");
  Serial.print(Vgas, 6);
  Serial.println(" V");

  Serial.print("ADC VREF  = ");
  Serial.println(lecturaRef, 2);

  Serial.print("Vref      = ");
  Serial.print(Vref, 6);
  Serial.println(" V");

  Serial.print("Voffset   = ");
  Serial.print(Voffset, 6);
  Serial.println(" V");

  Serial.print("Vgas0     = ");
  Serial.print(Vgas0, 6);
  Serial.println(" V");

  Serial.print("Vgas-Vref = ");
  Serial.print(Vgas - Vref, 6);
  Serial.println(" V");

  Serial.print("TIA Gain  = ");
  Serial.print(TIA_GAIN);
  Serial.println(" kV/A");

  Serial.print("M         = ");
  Serial.print(M, 6);
  Serial.println(" V/ppm");

  Serial.print("O3 bruto  = ");
  Serial.print(O3, 4);
  Serial.println(" ppm");

  // ----------------------------------------------------
  // COMPROBAR VALORES
  // ----------------------------------------------------

  if (!isfinite(O3)) {

    Serial.println("ERROR: lectura no valida");

    return NAN;
  }

  if (O3 < O3_MIN) {

    Serial.println("AVISO: valor negativo");

    O3 = O3_MIN;
  }

  if (O3 > O3_MAX) {

    Serial.println("ERROR: fuera del rango del sensor");

    return NAN;
  }

  Serial.print("O3 final  = ");
  Serial.print(O3, 4);
  Serial.println(" ppm");

  Serial.print("O3        = ");
  Serial.print(O3 * 1000.0, 2);
  Serial.println(" ppb");

  // ----------------------------------------------------
  // ESTADO DEL SENSOR
  // ----------------------------------------------------

  if (!sensorEstabilizado()) {

    unsigned long minutos =
      (millis() - tiempoInicio) / 60000UL;

    Serial.print("Estado: ESTABILIZANDO (");
    Serial.print(minutos);
    Serial.println("/60 min)");

    Serial.println("Lectura provisional");

  } else {

    Serial.println("Estado: TIEMPO DE ESTABILIZACION CUMPLIDO");
    Serial.println("Calibracion pendiente");
  }

  Serial.println("--------------------------------");

  return O3;
}

// ------------------------------------------------------
// EMITIR BEACON
// ------------------------------------------------------

void emitirBeacon(float O3) {

  // Detener la publicidad si la lectura no es valida
  if (!isfinite(O3) || O3 < O3_MIN || O3 > O3_MAX) {

    if (Bluefruit.Advertising.isRunning()) {
      Bluefruit.Advertising.stop();
    }

    Serial.println("Beacon: lectura no valida");

    return;
  }

  // Convertir ppm a entero x100
  //
  // 0.25 ppm -> 25
  // 1.00 ppm -> 100
  // 2.50 ppm -> 250

  uint16_t valor = (uint16_t)roundf(O3 * 100.0);

  // Parar anuncio anterior
  if (Bluefruit.Advertising.isRunning()) {

    Bluefruit.Advertising.stop();
  }

  // Limpiar datos anteriores
  Bluefruit.Advertising.clearData();

  // Crear iBeacon
  BLEBeacon beacon(
    beaconUUID,
    MAJOR,
    valor,
    RSSI
  );

  // Identificador Apple
  beacon.setManufacturer(0x004C);

  // Configurar beacon
  Bluefruit.Advertising.setBeacon(beacon);

  // Intervalo de publicidad: 62.5 ms
  Bluefruit.Advertising.setInterval(100, 100);

  // Publicar continuamente
  Bluefruit.Advertising.start(0);

  // Mostrar datos enviados
  Serial.print("Beacon: Beacon-Mari");

  Serial.print(" | Major = ");
  Serial.print(MAJOR);

  Serial.print(" | Minor = ");
  Serial.println(valor);
}

// ------------------------------------------------------
// SETUP
// ------------------------------------------------------

void setup() {

  Serial.begin(115200);

  // Esperar al monitor serie durante un maximo de 5 s
  unsigned long esperaSerial = millis();

  while (!Serial && millis() - esperaSerial < 5000) {

    delay(10);
  }

  // Configurar pines analogicos
  pinMode(VGAS_PIN, INPUT);
  pinMode(VREF_PIN, INPUT);

  // Configurar referencia del ADC
  analogReference(AR_DEFAULT);

  // ADC de 12 bits: 0 - 4095
  analogReadResolution(ADC_BITS);

  // Iniciar Bluetooth
  Bluefruit.begin();

  Bluefruit.setName("Beacon-Mari");

  // Registrar inicio de estabilizacion
  tiempoInicio = millis();

  Serial.println();
  Serial.println("================================");
  Serial.println("      SENSOR O3 + iBEACON");
  Serial.println("================================");

  Serial.println("Sensor: ULPSM-O3 968-046");
  Serial.println("Placa: nRF52840 Mini Breakout");

  Serial.println("Vgas  -> pin 5");
  Serial.println("Vref  -> pin 28");
  Serial.println("VCC   -> 3.3 V");
  Serial.println("ADC   -> 12 bits");

  Serial.print("Rango ADC = ");
  Serial.print(ADC_RANGE);
  Serial.println(" V");

  Serial.print("M = ");
  Serial.print(M, 6);
  Serial.println(" V/ppm");

  Serial.println("Beacon -> Beacon-Mari");
  Serial.println("Estabilizacion: 60 minutos");
  Serial.println();
}

// ------------------------------------------------------
// LOOP
// ------------------------------------------------------

void loop() {

  // Medir concentracion de ozono
  float O3 = medirO3();

  // Publicar concentracion por Bluetooth
  // Durante la estabilizacion se emiten datos
  // provisionales para probar el prototipo.
  emitirBeacon(O3);

  // Esperar 1 segundo
  delay(1000);
}
