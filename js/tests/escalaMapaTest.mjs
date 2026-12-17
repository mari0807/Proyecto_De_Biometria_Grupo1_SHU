import assert from "node:assert/strict";
import test from "node:test";
import {
  distanciaMetros,
  INTERPOLACION_METROS,
  metrosAPixeles,
  pixelesInterpolacion,
  pixelesReferencia,
  REFERENCIA_METROS,
} from "../escalaMapa.js";

test("la referencia del marcador es de 30 m reales", () => {
  assert.equal(REFERENCIA_METROS, 30);
  const zoom13 = pixelesReferencia(38.9748, 13);
  const zoom17 = pixelesReferencia(38.9748, 17);
  assert.ok(zoom13 > 1.9 && zoom13 < 2.1);
  assert.ok(zoom17 > 31 && zoom17 < 34);
  assert.ok(zoom17 > zoom13);
});

test("la interpolación usa 40 m reales (rango 20-50)", () => {
  assert.equal(INTERPOLACION_METROS, 40);
  assert.ok(INTERPOLACION_METROS >= 20 && INTERPOLACION_METROS <= 50);
  const zoom13 = pixelesInterpolacion(38.9748, 13);
  const zoom17 = pixelesInterpolacion(38.9748, 17);
  assert.ok(zoom17 > zoom13 * 10);
  assert.ok(Math.abs(zoom17 - metrosAPixeles(40, 38.9748, 17)) < 0.01);
});

test("el radio en píxeles crece al acercar y no depende del tamaño de pantalla", () => {
  assert.ok(pixelesInterpolacion(38.9748, 16) > pixelesInterpolacion(38.9748, 15));
  assert.ok(pixelesReferencia(60, 16) > pixelesReferencia(0, 16));
  // Misma lat/zoom → mismos píxeles (independiente del viewport).
  assert.equal(pixelesInterpolacion(38.97, 17), pixelesInterpolacion(38.97, 17));
});

test("distanciaMetros usa metros reales", () => {
  const distancia = distanciaMetros([38.9748, -0.1745], [38.9758, -0.1745]);
  assert.ok(distancia > 110 && distancia < 112);
});
