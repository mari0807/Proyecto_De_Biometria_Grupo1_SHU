import assert from "node:assert/strict";
import test from "node:test";
import { distanciaMetros, pixelesReferencia, REFERENCIA_METROS } from "../escalaMapa.js";

test("la referencia es de 30 m reales", () => {
  assert.equal(REFERENCIA_METROS, 30);
  const zoom13 = pixelesReferencia(38.9748, 13);
  const zoom17 = pixelesReferencia(38.9748, 17);
  assert.ok(zoom13 > 1.9 && zoom13 < 2.1);
  assert.ok(zoom17 > 31 && zoom17 < 34);
  assert.ok(zoom17 > zoom13);
});

test("la escala crece al acercar y al alejarse del ecuador", () => {
  assert.ok(pixelesReferencia(38.9748, 16) > pixelesReferencia(38.9748, 15));
  assert.ok(pixelesReferencia(60, 16) > pixelesReferencia(0, 16));
});

test("distanciaMetros usa metros reales", () => {
  const distancia = distanciaMetros([38.9748, -0.1745], [38.9758, -0.1745]);
  assert.ok(distancia > 110 && distancia < 112);
});
