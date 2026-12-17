-- RF15 — Medidas dos dois lados: as colunas existentes valem como o lado direito (ou o único);
-- estas guardam o lado esquerdo, quando a usuária mede os dois.
alter table public.medida_corporal
  add column braco_esq_cm       numeric(5, 1),
  add column antebraco_esq_cm   numeric(5, 1),
  add column coxa_esq_cm        numeric(5, 1),
  add column panturrilha_esq_cm numeric(5, 1);
