-- H4: valor bruto + valor calibrado (EMA alpha=0.3) en MEDICION.
SET NAMES utf8mb4;

ALTER TABLE MEDICION
  ADD COLUMN valor_calibrado DECIMAL(10,3) NULL AFTER valor;

-- Datos históricos: se conservan como valor calibrado = bruto.
UPDATE MEDICION SET valor_calibrado = valor WHERE valor_calibrado IS NULL;
